#!/usr/bin/env python3
"""
Fetches official prayer schedules for:
  - Colombo, Gampaha & Kalutara Districts, Sri Lanka: ACJU Zone 01 PDFs (https://www.acju.lk/prayer-times/)
    All 12 monthly PDFs (366 perpetual days incl. Feb 29) expanded onto 2026–2028 (1,096 days).
  - Vitebsk, Belarus: official islam.by rolling tables for all published months,
    with muslim.by russia-method fallback ONLY for unpublished months outside
    islam.by's 4-month window so offline scrolling works year-round.

Bundles compact JSON assets in both :app and :wear modules.
"""
import calendar
import datetime as dt
import json
import re
import ssl
import sys
import urllib.parse
import urllib.request
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APP_ASSETS = ROOT / "app" / "src" / "main" / "assets" / "schedules"
WEAR_ASSETS = ROOT / "wear" / "src" / "main" / "assets" / "schedules"
TIME_RE = re.compile(r"^(\d{1,2}):(\d{2})$")
TIME_12_RE = re.compile(r"^(\d{1,2}):(\d{2})\s*([AP]M)$", re.I)
DATE_DM_RE = re.compile(r"^(\d{1,2})-([A-Za-z]{3})$")
DATE_MD_RE = re.compile(r"^([A-Za-z]{3})-(\d{1,2})$")
TD_RE = re.compile(r"<td[^>]*>(.*?)</td>", re.S)
TAG_RE = re.compile(r"<[^>]+>")

EN_MONTHS = {
    "jan": 1, "feb": 2, "mar": 3, "apr": 4, "may": 5, "jun": 6,
    "jul": 7, "aug": 8, "sep": 9, "oct": 10, "nov": 11, "dec": 12,
}

RU_MONTHS = {
    "январь": 1, "февраль": 2, "март": 3, "апрель": 4, "май": 5, "июнь": 6,
    "июль": 7, "август": 8, "сентябрь": 9, "октябрь": 10, "ноябрь": 11, "декабрь": 12,
}


def http_get_bytes(url: str, cookie: str | None = None, insecure_ssl: bool = False) -> bytes:
    headers = {"User-Agent": "PrayerTimesApp/1.0 (Android; offline-bundle-script)"}
    if cookie:
        headers["Cookie"] = cookie
    req = urllib.request.Request(url, headers=headers)
    ctx = ssl._create_unverified_context() if insecure_ssl else None
    with urllib.request.urlopen(req, timeout=30, context=ctx) as resp:
        if resp.status != 200:
            raise RuntimeError(f"HTTP {resp.status} for {url}")
        return resp.read()


def http_get(url: str, cookie: str | None = None, insecure_ssl: bool = False) -> str:
    return http_get_bytes(url, cookie=cookie, insecure_ssl=insecure_ssl).decode("utf-8", errors="replace")


def normalize_time(value: str, ctx: str) -> str:
    m = TIME_RE.match(value.strip())
    if not m:
        raise ValueError(f"Invalid time '{value}' at {ctx}")
    h, minute = int(m.group(1)), int(m.group(2))
    if not (0 <= h <= 23 and 0 <= minute <= 59):
        raise ValueError(f"Out-of-range time '{value}' at {ctx}")
    return f"{h:02d}:{minute:02d}"


def to_24h(raw: str) -> str:
    m = TIME_12_RE.match(raw.strip())
    if not m:
        raise ValueError(f"Invalid 12h time: {raw}")
    h, minute, ampm = int(m.group(1)), int(m.group(2)), m.group(3).upper()
    if ampm == "PM" and h != 12:
        h += 12
    elif ampm == "AM" and h == 12:
        h = 0
    return f"{h:02d}:{minute:02d}"


