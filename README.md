# DineSense

A tangible smart restaurant ordering table (HCI course project, ESLSCA, Fall 2026).

Diners order at a shared table with **one marker card as the whole menu**:
1. Put the card on the table and **turn it** to pick a category in a pie menu: Breakfast, Main dishes, Desserts or Drinks.
2. **✓ check gesture** opens that category's pie of dishes.
3. Turn to a dish and **✓** again, then turn the card to set how many.
4. **✓** confirms.

**Hand gestures** (MediaPipe + DollarPy) choose, cancel and move between slices. **Bluetooth** recognises returning customers for favourites and allergy warnings. **The clock** decides which dishes can be ordered now; breakfast dishes are greyed out at dinner.

**Phase 2 additions:**
- **Call for assistance:** HELP button, HELP card or a raised hand, then a reason. The waiter window flashes, sounds an alert, and has an "On my way" button.
- **Face identification with consent** (Week 6 face_recognition), expression signals (Week 6 DeepFace), and YOLO11n table context (Lab 7: party size, drinks/food served, phone hint). All run on the shared person camera.
- **Evaluation support:** session logs, an on-table SUS questionnaire, a study protocol and an analysis script.

```
reacTIVision (camera A) --TUIO/UDP 3333--> Java table screen --orders--> waiter window
Python brain (camera B: MediaPipe + DollarPy, Bluetooth: bleak) --socket 65434--> Java table screen
```

## Run order

Requirements: macOS, Java 11 or newer, Python 3.11/3.12 (the `.venv` folder is ready to use).

1. **reacTIVision** (Lab 1): open `reacTIVision.app`, point its camera at the table.
2. **Python brain** (run it in the Terminal app, which has camera access):
   ```bash
   .venv/bin/python -m brain.brain --cam 0
   ```
   - The camera that watches the diner's hands is chosen with `--cam`; try `--cam 1` if 0 is wrong.
   - Options: `--hand left`, `--no-bluetooth` (always Guest), `--no-camera`.
   - The window shows the skeleton, the current customer and the last gesture. Q quits.
3. **Java table:**
   ```bash
   table/run.sh
   ```
   - Opens the table screen and the waiter window.
   - Start order does not matter: the table reconnects to Python every 2 seconds.

**Phase 2 detectors** (the brain loads whichever are installed and says so at start):

| Detector | Lab | How it runs | Needs |
|---|---|---|---|
| YOLO11n | Lab 7 | Every 6th frame | `models/yolo11n.pt` (the Lab 7 file; git-ignored, copy it in) |
| DeepFace emotion | Week 6 | Every 5th frame | Downloads its weights on the first run |
| face_recognition | Week 6 | Every 15th frame | Photos in `data/faces/<Name>/` |
| Gaze (dlib 68 landmarks) | Lab 8 | Every 3rd frame | Calibrate with `G` on the table |

- All of them share the one person camera.
- Press **Y** in the brain window for YOLO boxes.

**Installing the Phase 2 libraries into the `.venv`**, keeping MediaPipe's numpy and OpenCV:
1. Install ultralytics, cmake, face_recognition and setuptools below 81:
   ```bash
   .venv/bin/pip install ultralytics cmake "setuptools<81" face_recognition
   ```
2. Install deepface and retina-face **without** their dependencies:
   ```bash
   .venv/bin/pip install --no-deps deepface==0.0.105 retina-face==0.0.19
   ```
3. Install deepface's other dependencies:
   ```bash
   .venv/bin/pip install gdown onnxruntime pandas
   ```

Step 2 skips their `opencv-contrib-python-headless` dependency, which would replace our OpenCV and break the camera windows.

**No cameras?** Run the simulator:
```bash
table/run.sh --sim
```
Python is optional in this mode.

**First time only:**
- Record gestures:
  ```bash
  .venv/bin/python record_gestures.py
  ```
  Press 1/2/3 to pick swipe, check or cross, then SPACE to start and stop each sample. Record at least 5 of each.
- Check them:
  ```bash
  .venv/bin/python record_gestures.py --test
  ```
