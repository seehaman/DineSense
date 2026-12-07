# DineSense: Phase 1 review

Reviewed 7 Dec 2026. No code was changed.

## 1. Current state

The folder holds **2 files**. It is not a git repository.

| File | What it does | Status |
|---|---|---|
| `menu.csv` | 14 dishes: `marker_id, name_en, name_ar, category, served, price_egp, ingredients, allergens, tags` | ✅ Valid. Markers 0–13 in order; every row has an Arabic name and a price |
| `record_gestures.py` | Records DollarPy templates for swipe / check / cross from the MediaPipe Holistic wrist (Lab 3 + Week 5), and has a `--test` mode | ⚠️ Compiles; recognition works on clean input. Has 5 bugs (section 4) |

**Missing completely.** These parts do not exist anywhere in this folder or elsewhere on the Mac:

| Expected part | Exists? |
|---|---|
| reacTIVision → TUIO → **Java table screen** | ❌ No Java code at all; no TUIO client, no `libTUIO.jar` |
| **Python brain** (live gestures + Bluetooth + socket server) | ❌ Only the offline recorder exists. No live classifier, no `bleak`, no socket |
| **Waiter window** | ❌ |
| Customer profiles (Mona, Karim, Guest) | ❌ Profiles appear nowhere in the folder |
| Backup keys 1/2/3 (profiles), T (breakfast/dinner), "Send anyway?" | ❌ In `record_gestures.py`, keys 1/2/3 pick a gesture label, not a profile |
| `gesture_templates.json` (recorded gestures) | ❌ Nothing recorded yet |
| README, tests, requirements file | ❌ |

**Ports, message formats and marker IDs:** none are defined, because nothing talks to anything yet. The only marker mapping is `menu.csv`'s `marker_id` (0–13).

**Related existing work.** Your **VdishR** project (`~/HCI-Project`, github.com/seehaman/VdishR) already implements this concept with the same lab technologies:
- Swing table screen using the Lab 1 TUIO11_JAVA client
- MediaPipe + DollarPy live gesture classifier
- Bleak Bluetooth profiles for Mona and Karim
- Python→Java socket on port 65434 (`GESTURE|…`, `CONTEXT|…`)
- Waiter window
- Breakfast/lunch/dinner context
- 39 Python tests, 25 Java checks and an end-to-end test

The decision in section 6 is whether to reuse it.

## 2. What I ran

| Check | Result |
|---|---|
| `python -m py_compile record_gestures.py` | ✅ |
| `menu.csv` parsed with `csv.DictReader` (UTF-8) | ✅ 14 rows. Categories: Breakfast, Main dishes, Desserts, Drinks. Allergens: dairy, egg, gluten, nuts, sesame |
| Breakfast filter (`served` = breakfast or all) | 9 dishes |
| Dinner filter (`served` = dinner or all) | 10 dishes |
| `build_recognizer` + `classify` on synthetic swipe, check and cross paths | ✅ All correct, swipe left/right told apart |
| Same, with a hand wiggling on the spot | ❌ Recognized as **cross** (bug 2) |
| Same, with a still hand | ❌ **ZeroDivisionError** crash (bug 3) |
| DollarPy template size after 4 recognitions | ❌ Grew from 92 to 458 points (bug 4) |
| Live camera run | Not run: needs you in front of the camera |
| Java build / reacTIVision | Nothing to build. Java 26 and reacTIVision 1.5.1 are installed |
| Python 3.11 | ❌ **Not installed.** The Mac has 3.12.4 (anaconda). MediaPipe 0.10.14 works on both |

## 3. Feature checklist

| Feature (from the concept) | Status |
|---|---|
| Marker card shows dish, ingredients, allergens | ❌ Missing (data ready in `menu.csv`) |
| Dish names in English and Arabic | ⚠️ Partial: data only |
| Swipe changes category | ⚠️ Partial: recorder only, no live use |
| Check confirms / sends the order | ⚠️ Partial: recorder only |
| X cancels a dish | ⚠️ Partial: recorder only |
| Bluetooth identifies Mona, Karim, Guest | ❌ Missing |
| Favourites and allergy warnings | ❌ Missing |
| Breakfast/dinner menu by time | ⚠️ Partial: `served` column only |
| Python → Java socket | ❌ Missing |
| Waiter window | ❌ Missing |
| Backup keys 1/2/3, T, "Send anyway?" | ❌ Missing |
| Rotate card for quantity (Phase 3) | ❌ Missing |
| Pie menu with navigator marker (Phase 4) | ❌ Missing |
| Simulator mode, unit tests (Phase 5) | ❌ Missing |

## 4. Bugs found in `record_gestures.py`

