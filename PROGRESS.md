# DineSense: Phase 2 progress scorecard

14 Dec 2026 (updated after gaze). All automated tests pass: 56 Python tests and 288 Java checks across 13 test groups.

> **Rubric source.** No rubric exists inside the project (no `docs/` or `course/`). The Phase 2 grading sheet below is the one copied from Moodle on 3 Nov 2026, in `~/HCI-Project/01-inventory-and-knowledge-base.md`.
>
> **Its items add up to 15 marks (+2 bonus), but Moodle says Phase 2 is worth 40.** Either the sheet is scaled, or my notes miss items. Check the official "Phase 2 Grading Criteria" file. Percentages below are of the 15 listed marks.

> **"Earned now"** means a mark you could demonstrate to an examiner today. Code that works only with simulated input (simulator keys, no real model) is shown as partial and **counted as 0**. That's how an examiner would mark it.

## 1. Rubric items

| # | Rubric item | Marks | Status | Evidence / how to demo | Earned now |
|---|---|---|---|---|---|
| 1 | Display AR object | 1 | ❌ missing | Not started (Lab 10) | 0 |
| 2 | Object tracking | 1 | ✅ done | **Lab 7 YOLO11n** (the lab's `yolo11n.pt`, `model.predict(imgsz=640)`) in `brain/detectors.py`, every 6th frame of the shared camera. Feeds party size, drinks/food served and the phone hint (`Scene.java`). **Verified live:** `yolo_party size=1` in the session log. Demo: run the brain, press **Y** in its window for the boxes | 1 |
| 3 | CRUD content based on context | 2 | ✅ done | The **recognised** diner (face/Bluetooth/keys) creates, reads, updates and deletes their own record: ☆ favourites in the dish pie, ✎ allergies & favourites, **Save for next visits** with consent, **Just this visit**, **Forget me**. Guests get visit-only allergies (and warnings). Staff CRUD in the waiter window's **Profiles** tab with validation; saved to `profiles.csv`, re-read by the brain. `CrudTest` 26 checks. Demo: `--sim`, `1` (Mona), `M`, tap allergens, Save | 2 |
| 4 | Context awareness service (scenario) | 1 | ✅ done | Time of day greys dishes; Bluetooth/face/keys profile (favourites, ⚠ allergies); proactive "Need help?" on an allergy dish, 45 s browsing, confusion or phone. Demo: `table/run.sh --sim`, keys `1`, `T`, `N` + arrows | 1 |
| 5 | Classifying trajectories (skeleton) | 1 | ✅ done | MediaPipe wrist path + DollarPy (`brain/gestures.py`, 14 recorded templates), plus the raised-hand trajectory for help (`brain/help.py`). Demo: `.venv/bin/python -m brain.brain --cam 0`, swipe / ✓ / ✗ / raise a hand | 1 |
| 6 | Face identification | 1 | ✅ done (needs photos) | **Week 6 `face_recognition`** exactly as in `face.ipynb` (¼-size frame, `compare_faces` + closest `face_distance`; tolerance 0.5), plus consent, "Don't recognise me", "Not you? Switch", face > Bluetooth > Guest. Tested with the lab's photo (`FACE|Mona|0.98`). **Enrol real people** in `data/faces/Mona/`, `data/faces/Karim/` before the demo | 1 |
| 7 | Facial expressions monitor | 1 | ✅ done | **Week 6 DeepFace** `analyze(actions=['emotion'])` with the OpenCV face detector, every 5th frame, 10-frame smoother → confusion > 5 s offers help; 30 s satisfaction sample after serving on the waiter window; camera-on icon. **Verified live:** expression → `expression_confused` → `help_offer` in the log. Caveat: DeepFace often reads a neutral face as "fear" | 1 |
| 8 | Gaze tracking reports or hits | 2 | ✅ done (calibrate live once) | **Lab 8 method**: dlib frontal detector + 68-landmark predictor (same model) → pupil + head features → 9-dot calibration (`G`) → about 10 gaze points/s. **Hits**: `gaze_hit` / `gaze_dwell` per pie slice, dish and panel in the session log. **Report**: `evaluation/gaze_report.py` draws the heatmap exactly as `Heatmap.ipynb` (seaborn kdeplot over a table screenshot; reproduces the lab's own data with `--lab`) and prints hits per target. Verified: detector loads and runs on live frames without errors; `GazeTest` 22 + `test_gaze.py` 10. **Not yet measured:** live accuracy after a real calibration | 2 |
| 9 | Evaluation experiment | 2 | 🟡 ready, not run | `evaluation/study_protocol.md` (field study, 8–10 people, paper vs DineSense, 4 tasks, consent script); session CSV logging; on-table SUS (`Q`); task markers `[ ]`. **No participants yet** | 0 |
| 10 | Writing results | 2 | 🟡 tooling only | `evaluation/analyze.py` prints task times, error rate, SUS mean/SD, help stats, and saves charts. Needs real data | 0 |
| 11 | Evaluation feedback | 1 | ❌ missing | Needs results first | 0 |
| — | **Bonus** | +2 | 🟡 candidate | **Call for assistance**: 3 triggers, reason picker, waiter alert with escalation, cancel, proactive offers (`HelpTest` 31 checks). Also SUS on the table | likely +1–2 |
| | **Total** | **15** | | | **9 / 15** |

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
| **Marks demonstrable now** | **9 / 15 = 60 %** (+ bonus candidate) |
| Work done, weighted by marks (the ready experiment and results tooling at 50 %) | 9 + 1 + 1 = **11 / 15 = 73 %** |

## 3. Path to 80 % (12 of 15 marks)

Done since the first scorecard: YOLO, expressions, face ID, CRUD, gaze (+7). **3 more marks** reach 80 %; all 6 remaining marks for 100 %:

| Order | Task | Marks | Effort | Marks/hour |
|---|---|---|---|---|
| 1 | **Run the evaluation experiment** with 8–10 participants, following `evaluation/study_protocol.md` | 2 | 5 h | 0.4 |
| 2 | **Write results**: run `analyze.py` on the study data; write method, results, limitations | 2 | 3 h | 0.67 |
| 3 | **Evaluation feedback**: fix the top 2–3 findings, show before/after | 1 | 2 h | 0.5 |
| 4 | **AR object** (Lab 10) | 1 | 4 h | 0.25 |
| | **Total to 15 / 15** | +6 | **about 14 h** | |

80 % (12 / 15) is reached by the experiment + results (rows 1–2). Rows 1–3 must run in order: results need the experiment, and feedback needs the results.

**Before any demo:** enrol face photos in `data/faces/` (15 minutes); calibrate gaze once (`G`) and look at the pie to check the hits.

## 4. Live demo risks and fallbacks

| Risk | Fallback |
|---|---|
| A model is slow or fails on the day | Measured on this M1: YOLO about 65 ms, DeepFace about 21 ms, face_recognition about 26 ms per call, on staggered frames. One failing detector never stops the others (`FrameHub`); fall back to simulator keys F/E/S/P |
| DeepFace misreads a neutral face as "fear" | It only *offers* help (once per 2 minutes) and never calls; say so if asked |
| First start after a fresh install downloads DeepFace weights (about 6 s) | Run the brain once before the demo |
| Only one person-facing camera, and reacTIVision needs the other | The brain opens the person camera **once** and shares its frames (`FrameHub`). reacTIVision keeps the table camera. **This needs 2 cameras** (laptop + iPhone Continuity), which we have used before. With only one, run reacTIVision and use `--sim` for the menu card |
| Raised hand misfires, or the hand is out of view | HELP button, HELP card (marker 30) and `H` key |
| Face match is wrong | "Not you? Switch" goes to Guest in one tap; keys 1/2/3 override everything |
| Python brain crashes | The table keeps running (status "Waiting") and reconnects every 2 s; use keys |
| Terminal lacks Camera or Desktop permission | Grant both in System Settings → Privacy & Security before the demo; start the brain in a visible Terminal window |
| Waiter window hidden behind the table | It comes to the front on every request; arrange both windows before the demo |
| `mediapipe 0.10.14` is gone from PyPI | Use the existing `.venv`. Don't recreate it on demo day |

## 5. Open items

- ~~`TableState.java` over 800 lines~~: split into `HelpController`, `SensingController`, `PeopleController` and `StudyController` (TableState 799 lines; no behaviour change, all tests unchanged and passing).
- GitHub is up to date to `2d4c624`; the gaze commit is local until pushed.
- The **Phase 2 marks discrepancy** (15 listed vs 40 announced) needs checking against the official sheet.
- **Lab files** are in `~/Desktop/University/HCI/labs-phase2/`, outside the repo: course material, plus `models/yolo11n.pt`, which is git-ignored.
