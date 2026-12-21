#!/usr/bin/env python3
"""
Phase 2 Automated Asset Documentation & Security Verification Script for مُعين الحافظ.

Checks:
1. 100% of Hisn Al-Muslim items contain non-empty `source_reference`, `text`, and repeat >= 1.
2. All 42 Nawawi hadiths exist (1..42) and 100% contain non-empty `source_reference`.
3. All 114 Surah mind maps exist (1..114, 6236 total ayahs) with 100% non-empty `source_reference`.
4. 100% of Mutashabihat entries contain non-empty `source_reference`, verses, and rule.
5. 100% of Tafsir Muyassar entries contain non-empty `source_reference` and tafsir text.
6. 100% of Recitation passages contain non-empty `source_reference` and ayahs.
7. Zero exposed API keys, secrets, or WebView usage inside `app/src/`.
"""

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA_DIR = ROOT / "app/src/main/assets/data"
SRC_DIR = ROOT / "app/src"

SECRET_PATTERNS = [
    ("Google API Key", re.compile(r"AIza[0-9A-Za-z\-_]{35}")),
    ("OpenAI / Generic Secret Key", re.compile(r"\bsk-[A-Za-z0-9]{20,}\b")),
    ("Private Key Header", re.compile(r"-----BEGIN (RSA |EC )?PRIVATE KEY-----")),
    ("Hardcoded Bearer Token", re.compile(r"Bearer\s+[A-Za-z0-9\-_\.]{25,}")),
    ("Hardcoded GEMINI_API_KEY value", re.compile(r'GEMINI_API_KEY\s*=\s*["\'](?!MY_GEMINI_API_KEY)[A-Za-z0-9\-_]{10,}["\']')),
]


def check_non_empty(errors: list[str], label: str, value) -> None:
    if not str(value or "").strip():
        errors.append(f"{label} is missing or empty.")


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
    if total == 0:
        errors.append("hisn_almuslim.json contains 0 items.")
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


def verify_mindmaps() -> list[str]:
    errors = []
    path = DATA_DIR / "surah_mindmaps.json"
    if not path.exists():
        return [f"Missing asset file: {path}"]
    data = json.loads(path.read_text(encoding="utf-8"))
    surahs = data.get("surahs", [])
    if len(surahs) != 114:
        errors.append(f"Expected 114 surahs, found {len(surahs)}.")
    total_ayahs = sum(int(s.get("ayah_count", 0)) for s in surahs)
    if total_ayahs != 6236:
        errors.append(f"Expected 6236 total ayahs, found {total_ayahs}.")
    nums = set()
    detailed = 0
    for s in surahs:
        n = s.get("number")
        nums.add(n)
        if s.get("is_detailed"):
            detailed += 1
            if not s.get("branches"):
                errors.append(f"Detailed surah #{n} has no branches.")
        check_non_empty(errors, f"MindMap[{n}].name", s.get("name"))
        check_non_empty(errors, f"MindMap[{n}].main_theme", s.get("main_theme"))
        check_non_empty(errors, f"MindMap[{n}].source_reference", s.get("source_reference"))
    missing = sorted(set(range(1, 115)) - nums)
    if missing:
        errors.append(f"Missing surah numbers: {missing}")
    if not errors:
        print(f"[PASS] Surah Mind Maps: {len(surahs)} surahs ({total_ayahs} ayahs, {detailed} detailed) — 100% documented.")
    return errors


def verify_mutashabihat() -> list[str]:
    errors = []
    path = DATA_DIR / "mutashabihat.json"
    if not path.exists():
        return [f"Missing asset file: {path}"]
    entries = json.loads(path.read_text(encoding="utf-8")).get("entries", [])
    if not entries:
        errors.append("mutashabihat.json has no entries.")
    for e in entries:
        eid = e.get("id", "<missing>")
        check_non_empty(errors, f"Mutashabihat[{eid}].title", e.get("title"))
        check_non_empty(errors, f"Mutashabihat[{eid}].rule", e.get("rule"))
        check_non_empty(errors, f"Mutashabihat[{eid}].source_reference", e.get("source_reference"))
        if not e.get("verses"):
            errors.append(f"Mutashabihat[{eid}] has no verses.")
    if not errors:
        print(f"[PASS] Mutashabihat: {len(entries)} entries — 100% documented.")
    return errors


def verify_tafsir() -> list[str]:
    errors = []
    path = DATA_DIR / "tafsir_muyassar.json"
    if not path.exists():
        return [f"Missing asset file: {path}"]
    entries = json.loads(path.read_text(encoding="utf-8")).get("entries", [])
    if not entries:
        errors.append("tafsir_muyassar.json has no entries.")
    for e in entries:
        eid = e.get("id", "<missing>")
        check_non_empty(errors, f"Tafsir[{eid}].tafsir", e.get("tafsir"))
        check_non_empty(errors, f"Tafsir[{eid}].source_reference", e.get("source_reference"))
    if not errors:
        print(f"[PASS] Tafsir Muyassar: {len(entries)} entries — 100% documented.")
    return errors


def verify_recitation_passages() -> list[str]:
    errors = []
    path = DATA_DIR / "recitation_passages.json"
    if not path.exists():
        return [f"Missing asset file: {path}"]
    passages = json.loads(path.read_text(encoding="utf-8")).get("passages", [])
    if not passages:
        errors.append("recitation_passages.json has no passages.")
    for p in passages:
        sn = p.get("surah_number")
        check_non_empty(errors, f"Passage[{sn}].source_reference", p.get("source_reference"))
        if not p.get("ayahs"):
            errors.append(f"Passage[{sn}] has no ayahs.")
    if not errors:
        print(f"[PASS] Recitation Passages: {len(passages)} surahs — 100% documented.")
    return errors


def verify_security_and_no_webview() -> list[str]:
    errors = []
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
        if path.suffix == ".kt" and re.search(r"\bandroid\.webkit\.WebView\b", content):
            errors.append(f"Forbidden WebView usage in {path.relative_to(ROOT)}")
    if not errors:
        print(f"[PASS] Security scan: {scanned} files checked — 0 API keys/secrets, 0 WebViews.")
    return errors


def main() -> int:
    errors = []
    errors.extend(verify_hisn())
    errors.extend(verify_nawawi())
    errors.extend(verify_mindmaps())
    errors.extend(verify_mutashabihat())
    errors.extend(verify_tafsir())
    errors.extend(verify_recitation_passages())
    errors.extend(verify_security_and_no_webview())

    if errors:
        print("\n[FAIL] Verification errors:")
        for e in errors:
            print(f"  - {e}")
        return 1

    print("\n[OK] All Phase 2 asset documentation and security checks passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
