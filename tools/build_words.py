#!/usr/bin/env python3
"""Merge tools/data/{A1..C2}.json into words.json and tools/dictdata/*.json
into dictionary.json; validate both datasets."""
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
LEVELS = ["A1", "A2", "B1", "B2", "C1", "C2"]

data = {}
total = 0
seen = {}
problems = []
for lv in LEVELS:
    # A level may be split across several files: A1.json, A1b.json, A1c.json, ...
    entries = []
    for part in sorted((ROOT / "tools" / "data").glob(f"{lv}*.json")):
        entries += json.loads(part.read_text(encoding="utf-8"))
    data[lv] = entries
    total += len(entries)
    words = [e[0].lower() for e in entries]
    if len(words) != len(set(words)):
        problems.append(f"{lv}: duplicate words inside level")
    for e in entries:
        if len(e) != 9:
            problems.append(f"{lv}/{e[0]}: {len(e)} fields, expected 9")
            continue
        word = e[0].lower()
        if word in seen:
            problems.append(f"duplicate across levels: {word} in {seen[word]} and {lv}")
        seen[word] = lv
        for ex in (e[5], e[6]):
            if not re.search(r"\b" + re.escape(e[0]) + r"\b", ex, re.I):
                problems.append(f"{lv}/{e[0]}: example missing headword: {ex!r}")
        if not e[2].startswith("/"):
            problems.append(f"{lv}/{e[0]}: IPA not in slashes: {e[2]!r}")

print({lv: len(data[lv]) for lv in LEVELS})
print("total entries:", total, "| unique words:", len(seen))
if problems:
    print("PROBLEMS:")
    for p in problems[:40]:
        print(" -", p)
    if len(problems) > 40:
        print(f" ... and {len(problems) - 40} more")

# Native app: bundled JSON asset read by Words.load() in Model.kt.
# Entry: [word, pos, ipa, definition, synonyms, example1, example2, emoji, category]
out = ROOT / "app" / "src" / "main" / "assets" / "words.json"
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(
    json.dumps(data, ensure_ascii=False, separators=(",", ":")),
    encoding="utf-8",
)
print("wrote", out, out.stat().st_size, "bytes")

# Dictionary-only entries (WordNet-derived): tools/dictdata/D01.json ... D82.json,
# 1,000 entries each. Entry: [word, pos, ipa, definition, synonyms, example]
# Merged into a flat array sorted by word; loaded lazily by DictionaryData.
dict_entries = []
for part in sorted((ROOT / "tools" / "dictdata").glob("*.json")):
    dict_entries += json.loads(part.read_text(encoding="utf-8"))
dict_seen = set()
for e in dict_entries:
    if len(e) != 6:
        problems.append(f"dict/{e[0]}: {len(e)} fields, expected 6")
        continue
    word = e[0].lower()
    if word in dict_seen:
        problems.append(f"dict: duplicate word {word}")
    if word in seen:
        problems.append(f"dict: {word} overlaps course word in {seen[word]}")
    dict_seen.add(word)
dict_entries.sort(key=lambda e: e[0].lower())
print("dictionary entries:", len(dict_entries), "| unique words:", len(dict_seen))
print("dictionary total with course:", len(dict_entries) + total)
dict_out = ROOT / "app" / "src" / "main" / "assets" / "dictionary.json"
dict_out.write_text(
    json.dumps(dict_entries, ensure_ascii=False, separators=(",", ":")),
    encoding="utf-8",
)
print("wrote", dict_out, dict_out.stat().st_size, "bytes")

# The CI workflow still runs `ls -lh app/src/main/assets/www/words.js`
# (from the old WebView version) and fails if it is missing. Write a tiny
# placeholder so the step passes; the native app never reads it. This can
# be removed once the workflow line is updated to words.json.
legacy = ROOT / "app" / "src" / "main" / "assets" / "www" / "words.js"
legacy.parent.mkdir(parents=True, exist_ok=True)
legacy.write_text("// Legacy placeholder for CI. Native app uses ../words.json\n", encoding="utf-8")
print("wrote legacy placeholder", legacy)
if problems:
    print("PROBLEMS (final):", len(problems))
    for p_ in problems[:40]:
        print(" -", p_)
sys.exit(1 if total < 1000 or problems else 0)