- Put your phone's Bluetooth name in `profiles.csv`. To list nearby devices:
  ```bash
  .venv/bin/python -m brain.context
  ```

## Controls

| Input | What it does |
|---|---|
| **Put the menu card down** | Opens the pie of categories (all four, at any time of day) |
| **Turn the menu card** | Moves the highlighted slice (5° hysteresis at borders); in quantity mode, every 30° clockwise = +1, counter-clockwise = −1 (0–10) |
| ✓ **check gesture** | Category → its dishes · dish → set its quantity · quantity → done. With the card lifted: send the order ("Send anyway?" on an allergy conflict) |
| ✗ **cross gesture** | Answer "no" to Send anyway; close the help picker; otherwise remove the last dish changed |
| **HELP button** (top right, tap or click) | Call for assistance: pick a reason (tap, turn the menu card or ✓); "Something else" after 5 s |
| **HELP card** (marker 30) | Same as the HELP button |
| 🙋 **raised hand** (above the head for 1 s) | Same as the HELP button. Eating and touching the face never count; gestures pause while the hand is up |
| **Cancel request** (on the status card) | Cancels a sent help request |
| ← → **swipe gestures** | Previous / next slice (in quantity mode: back to the dishes); with the card lifted: previous / next category |
| **Back slice** | In a dish pie: back to the categories |
| **Lift the menu card** | Closes the pie; the order is kept |
| `1` `2` `3` | Customer Mona / Karim / Guest (overrides Bluetooth) |
| `0` | Customer from Bluetooth again |
| `T` | Breakfast / dinner time |
| `Enter` / `Esc` | Same as ✓ / ✗ |
| `Backspace` | Back one level in the pie; otherwise previous category |
| `←` `→` | Previous / next slice or category |
| `H` | Call for assistance (same as the HELP button) |
| `K` | Show / hide the key list |
| `M` / **✎ button** (order panel) | My allergies & favourites: tap allergens (or 1–5), remove favourites, then **Save for next visits** (Enter), **Just this visit** or **Cancel** (Esc). **Forget me** (tap twice) deletes your saved record |
| `V` / **☆ button** (under the dish pie) | Add or remove the highlighted dish as a favourite |
| `G` | Gaze calibration: look at 9 dots, about 16 s (Lab 8) |
| `J` | Show / hide the gaze dot and what it is on |
| `Q` | SUS questionnaire (end of a study session): tap, 1–5, ← →, or turn the card; Enter confirms; Backspace goes back |
| `[` / `]` | Start / end a study task (logged) |
| Consent card: `Enter` / `Esc` | Allow / don't allow face recognition |

**Simulator only (`--sim`):**

| Key | What it does |
|---|---|
| `N` | Put down / lift the menu card |
| `←` `→` | Turn the menu card 15° |
| `F` | Fake face match (cycles Mona / Karim) |
| `E` | Fake confusion (shows "Need help?") |
| `S` | Fake "food served" (starts the 30 s expression sample) |
| `P` | Party size 1–6, then back to the camera's count |

**Other screen details:**
- Dishes not served at the current time stay in the pie but are greyed and labelled, e.g. "breakfast only". Choosing one says so.
- Favourite dishes come first with ★.
- Dishes with the customer's allergens show ⚠ in red.
- A dish left at quantity 0 is not added to the order.

## The menu card

- By default **any** reacTIVision marker works as the menu card, except the HELP card, so you can use any card from the `default` fiducial set. Only one card is used at a time.
- **HELP card = marker 30** (`help_marker` in `table/config.properties`). Print it from the `default` fiducial set.
- To use one specific marker, set `menu_marker` in `table/config.properties`.
- Dishes, prices and allergens come from `menu.csv`; its `marker_id` column is now only the dish number. Customers come from `profiles.csv`.

## Settings

`table/config.properties` (restart the table after changing):

| Setting | Meaning |
|---|---|
| `menu_marker=any` | Or a marker number, e.g. `menu_marker=0` |
| `invert_rotation=true` | Use if turning clockwise moves the highlight or number backwards (mirrored camera) |
| `dwell_select=true` | Also choose by holding the card still for 1.5 s (a progress arc shows), besides ✓ |
| `click_sound=false` | No click on each quantity step |
| `help_marker=30` | The HELP card's marker number |

