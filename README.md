# DineSense

A tangible smart restaurant ordering table (HCI course project, ESLSCA, Fall 2026).

Diners order at a shared table with **one marker card as the whole menu**:
1. Put the card on the table and **turn it** to pick a category in a pie menu: Breakfast, Main dishes, Desserts or Drinks.
2. **✓ check gesture** opens that category's pie of dishes.
3. Turn to a dish and **✓** again, then turn the card to set how many.
4. **✓** confirms.

**Hand gestures** (MediaPipe + DollarPy) choose, cancel and move between slices. **Bluetooth** recognises returning customers for favourites and allergy warnings. **The clock** decides which dishes can be ordered now; breakfast dishes are greyed out at dinner.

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
| ✗ **cross gesture** | Answer "no" to Send anyway; otherwise remove the last dish changed |
| ← → **swipe gestures** | Previous / next slice (in quantity mode: back to the dishes); with the card lifted: previous / next category |
| **Back slice** | In a dish pie: back to the categories |
| **Lift the menu card** | Closes the pie; the order is kept |
| `1` `2` `3` | Customer Mona / Karim / Guest (overrides Bluetooth) |
| `0` | Customer from Bluetooth again |
| `T` | Breakfast / dinner time |
| `Enter` / `Esc` | Same as ✓ / ✗ |
| `Backspace` | Back one level in the pie; otherwise previous category |
| `←` `→` | Previous / next slice or category |
| `H` | Show / hide the key list |

**Simulator only (`--sim`):**

| Key | What it does |
|---|---|
| `N` | Put down / lift the menu card |
| `←` `→` | Turn the menu card 15° |

**Other screen details:**
- Dishes not served at the current time stay in the pie but are greyed and labelled, e.g. "breakfast only". Choosing one says so.
- Favourite dishes come first with ★.
- Dishes with the customer's allergens show ⚠ in red.
- A dish left at quantity 0 is not added to the order.

## The menu card

- By default **any** reacTIVision marker works as the menu card, so you can use any card from the `default` fiducial set. Only one card is used at a time.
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

Gesture thresholds are in `brain/config.py`.

## Tests

```bash
tests/run_all_tests.sh
```
No cameras needed. It runs:

| Test | Checks |
|---|---|
| `tests/python/test_brain.py` | 19 unittest tests: gestures, Bluetooth matching, real socket |
| `TableStateTest` | 40 checks: order rules, menu, settings |
| `SpinTest` | 25 checks: angle wrap-around, jitter, 30° stepping, radian rounding, clamping |
| `SlicesTest` | 17 checks: slice index and hysteresis |
| `PieMenuTest` | 31 checks: the menu card flow, availability, dwell option |
| `SimulatorTest` | 16 checks: the whole demo by keyboard |
| `EndToEndTest` | 16 checks: real Python socket, reacTIVision-style UDP, real TUIO client |

Screenshots go to `tests/results/`.

## Project layout

| Path | What |
|---|---|
| `brain/` | Python brain: `gestures.py` (MediaPipe → DollarPy), `context.py` (bleak), `link.py` (socket), `brain.py` (main), `config.py` |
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
