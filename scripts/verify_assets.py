#!/usr/bin/env python3
"""
Automated Asset Documentation, Database Integrity & Security Verification Script for مُعين الحافظ.
"""

import json
import re
import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS_DIR = ROOT / "app/src/main/assets"
DATA_DIR = ASSETS_DIR / "data"
SRC_DIR = ROOT / "app/src"

SECRET_PATTERNS = [
    ("Google API Key", re.compile(r"AIza[0-9A-Za-z\-_]{35}")),
    ("OpenAI / Generic Secret Key", re.compile(r"\bsk-[A-Za-z0-9]{20,}\b")),
    ("Groq API Key", re.compile(r"\bgsk_[A-Za-z0-9]{20,}\b")),
    ("Private Key Header", re.compile(r"-----BEGIN (RSA |EC )?PRIVATE KEY-----")),
    ("Hardcoded Bearer Token", re.compile(r"Bearer\s+[A-Za-z0-9\-_\.]{25,}")),
    ("Hardcoded GEMINI_API_KEY value", re.compile(r'GEMINI_API_KEY\s*=\s*["\'](?!MY_GEMINI_API_KEY)[A-Za-z0-9\-_]{10,}["\']')),
]


def check_non_empty(errors: list[str], label: str, value) -> None:
    if not str(value or "").strip():
        errors.append(f"{label} is missing or empty.")


def verify_official_databases() -> list[str]:
    errors = []

    # 1. digital-khatt-v2.db
    quran_db = ASSETS_DIR / "digital-khatt-v2.db"
    if not quran_db.exists():
        errors.append(f"Missing official DB: {quran_db}")
    else:
        conn = sqlite3.connect(str(quran_db))
        cur = conn.cursor()
        try:
            row_count = cur.execute("SELECT COUNT(*) FROM words").fetchone()[0]
            surahs = cur.execute("SELECT COUNT(DISTINCT surah) FROM words").fetchone()[0]
            ayahs = cur.execute("SELECT COUNT(DISTINCT surah || ':' || ayah) FROM words").fetchone()[0]
            if surahs != 114 or ayahs != 6236 or row_count < 77000:
                errors.append(f"digital-khatt-v2.db unexpected counts: surahs={surahs}, ayahs={ayahs}, rows={row_count}")
            else:
                print(f"[PASS] digital-khatt-v2.db: {surahs} surahs, {ayahs} ayahs, {row_count} rows.")
        except Exception as exc:
            errors.append(f"digital-khatt-v2.db error: {exc}")
        finally:
            conn.close()

    # 2. Tafsir DBs
    for db_name in ("ar-tafsir-muyassar.db", "arabic-al-mukhtasar-in-interpreting-the-noble-quran.db"):
        p = ASSETS_DIR / db_name
        if not p.exists():
            errors.append(f"Missing official DB: {p}")
            continue
        conn = sqlite3.connect(str(p))
        cur = conn.cursor()
        try:
            cnt = cur.execute("SELECT COUNT(*) FROM tafsir").fetchone()[0]
            if cnt != 6236:
                errors.append(f"{db_name}: expected 6236 tafsir rows, found {cnt}")
            else:
                print(f"[PASS] {db_name}: {cnt} tafsir rows verified.")
        except Exception as exc:
            errors.append(f"{db_name} error: {exc}")
        finally:
            conn.close()

    # 3. phrases.json
    phrases_path = ASSETS_DIR / "phrases.json"
    if not phrases_path.exists():
        errors.append(f"Missing phrases.json: {phrases_path}")
    else:
        data = json.loads(phrases_path.read_text(encoding="utf-8"))
        if not isinstance(data, dict) or len(data) == 0:
            errors.append("phrases.json is empty or invalid format.")
        else:
            print(f"[PASS] phrases.json: {len(data)} phrase clusters verified.")

    return errors


def verify_hisn() -> list[str]:
    errors = []
    path = DATA_DIR / "hisn_almuslim.json"
    if not path.exists():
        return [f"Missing asset file: {path}"]
    data = json.loads(path.read_text(encoding="utf-8"))
    total = 0
    seen = set()
    for cat in data.get("categories", []):
        for item in cat.get("items", []):
            total += 1
            iid = item.get("id", "<missing>")
            if iid in seen:
                errors.append(f"Duplicate Hisn item id: {iid}")
            seen.add(iid)
            check_non_empty(errors, f"Hisn[{iid}].text", item.get("text"))
            check_non_empty(errors, f"Hisn[{iid}].source_reference", item.get("source_reference"))
            if int(item.get("repeat", 0)) < 1:
                errors.append(f"Hisn[{iid}].repeat must be >= 1")
    if not errors:
        print(f"[PASS] Hisn Al-Muslim: {total} items — 100% documented.")
    return errors


def verify_nawawi() -> list[str]:
    errors = []
    path = DATA_DIR / "nawawi_40.json"
    if not path.exists():
        return [f"Missing asset file: {path}"]
    hadiths = json.loads(path.read_text(encoding="utf-8")).get("hadiths", [])
    if len(hadiths) != 42:
        errors.append(f"Expected 42 Nawawi hadiths, found {len(hadiths)}.")
    nums = set()
    for h in hadiths:
        n = h.get("number")
        nums.add(n)
        for field in ("title", "topic", "narrator", "text", "source_reference"):
            check_non_empty(errors, f"Nawawi[{n}].{field}", h.get(field))
    missing = sorted(set(range(1, 43)) - nums)
    if missing:
        errors.append(f"Missing Nawawi numbers: {missing}")
    if not errors:
        print(f"[PASS] Nawawi 40: {len(hadiths)} hadiths — 100% documented.")
    return errors


def verify_security_and_manifest() -> list[str]:
    errors = []
    manifest = (SRC_DIR / "main/AndroidManifest.xml").read_text(encoding="utf-8")
    if 'android:usesCleartextTraffic="false"' not in manifest:
        errors.append('AndroidManifest.xml must set android:usesCleartextTraffic="false".')

    scanned = 0
    for path in SRC_DIR.rglob("*"):
        if not path.is_file():
            continue
        if path.suffix.lower() not in {".kt", ".java", ".xml", ".json", ".properties", ".kts"}:
            continue
        scanned += 1
        content = path.read_text(encoding="utf-8", errors="ignore")
        for label, pattern in SECRET_PATTERNS:
            if pattern.search(content):
                errors.append(f"Potential secret ({label}) in {path.relative_to(ROOT)}")
        if path.suffix == ".kt":
            if re.search(r"\bandroid\.webkit\.WebView\b", content):
                errors.append(f"Forbidden WebView usage in {path.relative_to(ROOT)}")
            if re.search(r"\bProxyConfig\b", content):
                errors.append(f"Removed ProxyConfig still referenced in {path.relative_to(ROOT)}")
            if re.search(r"\bgroq\b", content, re.IGNORECASE):
                errors.append(f"Removed Groq reference found in {path.relative_to(ROOT)}")
    if not errors:
        print(f"[PASS] Security scan: {scanned} files checked — 0 secrets/Groq/Proxy/WebView, cleartext disabled.")
    return errors


def main() -> int:
    errors = []
    errors.extend(verify_official_databases())
    errors.extend(verify_hisn())
    errors.extend(verify_nawawi())
    errors.extend(verify_security_and_manifest())

    if errors:
        print("\n[FAIL] Verification errors:")
        for e in errors:
            print(f"  - {e}")
        return 1

    print("\n[OK] All official asset, database integrity, and security checks passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