Gesture thresholds are in `brain/config.py`.

## Gaze (Lab 8)

**How it works:**
1. The brain finds the **68 dlib facial landmarks** on the person-camera frames, the same detector and model as Lab 8.
2. In each eye region it takes the pupil as the centre of the darkest pixels, and adds the head direction from the nose tip.
3. A **9-dot calibration** (press `G` and follow the dots) fits a mapping to the screen.
4. The table then gets about 10 gaze points a second.

**What gets recorded:**
- **Hits:** looking at a pie slice, dish or panel for 300 ms or more logs `gaze_hit`. Moving away logs `gaze_dwell` with the milliseconds.
- **Raw points:** `logs/gaze_<session>.csv` in the Lab 8 format (`X, Y` pixels, like `data-6.csv`).
- **Screenshot:** `logs/gaze_bg_<session>.png`, saved 1 s after a calibration finishes.

**Reports:**
```bash
.venv/bin/python evaluation/gaze_report.py
```
This draws the heatmap exactly as in Lab 8's `Heatmap.ipynb` (seaborn `kdeplot` over the screenshot) and prints the hits per target. To reproduce the lab's own heatmap from its data:
```bash
.venv/bin/python evaluation/gaze_report.py --lab
```

**Accuracy:** webcam gaze is coarse, a few centimetres on screen. It's enough to tell pie slices and panels apart, not single words. Recalibrate (`G`) if the person moves.

## Waiter window

**Help requests** arrive as a flashing red card with a two-tone sound. Each card shows:
- reason, time and customer
- allergies and the current order
- any allergy conflicts

Press **On my way** to answer. Unanswered requests re-alert every 60 s; the table then shows "Still waiting — we've alerted the staff again".

The top line shows table status: party size, drinks and food served, and the mood signal. **Food served** starts the 30 s expression sample.

## Customer profiles (CRUD by context)

**Diners**, on the table. The record being edited is the customer the table recognised by face, Bluetooth or keys:
- ☆ on a dish adds a favourite. ✎ opens allergies and favourites.
- Changes apply at once **for this visit**. **Save for next visits** writes `profiles.csv` after the consent line on the panel.
- **Guests** can declare allergies for their visit and get warnings, but nothing is saved.
- **Forget me** deletes the record. Staff delete face photos by hand.

**Staff**, in the waiter window's **Profiles** tab:
- Add, edit and delete customers: name, Bluetooth device, allergies, favourite dish numbers.
- **Save** checks names, known allergens and dish numbers before writing.
- The Python brain re-reads `profiles.csv` on every Bluetooth scan.

## Privacy

| Data | What happens |
|---|---|
| Faces | Recognised **only after the diner taps Allow** on the one-time consent card. "Don't recognise me" switches face identification off in the Python brain (`PRIVACY|face=off`). "Not you? Switch" goes back to Guest and ignores that face for the rest of the visit |
| Face encodings vs photos | Only face encodings are compared. Camera frames, photos and video are **never stored**. Enrolment photos stay in `data/faces/<Name>/` on this computer; that folder is git-ignored |
| Camera indicator | A green "camera on" icon shows whenever face or expression readings arrive |
| Expressions | A smoothed signal (majority of 10 frames), never a single frame. It is only used to *offer* help and as a satisfaction signal next to SUS, never as a measure on its own |
| Allergies | Allergies and favourites live in `profiles.csv` (demo profiles only). Diners decide what is saved, and can delete it (**Forget me**) |
| Study logs | `logs/` holds events and SUS answers, with no names except the demo profile name. Git-ignored |

## Evaluation (Lecture 8)

- **Protocol:** `evaluation/study_protocol.md`: field study, 8–10 participants, paper menu vs DineSense, tasks, measures and the consent script.
- **During a session:**
  - Every event goes to `logs/session_<date_time>.csv` (path printed at start).
  - Press `[` / `]` around each task.
  - Press `Q` for the SUS questionnaire, which saves to `logs/sus.csv`.