def parse_acju_pdf(raw_pdf: bytes) -> dict[tuple[int, int], list[str]]:
    tokens: list[str] = []
    for st in re.findall(rb"stream\r?\n(.*?)\r?\nendstream", raw_pdf, re.S):
        try:
            dec = zlib.decompress(st).decode("latin-1", errors="ignore")
        except Exception:
            continue
        if "FAJR" not in dec and "AM" not in dec and "PM" not in dec:
            continue
        for m in re.finditer(r"\[(.*?)\]\s*TJ|\(([^)]*)\)\s*Tj", dec, re.S):
            val = "".join(re.findall(r"\(([^)]*)\)", m.group(1))) if m.group(1) is not None else m.group(2)
            val = val.strip()
            if val:
                tokens.append(val)

    rows: dict[tuple[int, int], list[str]] = {}
    i = 0
    while i < len(tokens):
        tok = tokens[i]
        m1, m2 = DATE_DM_RE.match(tok), DATE_MD_RE.match(tok)
        if m1 or m2:
            if m1:
                day, mon = int(m1.group(1)), EN_MONTHS.get(m1.group(2).lower())
            else:
                mon, day = EN_MONTHS.get(m2.group(1).lower()), int(m2.group(2))
            if mon and i + 7 < len(tokens) and all(TIME_12_RE.match(tokens[i + k]) for k in range(1, 8)):
                t = [to_24h(tokens[i + k]) for k in range(1, 8)]
                # Columns: Fajr(0), Sunrise(1), Luhr(2), Asr-Shafie(3), Asr-Hanafi(4), Magrib(5), Isha(6)
                rows[(mon, day)] = [t[0], t[1], t[2], t[3], t[5], t[6]]
                i += 8
                continue
        i += 1
    return rows


def fetch_colombo_acju(years: list[int]) -> list[dict]:
    print("Fetching ACJU prayer times index from https://www.acju.lk/prayer-times/ ...")
    html = http_get("https://www.acju.lk/prayer-times/")
    urls: dict[int, str] = {}
    for m in re.finditer(r"https?://[^\"'\s<>]+/01\.-Colombo-(\d{1,2})\.pdf", html, re.I):
        month = int(m.group(1))
        if 1 <= month <= 12 and month not in urls:
            urls[month] = m.group(0)
    assert len(urls) == 12, f"Expected 12 ACJU Zone 01 PDFs, found {sorted(urls.keys())}"

    perpetual: dict[tuple[int, int], list[str]] = {}
    for month in range(1, 13):
        url = urls[month]
        print(f"Fetching ACJU Zone 01 PDF month {month:02d}: {url}")
        raw = http_get_bytes(url)
        rows = parse_acju_pdf(raw)
        if len(rows) < 28:
            raise RuntimeError(f"ACJU PDF month {month} returned only {len(rows)} rows")
        perpetual.update(rows)

    print(f"Parsed {len(perpetual)} unique perpetual ACJU Zone 01 days (incl. leap day Feb 29).")
    assert len(perpetual) == 366, f"Expected 366 perpetual days, got {len(perpetual)}"

    records: list[dict] = []
    for year in years:
        for (month, day), times in sorted(perpetual.items()):
            if day > calendar.monthrange(year, month)[1]:
                continue
            records.append(
                {
                    "cityId": "colombo",
                    "dateIso": f"{year:04d}-{month:02d}-{day:02d}",
                    "fajr": times[0],
                    "sunrise": times[1],
                    "dhuhr": times[2],
                    "asr": times[3],
                    "maghrib": times[4],
                    "isha": times[5],
                }
            )
    records.sort(key=lambda r: r["dateIso"])
    return records


