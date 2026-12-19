# LexiQuest 📖✨

**English Vocabulary Learning for CEFR A1–C2** — a gamified Android app with
**1,200 words** (200 per level), built to make daily vocabulary practice feel
like a quest, not homework.

## ⬇️ Download the APK

Every push to `main` builds the APK on GitHub Actions and publishes it to
**[Releases](../../releases)** — download `LexiQuest-debug.apk` from the newest
release and install it. Installing a newer APK over the old one keeps all your
progress (XP, streak, SRS schedule, favorites).

## ✨ Features

- **1,200 curated words** — 200 each for A1 Beginner, A2 Elementary,
  B1 Intermediate, B2 Upper-Intermediate, C1 Advanced, C2 Proficient.
  Every word has IPA pronunciation, part of speech, a learner-friendly
  definition, synonyms, a visual emoji, a category, and **2 example sentences**
  with the word highlighted.
- **🃏 Study flashcards** — 3D flip cards, normal + slow pronunciation
  (native Android text-to-speech), example-sentence audio, favorites.
- **🧠 Spaced repetition** — Again (<10 min) / Hard (1 day) / Good (3 days) /
  Easy (7 days). Due words come first; quiz mistakes are automatically
  scheduled for review.
- **⚡ Quiz Quest** — 5 modes: Mixed, Meaning Match, Listening,
  Fill-in-the-Blank, Spelling Bee, plus a 60-second **Speed Round**.
  Combo bonuses, instant feedback with explanations, mistake review.
- **🎮 Gamification** — XP, 8 ranks (Word Explorer → Grand Leximancer),
  daily goal ring, day streak 🔥, 12 achievements 🏆, confetti celebrations.
- **📚 Word Bank** — search all 1,200 words; filter by level, mastery
  (New / Learning / Mastered / Due) and favorites; tap any word for its
  full detail sheet.
- **📊 Stats** — per-level mastery bars, 7-day review chart, quiz accuracy.
- **🎨 Themes** — dark/light mode, 5 accent colors, animated aurora background.
- **📴 Fully offline** — the whole dataset is bundled; no account, no ads,
  no internet needed. Progress is stored on-device.

## 🛠️ How it's built

| Piece | Tech |
|---|---|
| Android shell | Java `WebView` activity + native `TextToSpeech` bridge |
| App UI | Vanilla HTML/CSS/JS in `app/src/main/assets/www/` |
| Dataset | `tools/data/{A1..C2}.json` → bundled `words.js` via `tools/build_words.py` |
| Build | GitHub Actions (`.github/workflows/build-apk.yml`) → debug APK + Release |

### Build it yourself

```bash
# Regenerate the bundled dataset after editing tools/data/*.json
python3 tools/build_words.py

# Build the APK (needs JDK 17 + Android SDK), or just push to GitHub
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

## 📂 Project layout

```
app/src/main/java/com/lexiquest/vocab/MainActivity.java   Android shell + TTS bridge
app/src/main/assets/www/index.html                        App structure
app/src/main/assets/www/style.css                         Aurora-glass design system
app/src/main/assets/www/app.js                            SRS, quizzes, gamification
app/src/main/assets/www/words.js                          Bundled 1,200-word dataset
tools/data/*.json                                         Editable word lists per level
.github/workflows/build-apk.yml                           CI: build APK + publish Release
```