- **Analysis:**
  ```bash
  .venv/bin/python evaluation/analyze.py
  ```
  It prints task times, error rate, allergy warnings, help statistics and SUS, and saves charts to `evaluation/charts/`.

## Tests

```bash
tests/run_all_tests.sh
```
No cameras needed. It runs:

| Test | Checks |
|---|---|
| `tests/python/` | 56 unittest tests (lab-model tests run when the lab photo is on this Mac): gestures, Bluetooth, real socket, raised hand, frame sharing, expression smoothing, privacy switch, analysis script |
| `TableStateTest` | 40 checks: order rules, menu, settings |
| `SpinTest` | 25 checks: angle wrap-around, jitter, 30° stepping, radian rounding, clamping |
| `SlicesTest` | 17 checks: slice index and hysteresis |
| `PieMenuTest` | 31 checks: the menu card flow, availability, dwell option |
| `SimulatorTest` | 16 checks: the whole demo by keyboard |
| `EndToEndTest` | 16 checks: real Python socket, reacTIVision-style UDP, real TUIO client |
| `HelpTest` | 31 checks: help state machine (sent / acknowledged / escalated / cancelled), triggers, offers |
| `SusTest` | 20 checks: SUS scoring, questionnaire input, task and correction logging |
| `CrudTest` | 26 checks: save/load/validate profiles, guest visit-only allergies, favourites, save, cancel, forget me, staff edits |
| `GazeTest` | 22 checks: gaze hits on panels and pie slices, 9-dot calibration, fixations, raw points |
| `SensingTest` | 35 checks: profile priority and consent, expression confusion and satisfaction, YOLO scene rules |

Screenshots go to `tests/results/`.

## Project layout

| Path | What |
|---|---|
| `brain/` | Python brain: `gestures.py` (MediaPipe → DollarPy), `help.py` (raised hand), `sensors.py` (shared frames, smoothing, privacy), `context.py` (bleak), `link.py` (socket), `brain.py` (main), `config.py` |
| `evaluation/` | `study_protocol.md`, `analyze.py` |
| `data/faces/` | Enrolment photos (local only) |
| `record_gestures.py` | Record and test gesture templates → `gesture_templates.json` |
| `table/src/dinesense/` | Java table: `Main`, `TableState` (rules), `TuioBridge`, `BrainLink`, `PieMenu`/`Slices`/`Spin` (rotation logic), painters, `WaiterWindow`, `Simulator` |
| `table/lib/` | `libTUIO.jar` (Lab 1), `flatlaf-3.8.jar` |
| `menu.csv`, `profiles.csv` | Data |
| `REVIEW.md` | Review and change log |

## Third-party

| What | Used for | License | Source |
|---|---|---|---|
| **FlatLaf 3.8** (`table/lib/flatlaf-3.8.jar`) | Dark look and feel for the Swing windows | Apache-2.0 | https://github.com/JFormDesigner/FlatLaf; Maven Central `com.formdev:flatlaf:3.8` (SHA-1 checked) |
| **TUIO11_JAVA** (`table/lib/libTUIO.jar`) | Lab 1 TUIO client for reacTIVision | LGPL-3.0 (`table/lib/libTUIO-LICENSE.txt`) | Course Lab 1; https://github.com/mkalten/TUIO11_JAVA |
| reacTIVision 1.5.1 | Finds the fiducial markers | GPL | Course Lab 1; https://reactivision.sourceforge.net |
| MediaPipe 0.10.14, OpenCV, DollarPy, bleak | Gestures and Bluetooth (Lab 3, Week 5) | Apache-2.0 / Apache-2.0 / MIT / MIT | `requirements.txt`, `requirements-lock.txt` |

**Other notes:**
- Fonts are the macOS system fonts Avenir Next (English) and Geeza Pro (Arabic); none are bundled.
- Icons are drawn in code, and the click sound is generated in code.
- No application code was copied from GitHub; FlatLaf is used as a library only.
- The pie menu follows the common radial / marking-menu pattern; it was written for this project.
