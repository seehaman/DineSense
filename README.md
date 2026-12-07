# DineSense

A tangible smart restaurant ordering table (HCI course project, ESLSCA, Fall 2026).

Diners order at a shared table:
- **Dish cards** (reacTIVision markers) show each dish with its ingredients and allergens. Turning a card sets how many.
- **A round NAVIGATOR card** opens a pie menu that you turn to browse.
- **Hand gestures** (MediaPipe + DollarPy) change the category, confirm, or cancel.
- **Bluetooth** recognises returning customers for favourites and allergy warnings.
- **The clock** picks the breakfast or dinner menu.

```
reacTIVision (camera A) --TUIO/UDP 3333--> Java table screen --orders--> waiter window
Python brain (camera B: MediaPipe + DollarPy, Bluetooth: bleak) --socket 65434--> Java table screen
```

## Run order

Requirements: macOS, Java 11 or newer, Python 3.11/3.12 (the `.venv` folder is ready to use).

1. **reacTIVision** (Lab 1): open `reacTIVision.app`, point its camera at the table.
2. **Python brain:**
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
| **Place a dish card** | Shows the dish (English + Arabic, ingredients, allergen badges, price) at quantity 0 |
| **Turn a dish card** | Every 30° clockwise = +1, counter-clockwise = −1 (0–10). Ring with ticks shows the quantity |
| **Lift a dish card** | The dish stays in the order with its quantity |
| **Place the NAVIGATOR (20)** | Opens the pie of categories (breakfast or dinner) |
| **Turn the NAVIGATOR** | Moves the highlighted slice; in quantity mode changes the quantity (30° rule) |
| **Hold the NAVIGATOR still 1.5 s** | Selects the slice (progress arc), after you have turned it |
| **Lift the NAVIGATOR** | Closes the pie menu |
| ✓ **check gesture** | Pie open: select / done. Pie closed: send the order (asks "Send anyway?" on an allergy conflict) |
| ✗ **cross gesture** | Answer "no" to Send anyway; otherwise remove the last dish touched |
| ← → **swipe gestures** | Previous / next category, or previous / next slice when the pie is open (back in quantity mode) |
| `1` `2` `3` | Customer Mona / Karim / Guest (overrides Bluetooth) |
| `0` | Customer from Bluetooth again |
| `T` | Breakfast / dinner menu |
| `Enter` / `Esc` | Same as ✓ / ✗ |
| `Backspace` | Back one level in the pie; otherwise previous category |
| `←` `→` | Category (or turn the navigator in simulator mode) |
| `H` | Show / hide the key list |

**Simulator only (`--sim`):**

| Key | What it does |
|---|---|
| `Shift` + `0`…`9` | Place / lift dish card 0–9 |
| `Shift` + `Q` `W` `E` `R` | Place / lift dish cards 10–13 |
| `N` | Place / lift the NAVIGATOR |
| `←` `→` | Turn the navigator 15° |
| `A` `D` | Turn the last placed dish card 15° |

Number keys alone stay as the customer keys, so simulated cards use `Shift`.

## Marker IDs

Print the cards from reacTIVision's `default` fiducial set.

| ID | Card | ID | Card |
|---|---|---|---|
| 0 | Foul Medames | 7 | Grilled kofta |
| 1 | Ta'ameya plate | 8 | Hawawshi |
| 2 | Shakshuka | 9 | Pistachio Kunafa |
| 3 | Feteer with honey | 10 | Om Ali |
| 4 | Chicken Fattah | 11 | Rice pudding |
| 5 | Koshary | 12 | Fresh mango juice |
| 6 | Molokhia with rice | 13 | Hibiscus |
| **20** | **NAVIGATOR** (`PieMenu.NAVIGATOR_MARKER_ID`) | | |

Dishes, prices and allergens come from `menu.csv`. Customers come from `profiles.csv`.

## Settings

`table/config.properties` (restart the table after changing):
- `invert_rotation=true` if turning a card clockwise makes the number go down (mirrored camera).
- `click_sound=false` turns off the click on each quantity step.

Gesture thresholds are in `brain/config.py`.

## Tests

```bash
tests/run_all_tests.sh
```
No cameras needed. It runs:

| Test | Checks |
|---|---|
| `tests/python/test_brain.py` | 19 unittest tests: gestures, Bluetooth matching, real socket |
| `TableStateTest` | 39 checks: order rules |
| `SpinTest` | 22 checks: angle wrap-around, jitter, 30° stepping, clamping |
| `SlicesTest` | 17 checks: slice index and hysteresis |
| `PieMenuTest` | 25 checks: navigator flow |
| `SimulatorTest` | 22 checks: the whole demo by keyboard |
| `EndToEndTest` | 14 checks: real Python socket, reacTIVision-style UDP, real TUIO client |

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
