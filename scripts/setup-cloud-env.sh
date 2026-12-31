#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
WARM=0

for arg in "$@"; do
  case "$arg" in
    --warm)
      WARM=1
      ;;
    -h|--help)
      echo "Usage: $0 [--warm]"
      echo "  --warm  Pre-warm Gradle caches by running :core:test and debug assemblies."
      exit 0
      ;;
    *)
      echo "Unknown option: $arg" >&2
      exit 1
      ;;
  esac
done

chmod +x "$REPO_ROOT/gradlew"

SUDO=""
if [[ "${EUID:-$(id -u)}" -ne 0 ]] && command -v sudo >/dev/null 2>&1; then
  SUDO="sudo"
fi

# 1. JDK 21
java_major_version() {
  local java_bin="$1"
  local ver
  ver="$("$java_bin" -version 2>&1 | head -n1 | sed -E 's/.*version "([0-9]+).*/\1/' || true)"
  if [[ "$ver" =~ ^[0-9]+$ ]]; then
    echo "$ver"
  else
    echo "0"
  fi
}

find_jdk21() {
  if [[ -n "${JAVA_HOME:-}" ]] && [[ -x "$JAVA_HOME/bin/java" ]]; then
    if (( "$(java_major_version "$JAVA_HOME/bin/java")" >= 21 )); then
      echo "$JAVA_HOME"
      return 0
    fi
  fi

  if command -v java >/dev/null 2>&1; then
    local sys_java
    sys_java="$(command -v java)"
    if (( "$(java_major_version "$sys_java")" >= 21 )); then
      dirname "$(dirname "$(readlink -f "$sys_java")")"
      return 0
    fi
  fi

  local candidate
  for candidate in /usr/lib/jvm/*21*; do
    if [[ -x "$candidate/bin/java" ]] && (( "$(java_major_version "$candidate/bin/java")" >= 21 )); then
      echo "$candidate"
      return 0
    fi
  done

  return 1
}

if ! DETECTED_JAVA_HOME="$(find_jdk21)"; then
  if command -v apt-get >/dev/null 2>&1; then
    echo "Installing JDK 21 and archive utilities..."
    $SUDO apt-get update -qq
    DEBIAN_FRONTEND=noninteractive $SUDO apt-get install -y -qq openjdk-21-jdk-headless curl unzip ca-certificates
    DETECTED_JAVA_HOME="$(find_jdk21)"
  else
    echo "Error: JDK 21+ not found and apt-get is unavailable." >&2
    exit 1
  fi
fi

export JAVA_HOME="$DETECTED_JAVA_HOME"
export PATH="$JAVA_HOME/bin:$PATH"
echo "Using JAVA_HOME=$JAVA_HOME"

# 2. Android SDK & Command-line Tools
DETECTED_SDK=""
for candidate in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/Android/Sdk" "/opt/android-sdk" "/usr/local/lib/android/sdk"; do
  if [[ -n "$candidate" ]] && [[ -d "$candidate" ]]; then
    DETECTED_SDK="$candidate"
    break
  fi
done

if [[ -z "$DETECTED_SDK" ]]; then
  DETECTED_SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
  mkdir -p "$DETECTED_SDK"
fi

export ANDROID_HOME="$DETECTED_SDK"
export ANDROID_SDK_ROOT="$DETECTED_SDK"

SDKMANAGER=""
if [[ -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]]; then
  SDKMANAGER="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
elif command -v sdkmanager >/dev/null 2>&1; then
  SDKMANAGER="$(command -v sdkmanager)"
fi

if [[ -z "$SDKMANAGER" ]]; then
  CMDLINE_VER="${ANDROID_CMDLINE_TOOLS_VERSION:-11076708}"
  TMP_DIR="$(mktemp -d)"
  trap 'rm -rf "$TMP_DIR"' EXIT
  echo "Downloading Android cmdline-tools (${CMDLINE_VER})..."
  curl -fsSL "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_VER}_latest.zip" -o "$TMP_DIR/cmdline-tools.zip"
  unzip -q "$TMP_DIR/cmdline-tools.zip" -d "$TMP_DIR/extracted"
  mkdir -p "$ANDROID_HOME/cmdline-tools/latest"
  cp -a "$TMP_DIR/extracted/cmdline-tools/." "$ANDROID_HOME/cmdline-tools/latest/"
  SDKMANAGER="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
fi

export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
echo "Using ANDROID_HOME=$ANDROID_HOME"

# 3. SDK Packages & Licenses
MISSING_PACKAGES=()
[[ -d "$ANDROID_HOME/platform-tools" ]] || MISSING_PACKAGES+=("platform-tools")
[[ -d "$ANDROID_HOME/platforms/android-36" ]] || MISSING_PACKAGES+=("platforms;android-36")
[[ -d "$ANDROID_HOME/platforms/android-35" ]] || MISSING_PACKAGES+=("platforms;android-35")
[[ -d "$ANDROID_HOME/build-tools/36.0.0" ]] || MISSING_PACKAGES+=("build-tools;36.0.0")

if (( ${#MISSING_PACKAGES[@]} > 0 )) || [[ ! -f "$ANDROID_HOME/licenses/android-sdk-license" ]]; then
  echo "Accepting Android SDK licenses and installing missing packages..."
  yes | "$SDKMANAGER" --sdk_root="$ANDROID_HOME" --licenses >/dev/null 2>&1 || true
  if (( ${#MISSING_PACKAGES[@]} > 0 )); then
    "$SDKMANAGER" --sdk_root="$ANDROID_HOME" "${MISSING_PACKAGES[@]}"
  fi
else
  echo "Required Android SDK packages and licenses already installed."
fi

# 4. local.properties
LOCAL_PROPS="$REPO_ROOT/local.properties"
WRITE_LOCAL_PROPS=1
if [[ -f "$LOCAL_PROPS" ]]; then
  EXISTING_SDK_DIR="$(grep -E '^sdk\.dir=' "$LOCAL_PROPS" | head -n1 | cut -d= -f2- || true)"
  EXISTING_SDK_DIR="${EXISTING_SDK_DIR//\\:/:}"
  EXISTING_SDK_DIR="${EXISTING_SDK_DIR//\\\\/\\}"
  if [[ -n "$EXISTING_SDK_DIR" ]] && [[ -d "$EXISTING_SDK_DIR" ]]; then
    WRITE_LOCAL_PROPS=0
  fi
fi

if (( WRITE_LOCAL_PROPS == 1 )); then
  ESCAPED_SDK_DIR="${ANDROID_HOME//\\/\\\\}"
  ESCAPED_SDK_DIR="${ESCAPED_SDK_DIR//:/\\:}"
  printf 'sdk.dir=%s\n' "$ESCAPED_SDK_DIR" > "$LOCAL_PROPS"
  echo "Wrote local.properties pointing to $ANDROID_HOME"
fi

# 5. Optional release signing from environment secrets
escape_prop() {
  local val="$1"
  val="${val//\\/\\\\}"
  val="${val//$'\n'/\\n}"
  val="${val//$'\r'/\\r}"
  printf '%s' "$val"
}

KEYSTORE_PATH="$REPO_ROOT/keystore/prayer-times-release.jks"
if [[ -n "${RELEASE_KEYSTORE_BASE64:-}" ]]; then
  mkdir -p "$REPO_ROOT/keystore"
  printf '%s' "$RELEASE_KEYSTORE_BASE64" | tr -d '[:space:]' | base64 -d > "$KEYSTORE_PATH"
  chmod 600 "$KEYSTORE_PATH"
  echo "Decoded RELEASE_KEYSTORE_BASE64 to keystore/prayer-times-release.jks (chmod 600)."
fi

if [[ -f "$KEYSTORE_PATH" ]] \
  && [[ -n "${RELEASE_STORE_PASSWORD:-}" ]] \
  && [[ -n "${RELEASE_KEY_ALIAS:-}" ]] \
  && [[ -n "${RELEASE_KEY_PASSWORD:-}" ]]; then
  {
    printf 'storeFile=keystore/prayer-times-release.jks\n'
    printf 'storePassword=%s\n' "$(escape_prop "$RELEASE_STORE_PASSWORD")"
    printf 'keyAlias=%s\n' "$(escape_prop "$RELEASE_KEY_ALIAS")"
    printf 'keyPassword=%s\n' "$(escape_prop "$RELEASE_KEY_PASSWORD")"
    printf 'githubRepo=%s\n' "$(escape_prop "${GITHUB_REPO:-yusuf-sadur/prayer-times-app}")"
  } > "$REPO_ROOT/keystore.properties"
  chmod 600 "$REPO_ROOT/keystore.properties"
  echo "Wrote keystore.properties from environment secrets (chmod 600)."
else
  echo "Note: Release signing secrets not fully set; debug builds work out of the box."
  echo "      To enable signed release builds, set: RELEASE_KEYSTORE_BASE64, RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD"
fi

# 6. Persist environment exports in ~/.bashrc (idempotent)
BASHRC="$HOME/.bashrc"
MARKER_BEGIN="# >>> prayer-times-android-env >>>"
MARKER_END="# <<< prayer-times-android-env <<<"
if [[ -f "$BASHRC" ]]; then
  sed -i '/case \$- in/,/esac/d' "$BASHRC" 2>/dev/null || true
fi
if [[ ! -f "$BASHRC" ]] || ! grep -qF "$MARKER_BEGIN" "$BASHRC"; then
  cat >> "$BASHRC" <<EOF

$MARKER_BEGIN
export JAVA_HOME="$JAVA_HOME"
export ANDROID_HOME="$ANDROID_HOME"
export ANDROID_SDK_ROOT="$ANDROID_SDK_ROOT"
export PATH="\$JAVA_HOME/bin:\$ANDROID_HOME/cmdline-tools/latest/bin:\$ANDROID_HOME/platform-tools:\$PATH"
$MARKER_END
EOF
  echo "Appended Android/JDK environment variables to $BASHRC"
fi

# 7. Optional Gradle cache warm-up
if (( WARM == 1 )); then
  echo "Pre-warming Gradle caches..."
  (cd "$REPO_ROOT" && ./gradlew :core:test :app:assembleDebug :wear:assembleDebug --no-daemon)
fi

echo "Cloud environment setup complete."