def fetch_vitebsk_islam_by() -> dict[str, dict]:
    cookie = "city=" + urllib.parse.quote("Витебск")
    print("Fetching Vitebsk homepage from https://islam.by/ ...")
    home = http_get("https://islam.by/", cookie=cookie, insecure_ssl=True)
    m = re.search(r'href="(https?://islam\.by/[^"]+)"[^>]*>\s*На\s+месяц\s*<', home, re.I)
    if not m:
        raise RuntimeError("Could not find 'На месяц' calendar link on islam.by")
    cal_url = m.group(1)
    print(f"Fetching official Vitebsk schedule from {cal_url} ...")
    html = http_get(cal_url, cookie=cookie, insecure_ssl=True)

    tabs = []
    for tm in re.finditer(r'<li[^>]*data-tab="(\d+)"[^>]*>(.*?)</li>', html, re.S | re.I):
        tab_id = tm.group(1)
        label = TAG_RE.sub("", tm.group(2)).strip().lower()
        month = RU_MONTHS.get(label)
        if month:
            tabs.append((tab_id, month))
    if not tabs:
        raise RuntimeError("No monthly tabs found on islam.by calendar page")

    today = dt.date.today()
    first_month = tabs[0][1]
    if today.month == 1 and first_month == 12:
        current_year = today.year - 1
    elif today.month == 12 and first_month == 1:
        current_year = today.year + 1
    else:
        current_year = today.year

    records: dict[str, dict] = {}
    prev_month = None
    for tab_id, month in tabs:
        if prev_month is not None and month < prev_month:
            current_year += 1
        prev_month = month
        max_day = calendar.monthrange(current_year, month)[1]

        dm = re.search(rf'class="[^"]*\btab-id-{tab_id}\b[^"]*"[^>]*>', html, re.I)
        if not dm:
            continue
        ts = html.lower().find("<table", dm.end())
        te = html.lower().find("</table>", ts) if ts != -1 else -1
        if ts == -1 or te == -1:
            continue

        table_html = html[ts:te]
        for rm in re.finditer(r"<tr[^>]*>(.*?)</tr>", table_html, re.S | re.I):
            cells = [TAG_RE.sub("", c).strip() for c in TD_RE.findall(rm.group(1))]
            if len(cells) != 8:
                continue
            try:
                day = int(cells[0])
            except ValueError:
                continue
            if not (1 <= day <= max_day):
                continue
            date_iso = f"{current_year:04d}-{month:02d}-{day:02d}"
            fajr, sunrise, dhuhr, asr, maghrib, isha = [
                normalize_time(cells[i], f"islam.by {date_iso}") for i in range(2, 8)
            ]
            records[date_iso] = {
                "cityId": "vitebsk",
                "dateIso": date_iso,
                "fajr": fajr,
                "sunrise": sunrise,
                "dhuhr": dhuhr,
                "asr": asr,
                "maghrib": maghrib,
                "isha": isha,
            }
    return records


def fetch_vitebsk_fallback(years: list[int]) -> dict[str, dict]:
    records: dict[str, dict] = {}
    for year in years:
        for month in range(1, 13):
            url = (
                f"https://muslim.by/api/prayer-times/city/Vitebsk/month"
                f"?year={year}&month={month}&method=russia&lang=en"
            )
            data = json.loads(http_get(url))
            for day in data.get("days") or []:
                date_iso = day["date"]
                t = day["times"]
                records[date_iso] = {
                    "cityId": "vitebsk",
                    "dateIso": date_iso,
                    "fajr": normalize_time(t["fajr"], f"fallback {date_iso} fajr"),
                    "sunrise": normalize_time(t["sunrise"], f"fallback {date_iso} sunrise"),
                    "dhuhr": normalize_time(t["dhuhr"], f"fallback {date_iso} dhuhr"),
                    "asr": normalize_time(t["asr"], f"fallback {date_iso} asr"),
                    "maghrib": normalize_time(t["maghrib"], f"fallback {date_iso} maghrib"),
                    "isha": normalize_time(t["isha"], f"fallback {date_iso} isha"),
                }
    return records


def write_asset(name: str, payload: list[dict]) -> None:
    serialized = json.dumps(payload, separators=(",", ":"), ensure_ascii=False)
    for folder in (APP_ASSETS, WEAR_ASSETS):
        folder.mkdir(parents=True, exist_ok=True)
        out = folder / f"{name}.json"
        out.write_text(serialized, encoding="utf-8")
        print(f"Wrote {out} ({len(payload)} days, {out.stat().st_size:,} bytes)")


def main() -> int:
    colombo = fetch_colombo_acju([2026, 2027, 2028])
    assert len(colombo) == 1096, f"Expected 1096 Colombo rows (incl. 2028 leap day), got {len(colombo)}"
    write_asset("colombo", colombo)

    official = fetch_vitebsk_islam_by()
    print(f"Fetched {len(official)} official islam.by Vitebsk days.")
    assert len(official) >= 90, f"Expected >=90 official islam.by days, got {len(official)}"

    fallback = fetch_vitebsk_fallback([2026, 2027])
    fallback_only = sum(1 for d in fallback if d not in official)
    merged = dict(fallback)
    merged.update(official)
    vitebsk = [merged[k] for k in sorted(merged)]
    print(
        f"Vitebsk merged: {len(official)} official islam.by days + "
        f"{fallback_only} fallback days (russia method) = {len(vitebsk)} total."
    )
    write_asset("vitebsk", vitebsk)
    print("Done! All bundled schedules verified.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
