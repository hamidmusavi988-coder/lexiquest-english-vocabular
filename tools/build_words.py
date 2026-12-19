#!/usr/bin/env python3
"""Merge tools/data/{A1..C2}.json into the app's bundled words.js and validate."""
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
    entries = json.loads((ROOT / "tools" / "data" / f"{lv}.json").read_text(encoding="utf-8"))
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

out = ROOT / "app" / "src" / "main" / "assets" / "www" / "words.js"
out.write_text(
    "/* LexiQuest bundled dataset: "
    + str(total)
    + " words, 200 per CEFR level A1-C2.\n"
    + "   Entry: [word, pos, ipa, definition, synonyms, example1, example2, emoji, category] */\n"
    + "const WORDS_RAW = "
    + json.dumps(data, ensure_ascii=False, separators=(",", ":"))
    + ";\n",
    encoding="utf-8",
)
print("wrote", out, out.stat().st_size, "bytes")
sys.exit(1 if total < 1000 else 0)
