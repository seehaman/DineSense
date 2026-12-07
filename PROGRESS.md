# DineSense: Phase 2 progress scorecard

8 Dec 2026, commit `929bb53`. All automated tests pass: 39 Python tests and 240 Java checks across 10 test groups.

> **Rubric source.** No rubric exists inside the project (no `docs/` or `course/`). The Phase 2 grading sheet below is the one copied from Moodle on 3 Nov 2026, in `~/HCI-Project/01-inventory-and-knowledge-base.md`.
>
> **Its items add up to 15 marks (+2 bonus), but Moodle says Phase 2 is worth 40.** Either the sheet is scaled, or my notes miss items. Check the official "Phase 2 Grading Criteria" file. Percentages below are of the 15 listed marks.

> **"Earned now"** means a mark you could demonstrate to an examiner today. Code that works only with simulated input (simulator keys, no real model) is shown as partial and **counted as 0**. That's how an examiner would mark it.

## 1. Rubric items

| # | Rubric item | Marks | Status | Evidence / how to demo | Earned now |
|---|---|---|---|---|---|
| 1 | Display AR object | 1 | ❌ missing | Not started (Lab 10) | 0 |
| 2 | Object tracking | 1 | 🟡 partial | Rules done and tested: `Scene.java` (party size, drinks/food served, phone hint), `SEEN|` protocol, `SensingTest`. **The YOLO11n model is not added** (lab notebook unreadable, see section 5). Demo now only with simulator keys `P` and `S` | 0 |
| 3 | CRUD content based on context | 2 | ❌ missing | Order create/update/delete exists, but no diner- or staff-editable content tied to context (e.g. edit favourites/allergies) | 0 |
| 4 | Context awareness service (scenario) | 1 | ✅ done | Time of day greys dishes; Bluetooth/face/keys profile (favourites, ⚠ allergies); proactive "Need help?" on an allergy dish, 45 s browsing, confusion or phone. Demo: `table/run.sh --sim`, keys `1`, `T`, `N` + arrows | 1 |
| 5 | Classifying trajectories (skeleton) | 1 | ✅ done | MediaPipe wrist path + DollarPy (`brain/gestures.py`, 14 recorded templates), plus the raised-hand trajectory for help (`brain/help.py`). Demo: `.venv/bin/python -m brain.brain --cam 0`, swipe / ✓ / ✗ / raise a hand | 1 |
| 6 | Face identification | 1 | 🟡 partial | Consent card, "Don't recognise me", "Not you? Switch", face > Bluetooth > Guest priority, `FACE|` protocol, `data/faces/` enrolment folder, privacy switch to Python. **The recognition model is not added.** Demo now only with simulator key `F` | 0 |
| 7 | Facial expressions monitor | 1 | 🟡 partial | 10-frame smoother (`brain/sensors.py`), confusion > 5 s → offer help, 30 s satisfaction sample after serving, shown on the waiter window, camera-on icon (`ExpressionMonitor.java`). **The expression model is not added.** Demo: simulator keys `E`, `S` | 0 |
| 8 | Gaze tracking reports or hits | 2 | ❌ missing | Not started (Lab 8 dlib landmarks + heatmap) | 0 |
| 9 | Evaluation experiment | 2 | 🟡 ready, not run | `evaluation/study_protocol.md` (field study, 8–10 people, paper vs DineSense, 4 tasks, consent script); session CSV logging; on-table SUS (`Q`); task markers `[ ]`. **No participants yet** | 0 |
| 10 | Writing results | 2 | 🟡 tooling only | `evaluation/analyze.py` prints task times, error rate, SUS mean/SD, help stats, and saves charts. Needs real data | 0 |
| 11 | Evaluation feedback | 1 | ❌ missing | Needs results first | 0 |
| — | **Bonus** | +2 | 🟡 candidate | **Call for assistance**: 3 triggers, reason picker, waiter alert with escalation, cancel, proactive offers (`HelpTest` 31 checks). Also SUS on the table | likely +1–2 |
| | **Total** | **15** | | | **2 / 15** |

Also asked for in your brief, all done:
- call for assistance (Task 1)
- logging + SUS + protocol + analysis (Task 5)
- simulator keys H/F/E/S/P (Task 6)
- unit tests for the help state machine, profile priority, expression smoothing and SUS scoring
- README: run order, controls, marker map (menu = any, **HELP = 30**), privacy, credits