| # | Severity | Bug | Evidence / fix |
|---|---|---|---|
| 1 | High | **Tracks the wrong hand.** The frame is mirrored *before* MediaPipe, so with `--hand right`, landmark 16 is your **left** wrist | Same bug was found with real recordings in VdishR. Fix: run MediaPipe on the unmirrored frame, mirror only for display |
| 2 | High | **No "no gesture" answer.** DollarPy always returns the closest template; a hand wiggling on the spot came back as `cross` | Probe: idle wiggle → `('cross', 0.08)`. Fix: minimum score and minimum path length, plus an idle class |
| 3 | Medium | **Crash on a still hand.** A path with no movement → `ZeroDivisionError` inside DollarPy | Probe reproduced it. Fix: reject paths shorter than a minimum length before classifying |
| 4 | Medium | **Templates grow on every recognition.** DollarPy resamples templates in place | 92 → 458 points after 4 calls. Fix: build fresh `Template` copies per call |
| 5 | Low | `gesture_templates.json` is saved to whatever folder you run from, not next to the script | Fix: path relative to `__file__` |

**Also:** the swipe direction uses the mirrored x coordinate. That is right from the user's view, but it must stay consistent once bug 1 is fixed.

## 5. Code quality

- The script is small, readable and commented, with lab sources named. Good base.
- Recording and recognition live in one file; the live "brain" will need the recognition part as a module.
- No tests, no `requirements.txt`, no README.
- Magic numbers to name: visibility 0.5, confidence 0.5, `MIN_POINTS` 10.

## 6. Decision needed before Phase 2

The prompt assumes a working table screen and Python brain, but they don't exist. Every later phase builds on them.

| Option | What it means |
|---|---|
| **A. Port VdishR into DineSense (recommended)** | Copy your own tested VdishR code into this folder and adapt it: load `menu.csv` instead of the hard-coded menu, use DineSense names, add profiles and keys 1/2/3/T. Keeps every lab technology. Phases 2–5 then extend working code. |
| B. Build the missing parts from scratch | Same lab technologies, written new for DineSense. Much more work, re-finding bugs VdishR already fixed. |
| C. Something else | For example, a teammate has the code and hasn't shared it yet. |

Either A or B is "rebuilding a missing component", so I need your OK.

## 7. Plan for Phases 2–5 (assuming option A)

| Phase | Work | Notes |
|---|---|---|
| 0 (after your OK) | `git init`. Port VdishR: Swing table + TUIO client, Python brain (live DollarPy classifier, Bleak, socket 65434), waiter window. Load `menu.csv`; add Mona/Karim/Guest; keys 1/2/3, T, "Send anyway?" Fix bugs 1–5 in the recorder | Commit |
| 2 GUI | Table screen is **Swing**, so add **FlatLaf** (Apache-2.0) as `lib/flatlaf-*.jar`. Dark tabletop theme, 24 pt+ text, English + Arabic names (Arabic-capable font such as Noto Sans Arabic (OFL, needs your OK)), allergen badges, red conflict warning, order panel with total in EGP, status bar (profile, mode, TUIO, socket, last gesture), 150–250 ms animations. Credit in README "Third-party" | Commit |
| 3 Spin quantity | Per-session last angle; delta normalised to −180..+180; ignore < 2°; ±1 per 30° (`QUANTITY_STEP_DEG`); `INVERT_ROTATION` flag; clamp 0–10; greyed "rotate to add" at 0; lifting keeps quantity; only X removes. Ring with ticks, pulse per step, optional click sound | Replaces VdishR's 60° 1–6 rule. Commit |
| 4 Pie menu | `NAVIGATOR_MARKER_ID = 20` (unused). Level 1 categories filtered by mode → level 2 dishes → quantity mode. Slice = floor(angle / (360/n)) with 5° hysteresis; 1.5 s dwell arc or OK gesture; back slice / swipe / lift; favourites first with ★, ⚠ on allergy conflicts | Commit |
| 5 Testing | Simulator keys (arrows ±15° navigator, A/D selected card, number keys place/lift, Enter OK, Backspace back), unit tests (wrap-around, stepping/clamping, slice hysteresis), end-to-end run in simulator and with reacTIVision | Commit |
| 6 Wrap-up | README (run order, controls table, marker map incl. navigator 20, third-party), REVIEW.md update | Commit |

**Key conflicts to settle:**
- Number keys are wanted for placing cards (Phase 5) *and* 1/2/3 for profiles. Proposal: profiles on F1/F2/F3, or cards on Shift+0–9.
- With 14 dishes (markers 0–13), number keys only reach 0–9.
- **Python 3.11:** install it (for example `brew install python@3.11`), or accept 3.12. MediaPipe 0.10.14 supports both.