There's no NAVIGATOR marker any more; one menu card does that job.

## 2. Overall completion

| Measure | Value |
|---|---|
| **Marks demonstrable now** | **2 / 15 = 13 %** (+ bonus candidate) |
| Work done, weighted by marks (partials at 50 %, the ready experiment at 50 %) | 1 + 1 + 0.5 + 0.5 + 0.5 + 1 + 0.5 = **5 / 15 = 33 %** |

The jump from 13 % to about 50 % is small, because Tasks 2–4 only need their model wrappers. The sensing layer is already built and tested.

## 3. Path to 80 % (12 of 15 marks)

The smallest set of tasks, ordered by marks per hour:

| Order | Task | Marks | Effort | Marks/hour |
|---|---|---|---|---|
| 0 | **Log in to Moodle in Chrome** so I can read the Week 6 and Lab 7 notebooks (you must do this; I won't type credentials) | unlocks 2, 6, 7 | 0.1 h (you) | — |
| 1 | **Write results**: run `analyze.py` on the study data; write method, results, limitations | 2 | 3 h | 0.67 |
| 2 | **YOLO11n wrapper** per Lab 7 (install `ultralytics`, about 700 MB with PyTorch): a `Processor` in `brain/sensors.py` that sends `SEEN|` | 1 | 2 h | 0.5 |
| 3 | **Expression model wrapper** per Week 6: a `Processor` that feeds `ExpressionSmoother` and sends `EXPR|` | 1 | 2 h | 0.5 |
| 4 | **CRUD by context**: diners add/remove favourites and allergies on the table (with consent); staff edit profiles; saved to `profiles.csv` | 2 | 4 h | 0.5 |
| 5 | **Evaluation feedback**: fix the top 2–3 study findings, show before/after | 1 | 2 h | 0.5 |
| 6 | **Run the evaluation experiment** with 8–10 participants, following the protocol | 2 | 5 h | 0.4 |
| 7 | **Face recognition wrapper** per Week 6 + enrol Mona/Karim photos in `data/faces/` | 1 | 3 h | 0.33 |
| | **Total to 12 / 15 (80 %)** | +10 | **about 21 h** | |

**Beyond 80 %:** gaze heatmap of pie slices (Lab 8, 2 marks, about 5 h) and an AR dish preview (Lab 10, 1 mark, about 4 h).

## 4. Live demo risks and fallbacks

| Risk | Fallback |
|---|---|
| A model library won't install or is too slow on the M1 | The detectors run every Nth frame and one failing detector never stops the others (`FrameHub`). Demo that feature with simulator keys F/E/S/P and say so honestly |
| Only one person-facing camera, and reacTIVision needs the other | The brain opens the person camera **once** and shares its frames (`FrameHub`). reacTIVision keeps the table camera. **This needs 2 cameras** (laptop + iPhone Continuity), which we have used before. With only one, run reacTIVision and use `--sim` for the menu card |
| Raised hand misfires, or the hand is out of view | HELP button, HELP card (marker 30) and `H` key |
| Face match is wrong | "Not you? Switch" goes to Guest in one tap; keys 1/2/3 override everything |
| Python brain crashes | The table keeps running (status "Waiting") and reconnects every 2 s; use keys |
| Terminal lacks Camera or Desktop permission | Grant both in System Settings → Privacy & Security before the demo; start the brain in a visible Terminal window |
| Waiter window hidden behind the table | It comes to the front on every request; arrange both windows before the demo |
| `mediapipe 0.10.14` is gone from PyPI | Use the existing `.venv`. Don't recreate it on demo day |

## 5. Blocked or recorded, not done

- **Lab notebooks unreadable.** Moodle in Chrome showed the login page on 8 Dec. Per your rule I stopped and did not type credentials. Week 6 (faces, expressions) and Lab 7 (YOLO11n) are needed to follow the lab method exactly.
- **Heavy installs approved but not done yet**, because which libraries to install depends on the notebooks.
- **`TableState.java` is 945 lines**, over the 800-line rule. Split help, sensing and SUS into their own controllers next.
- **GitHub is behind.** The commits since `36600bb` (menu card, Phase 2 tasks) are not pushed.
- The **Phase 2 marks discrepancy** (15 listed vs 40 announced) needs checking against the official sheet.
