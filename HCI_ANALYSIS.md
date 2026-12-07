# DineSense: HCI examiner's analysis

Analysis only, 7 Dec 2026. No code was changed.

**Sources:**
- Every file in `~/Desktop/University/HCI/DineSense` (commit `ceef7b9`).
- A clean build and the full test run (`tests/run_all_tests.sh`, all green).
- The live run earlier today: real reacTIVision, real camera gestures, socket connected.
- The course rubrics and lecture notes, from `~/HCI-Project/01-inventory-and-knowledge-base.md`, compiled from Moodle on 3 Nov 2026. That gives the Phase 1 and Phase 2 grading sheets with marks. There is **no `docs/` or `course/` folder in DineSense**, so the rubric comes from there.

> **Your brief describes a different system from the code.** The brief says "marker cards = dishes, rotating a card changes the quantity, a separate navigator marker". Since commit `7ac78fb` (today) the code uses **one marker card as the whole menu**: turn it to a category, ✓ opens the dishes, ✓ on a dish, turn for quantity, ✓ to confirm. Dish cards and the navigator no longer exist. Everything below grades **the code as it is now**. Make your slides, scenario and spoken pitch match it, or the examiner will catch the contradiction.

---

## 1. What actually exists

| Feature | Status | Evidence |
|---|---|---|
| TUIO marker from the camera, shown on screen | **WORKING** | `TuioBridge.java` (Lab 1 client). Live log "Receiving TUIO frames from reacTIVision". `EndToEndTest` sends reacTIVision-style UDP |
| One menu card → pie of 4 categories → pie of dishes → quantity | **WORKING** | `PieMenu.java`, `Slices.java`, `TableState.pieSelect()`. `PieMenuTest` (31 checks) |
| Turn to change quantity (30° = 1, 0–10, wrap-around, jitter filter) | **WORKING** | `Spin.java`, `QuantityRing.java`. `SpinTest` (25). Fixed a radian-rounding bug today |
| MediaPipe skeleton + DollarPy gestures (swipe, ✓, ✗) | **WORKING** (live, little tested) | `brain/gestures.py`. 14 templates (6/4/4). Live run recognised check 0.47, swipe_left 0.70, swipe_right 0.83. **Never tested with a second person or while eating** |
| Python → Java socket | **WORKING** | `brain/link.py` ↔ `BrainLink.java`, port 65434, real socket in tests and the live run |
| Bluetooth customer recognition (Mona, Karim, Guest) | **PARTIAL** | `brain/context.py` is unit-tested with fake scans. **Never run against a real phone**. `profiles.csv` matches the device-name fragments "Mona"/"Karim", which no real phone has |
| Favourites ★ and allergy ⚠ warnings, "Send anyway?" | **WORKING** | `TableState.confirm()`, `PiePainter`, `TablePanel` |
| Time of day: breakfast vs dinner | **WORKING** (changed) | All categories always shown; off-time dishes greyed and refused (`Dish.servedLabel`, `pieSelect`). T key overrides |
| Waiter window | **WORKING** (one-way) | `WaiterWindow.java`. No acknowledgement goes back to the table |
| English + Arabic | **PARTIAL** | Dish names only. All UI text, banners and help are English |
| Keyboard simulator / fallback keys | **WORKING** | `Simulator.java`, `Main.Keys`; `SimulatorTest` (16) |
| Dish cards (one per dish), navigator marker 20 | **CLAIMED BUT REMOVED** | Deleted today (`ceef7b9`) by your decision |
| Scenario, PACT, personas, task flows | **CLAIMED BUT MISSING** | No scenario, PACT or persona file in the repo. README/REVIEW describe features, not users |
| Trello board | **MISSING** | Required on the Phase 1 sheet; not found |
| ANOVA "evaluation" (`~/Downloads/Analysis of Variance (ANOVA) Report DineSense Ordering Interfaces.pdf`) | **NOT EVIDENCE** | The report itself says the data are "an illustrative sample, not results from a real study". **Never present it as findings** |
| YOLO, facial expressions, field study (Phase 2) | **PLANNED ONLY** | No code |

---

## 2. Scores (1–5)

| # | Area | Score | One-line reason |
|---|---|---|---|
| 1 | Rubric coverage (Phase 1) | **3** | Every technical item works; Scenario + PACT (3 of 10 marks) are not in the project |
| 2 | Problem and users | **2** | Real problem, but no personas, scenario, task flows or user research |
| 3 | Interaction design (Norman) | **4** | Strong feedback and visibility; the mapping is good but undocumented; the ✓ gesture is overloaded |
| 4 | Nielsen's heuristics | **3** | Good status and error prevention; weak undo, help, and the "Send anyway?" confirmation |
| 5 | Multimodal / tangible | **3** | TUIO + context are justified; gestures risk the Midas-touch problem |
| 6 | Context awareness and privacy | **2** | Bluetooth identity with no consent; allergies in plain CSV; a guest with allergies gets no protection |
| 7 | Accessibility and inclusivity | **3** | 24 pt, high contrast, icons + colour; English-only UI; gestures exclude limited mobility |
| 8 | Shared tabletop use | **1** | One upright screen, one shared order, no orientation or ownership: not yet a *shareable* interface |
| 9 | Evaluation readiness | **2** | Plan exists; facial-expression "satisfaction" is a weak measure; the ANOVA data are fictional |
| 10 | Technical robustness for a live demo | **3** | Good fallbacks and tests; fragile setup (mediapipe venv, macOS permissions, two cameras) |

### 2.1 Rubric coverage

**Phase 1** (10 marks + 2 bonus):

| Rubric item | Marks | Status | Evidence / risk |
|---|---|---|---|
| Write Scenario | 1 | ❌ Missing in project | Nothing in the repo. **1 mark at risk** |
| PACT Analysis | 2 | ❌ Missing in project | Nothing in the repo. **2 marks at risk** |
| MediaPipe skeleton + DollarPy movement classification | 2 | ✅ Met | `brain/gestures.py`, `record_gestures.py`, live recognition. Expect a request to demo it live; only 4 ✓/✗ samples |
| TUIO markers from camera, display scenario | 1 | ✅ Met | `TuioBridge.java`, pie on marker |
| Java ↔ Python socket | 2 | ✅ Met | `link.py` / `BrainLink.java` |
| Content by context | 2 | ✅ Met / ⚠ | Time of day (greyed dishes) + profile (favourites, allergies). Bluetooth never run live: if it fails, show keys 1/2/3 and say so honestly |
| Bonus: enrich idea | +2 | Likely +1–2 | Rotation pie menu, allergy safety, simulator, Arabic names, waiter window |
| Sheet fields: GitHub link | — | ⚠ Out of date | GitHub has `36600bb`; the menu-card redesign (`7ac78fb`, `ceef7b9`) is **not pushed** |
| Sheet fields: Trello link | — | ❌ | Not found |

**Phase 2** (40 marks):

| Rubric item | Marks | Status / plan fit |
|---|---|---|
| Display AR object | 1 | ❌ Not planned. Cheap win: an AR dish preview (Lab 10) |
| Object tracking | 1 | Planned: YOLO plates/cups (Lab 7). Fits |
| CRUD content based on context | 2 | ❌ Not planned. Natural fit: create/update/delete favourites and allergy profile per customer |
| Context-awareness service (scenario) | 1 | ✅ Partly exists (time + Bluetooth) |
| Classifying trajectories | 1 | ✅ DollarPy already |
| Face identification | 1 | ❌ Not planned. Could replace Bluetooth identity (Lab 6), with consent |
| Facial expressions monitor | 1 | Planned |
| Gaze tracking reports or hits | 2 | ❌ **Not planned: 2 marks**. Lab 8 heatmap of which pie slices people look at |
| Evaluation experiment | 2 | Planned field study. Needs a real protocol |
| Writing results | 2 | Needs real data |
| Evaluation feedback | 1 | — |
| Bonus | 2 | — |

**Marks at risk now:** 3 of 10 in Phase 1 (Scenario + PACT). In Phase 2, at least 7 of 40 aren't planned at all: AR 1, CRUD 2, face ID 1, gaze 2, plus an evaluation that is currently fictional.

### 2.2 Problem and users (2/5)

- **The problem is real and specific:** allergy-unsafe orders, unclear menus, waiting for staff. Restaurants are a Lecture 1 group-exercise domain.
- **But nothing documents the users.** There are no personas (L2 p.32–34), no scenario (L2 p.29–31) and no PACT table (L2; PACT-Ex format). "Elderly people and families" appear in the brief but not in any design decision you can point to, apart from 24 pt text in `Theme.java`.
- **Restaurant staff have one passive window** (`WaiterWindow.java`): no acknowledgement, no "order ready", no way to correct an order.
- **No user research:** no survey, no interview, no observation of how people order today (L2 p.38–46 asks for market need or survey evidence).

### 2.3 Interaction design: Norman (4/5)

| Principle | Verdict | Evidence |
|---|---|---|
| Visibility | ✅ Strong | Status bar (`StatusBar.java`) shows customer, menu time, markers, gestures and last gesture; the order panel is always visible |
| Feedback | ✅ Strong | Quantity ring with a tick per portion, pulse and click on each 30° step (`QuantityRing.java`, `Sound.java`); slice pop-out; banners for every action |
| Affordance | ⚠ Weak | A plain fiducial card does not suggest "turn me". The help text says "turn", but the physical object does not. Add a printed dial/arrow ring on the card |
| Mapping | ✅ Good | Turn to move around a round pie is a natural spatial mapping; clockwise = more. **Risk:** the direction depends on camera mirroring (`invert_rotation`), and it has never been verified live |
| Constraints | ✅ Good | Quantity 0–10, off-time dishes refused, one menu card at a time |
| Consistency | ⚠ Mixed | ✓ means five things depending on state: choose category, choose dish, finish quantity, send order, and "send anyway". Swipe means "next slice", "back" (in quantity mode) or "next category". State-dependent meaning is a classic source of mode errors (Norman, design for error, L4) |

### 2.4 Nielsen's 10 heuristics (3/5)

| # | Heuristic | Verdict |
|---|---|---|
| 1 | Visibility of system status | ✅ Status bar, last gesture, connection dots |
| 2 | Match with the real world | ⚠ Pie menu and food icons are good; "slices" of a menu and turning a card are not how restaurants work, so they need a 10-second onboarding |
| 3 | User control and freedom | ⚠ Back slice, Backspace and lifting the card are good. **✗ deletes a dish with no undo**, and a sent order **cannot be recalled** |
| 4 | Consistency and standards | ⚠ See the overloaded ✓ and swipe above |
| 5 | **Error prevention** | ⚠ Allergy conflicts are flagged in red at three levels (pie slice, dish, order) and stop the send. **But "Send anyway" is confirmed by the same ✓ gesture**: one accidental ✓ while eating sends an unsafe order (`TableState.confirm()`). **And Guest gets no allergy protection at all**, because there is no way to declare allergies without a stored profile |
| 6 | Recognition rather than recall | ✅ Icons, names, prices and ingredients are shown; nothing to remember |
| 7 | Flexibility and efficiency | ⚠ Keys exist for staff; no shortcut for regulars, such as "repeat my last order" |
| 8 | Aesthetic and minimalist design | ✅ Calm dark theme, clear hierarchy. The left menu panel duplicates the pie (two places to look) |
| 9 | Help users recover from errors | ⚠ Banners explain (e.g. "served at breakfast only"), but banners disappear after 4 s and are English-only |
| 10 | Help and documentation | ⚠ H key overlay for staff/sim; nothing for a first-time diner at the table |

### 2.5 Multimodal and tangible (3/5)

- **TUIO card: justified.** It's a tangible, shareable controller (L6 p.49–64), and turning maps well onto a round menu. One card for everything is simpler and cheaper than 14 dish cards, but you lose the "physical menu" story the brief tells. Pick one story.
- **Gestures: at risk of being a gimmick.** Every gesture has a key, card or Back-slice equivalent except ✓/✗, so gestures add a modality without solving a problem. The **Midas-touch problem** is real: `LiveGestures` fires on any big arm movement followed by rest (`MOTION_SPEED` 2.0, `MIN_PATH_LENGTH` 1.5, `MIN_SCORE` 0.4 in `brain/config.py`). Reaching for a glass or waving to a friend can register as ✓, and ✓ selects, sends or "sends anyway". There is no engagement gesture or "hand raised to command" zone.
- **Conflicts:**
  - Only one menu card is allowed, so a second diner's card is ignored ("One menu card at a time").
  - The brain tracks one person's chosen wrist; any other person in view can trigger gestures.
- **Context: justified.** Time of day and identity change content (L2 context: When, Who).

### 2.6 Context awareness and privacy (2/5)

- **Identity by Bluetooth device name** (`context.match_profile`): it matches a fragment such as "Mona" anywhere in a device name. It is **spoofable and error-prone**, since any "Mona's speaker" counts. Modern iPhones rarely advertise a name. **A wrong identification shows the wrong allergy warnings**, which is a safety issue, not a cosmetic one.
- **Health data:** allergies are stored in plain `profiles.csv`, with no consent screen, no "this is you?" confirmation, and no way for diners to see, change or delete their data. Allergies are health data, so expect a privacy question.
- **Guests:** no warnings at all, and no prompt to declare allergies. The users most at risk, new customers, are unprotected.

### 2.7 Accessibility and inclusivity (3/5)

| Topic | Verdict |
|---|---|
| Text size | ✅ Body 24 pt+ (`Theme.TEXT_BODY`). Badges, labels and "not now" are 14–20 pt, too small at table distance |
| Contrast | ✅ Light text on near-black. Muted grey `#A9A39A` on `#22262D` is fine; check `MUTED` at 0.7 alpha on greyed slices |
| Colour blindness | ✅ Warnings use ⚠ + text + red, not colour alone. Status dots are red/green but have text labels |
| Arabic / English | ⚠ Dish names in both; **all UI text English only**. The banners carry the safety messages, so this matters |
| Limited hand mobility | ⚠ Turning a card needs wrist rotation; gestures need arm movement. There's no diner-facing alternative (touch, voice); keys are staff-only |
| Elderly | ⚠ Large text helps; the abstract pie + gesture vocabulary has a learning cost; banners vanish after 4 s |
| Kids | ❌ Nothing specific (pictures, parental lock on sending) |

### 2.8 Shared tabletop use (1/5)

This is the weakest point for a "shareable interface" claim (L6 p.49–56):
- All text faces one side of the table (`TablePanel` paints upright), so diners opposite read upside down.
- There is one shared order and one active customer (`TableState.profile`). Mona's allergy check doesn't apply to Karim's dishes, and nothing records who ordered what.
- Only one menu card at a time: diners take turns, they can't order in parallel.
- Today it's a **single-user kiosk lying flat on a table**. That's fine to build, but don't claim "multi-user tabletop" without at least per-seat orientation or per-diner orders.

### 2.9 Evaluation readiness (2/5)

- **Facial expressions as satisfaction: weak.** People eat, talk and mask expressions, and expression ≠ satisfaction (L8 asks for validated questionnaires). It's also a privacy concern. Use it only as an **exploratory secondary signal**, or for the rubric's "facial expressions monitor", never as your satisfaction measure.
- **Field study:** a real restaurant is hard to arrange and to control. A **lab usability test** (L8: 5–10 users, tasks of 30 minutes or less) is more realistic and gives cleaner data.
- **Recommended measures:**

  | Type | Measures |
  |---|---|
  | Performance | Task time and error rate (wrong dish, missed allergy) |
  | Questionnaires | SUS (L8, pass = 68) and NASA-TLX for effort |
  | Qualitative | Think-aloud |

  Compare paper menu vs DineSense (and the keyboard simulator as a control) **within-subjects**, counterbalanced. With 10 users, within-subjects gives you power that between-subjects doesn't.
- **ANOVA:** fine with 3 conditions, but the existing report's numbers are invented. Re-run it on real data, report η², and state the limitations.
- **YOLO:** realistic only if it does something useful, e.g. detecting that a plate has arrived. Don't bolt it on.

### 2.10 Technical robustness for a live demo (3/5)

**Strong:**
- 164 automated checks (19 Python tests, 145 Java checks).
- A simulator (`--sim`) and keys for every action.
- Reconnecting socket; Bluetooth failure falls back to Guest.
- Clear status dots.

**Single points of failure:**
- **mediapipe 0.10.14 is gone from PyPI.** The working `.venv` exists only on this Mac and **is not in Git**, so a teammate cloning GitHub cannot run the brain.
- **macOS permissions:** Terminal needs Camera and Desktop-folder access. The brain dies silently if started in the background.
- **Two cameras** (reacTIVision + MediaPipe) or careful sharing. Room lighting affects both.
- **Rotation direction** is not verified on the real table.
- **Python 3.11** is required by your own brief, but the project runs on 3.12.

---

## 3. Verdict

**YES WITH FIXES.** Technically one of the stronger possible Phase 1 builds, but the HCI side (users, PACT, scenario, shared use, privacy, evaluation) is thin, and 3 Phase 1 marks are missing outright.

- **Score:** 6.5 / 10 as it stands. 8–8.5 / 10 after the "must fix" list.
- **Estimated band:** B− to B now, A− with the fixes.

### Top 3 strengths an examiner will like

1. **Every Phase 1 technology works together live**: TUIO, MediaPipe + DollarPy, socket and context, verified with real reacTIVision and the camera today.
2. **Feedback and visibility are designed, not default**: quantity ring with ticks, pulse and click, slice pop-out, a status bar for every subsystem, and allergy warnings at three levels.
3. **Safety-oriented context**: favourites, allergy conflict detection, "Send anyway?", and time-of-day availability. A clear "the table knows what you can eat" story.

### Top 5 weaknesses an examiner will attack

| # | Weakness | Likely question | Strong answer |
|---|---|---|---|
| 1 | No scenario, PACT or personas | "Who exactly is your user and what is their context?" | Show the PACT table (to be written): People (elderly diner with nut allergy, family, waiter), Activities (browse, order, check allergens), Context (noisy shared table, lunch/dinner), Technologies (TUIO card, camera gestures, Bluetooth). Point to the design choices each row drove: 24 pt text, allergy blocks, greyed off-time dishes |
| 2 | ✓ gesture is overloaded, and "Send anyway" is confirmed by the same gesture | "What if I wave at a friend and it sends an order with nuts?" | After the fix: a conflict needs a *different, deliberate* confirmation (hold the card still 3 s, or staff key), and gestures only count while the hand is raised above the shoulder line (engagement zone). Cite "design for error" (L4) |
| 3 | Not really multi-user | "It's a tabletop. What happens with four diners?" | Honest scope: Phase 1 is one active diner at a time (turn-taking), like passing a menu. Phase 2 adds per-seat orientation and per-diner orders (L6 shareable interfaces). Show a mock-up |
| 4 | Privacy and identity | "You store allergy data and identify people by Bluetooth without asking?" | Identification is a *suggestion*: "Are you Mona? ✓/✗". Allergy data is opt-in and deletable; guests declare allergies on first use, and the declaration isn't stored. Name the trade-off between convenience and safety |
| 5 | Evaluation evidence | "How do you know DineSense is faster or better?" | "We don't yet. The ANOVA report shows our analysis pipeline on illustrative data. Phase 2: within-subjects study, 10 users, paper menu vs DineSense, task time + errors + SUS + NASA-TLX + think-aloud." Never imply the illustrative numbers are real |

---

## 4. Improvement plan

Effort: S ≤ 2 h, M = 2–6 h, L > 6 h. Impact: high / medium / low.

### 4.1 Must fix before the next submission (marks at risk)

- [ ] **Write the scenario + PACT table** in PACT-Ex format: one-paragraph scenario, then People | Activity | Context | Technology, plus a constraints row. Add 2 personas: an elderly diner with a nut allergy, and a parent with kids.
  - Why: Phase 1 Scenario 1 + PACT 2 marks (L2).
  - Effort: S. Impact: **high**.
- [ ] **Make the concept match the code everywhere**: one menu card, not dish cards. Update the slides, scenario and pitch; the README is already right.
  - Why: credibility in the discussion.
  - Effort: S. Impact: **high**.
- [ ] **Push the two unpushed commits** (`7ac78fb`, `ceef7b9`) and **create the Trello board**.
  - Why: the Phase 1 sheet asks for both links.
  - Effort: S. Impact: high.
- [ ] **Separate "Send anyway" from ✓**: on an allergy conflict, require Enter (staff) or holding the menu card still for 3 s, not a second ✓. Change `TableState.confirm()`, and show the conflicting dish in the banner until it's answered (it already persists).
  - Why: L4 design for error; Nielsen 5.
  - Effort: S. Impact: **high**.
- [ ] **Guest allergy declaration**: when the customer is Guest, the first ✓ to send asks "Any allergies?" as a pie of the 5 allergens (reusing `PieMenu`). Keep it for this order only.
  - Why: Nielsen 5; protects the most at-risk users.
  - Effort: M. Impact: **high**.
- [ ] **Verify live, once each**:
  - rotation direction (`invert_rotation`)
  - Bluetooth with a real phone name in `profiles.csv`
  - one full gesture run with a second person in view

  Why: demo safety. Effort: S. Impact: high.
- [ ] **Don't present the ANOVA numbers as results.** Label the report "method demo on illustrative data", or drop it.
  - Why: academic integrity.
  - Effort: S. Impact: **high**.

### 4.2 Quick wins (under 2 hours each, high impact)

- [ ] **Undo for ✗**: show "Kunafa removed — ✓ undo" for 5 s. Store the removed line in `TableState.cancel()`.
  - Nielsen 3. Effort: S. Impact: high.
- [ ] **Gesture engagement zone**: in `brain/gestures.py`, only start a gesture when the wrist is above the shoulder line (landmarks 11/12, already read).
  - Midas touch (L5 camera gestures). Effort: S. Impact: high.
- [ ] **"Is this you, Mona?" confirmation** when Bluetooth finds a profile, answered with ✓/✗, before favourites and allergies apply.
  - Privacy, error prevention. Effort: S. Impact: high.
- [ ] **Arabic UI strings** for the 10 most important banners (allergy, sent, not now, turn the card), as a second line under the English in the banner.
  - Accessibility; L7 inclusive design. Effort: S. Impact: medium-high.
- [ ] **Raise the minimum text to 22 pt**:
  - badges and status labels in `Theme.TEXT_SMALL` and `StatusBar.chip`
  - "not now" in `PiePainter`
  - longer banners (`BANNER_MILLIS` 4 s → 6 s)

  Elderly users. Effort: S. Impact: medium.
- [ ] **Print an affordance on the menu card**: a circular sticker with arrows "↻ turn" and the four category icons around the marker.
  - Norman affordance + mapping (L4); tangible coupling (L6). Effort: S. Impact: medium.
- [ ] **Waiter acknowledgement**: a "Received" button in `WaiterWindow` that sends a banner back to the table ("Your order is being prepared").
  - Feedback, staff as users. Effort: S. Impact: medium.

### 4.3 Make it stand out

- [ ] **Per-seat orientation**: draw the pie and banner rotated toward the side of the table where the menu card is placed (use the card's TUIO x/y to pick the nearest edge).
  - L6 shareable interfaces; the strongest tabletop story. Effort: M. Impact: high.
- [ ] **Per-diner orders**: tag each order line with the active customer, check each diner's allergies against their own dishes, and show a split bill.
  - Shared use, safety. Effort: M. Impact: high.
- [ ] **Phase 2 gaze heatmap of the pie** (Lab 8): which slices people look at before choosing. That's 2 rubric marks, and it informs menu design.
  - Effort: M–L. Impact: high.
- [ ] **CRUD by context**: diners add/remove favourites and allergies from the table, with consent; data deletable.
  - Phase 2 CRUD 2 marks. Effort: M. Impact: high.
- [ ] **Real within-subjects study**: 10 users, counterbalanced paper menu vs DineSense; task time, errors, SUS, NASA-TLX, think-aloud; ANOVA or paired t-test on real data.
  - L8; Phase 2 evaluation + results 4 marks. Effort: L. Impact: **high**.
- [ ] **AR dish preview** (Lab 10): show the plate in AR when a dish is highlighted.
  - Phase 2 AR 1 mark. Effort: M. Impact: medium.

### 4.4 Cut or simplify

- [ ] **Swipe gestures**: the menu card already moves between slices and categories, and swipes are the most false-positive-prone gesture. Keep only ✓ and ✗ live, and keep swipe as a demo of DollarPy classification (rubric) without relying on it.
  - Reduces Midas-touch risk. Effort: S. Impact: medium.
- [ ] **Left menu panel**: it duplicates the pie. Shrink it to a small "you are here" breadcrumb, or show the selected dish's details, so there's one place to look.
  - Nielsen 8; attention (L3). Effort: S. Impact: medium.
- [ ] **Facial-expression "satisfaction"**: keep it only as the rubric's expressions monitor; don't base conclusions on it.
  - Validity. Effort: none. Impact: medium.
- [ ] **Dwell selection**: already off by default. Leave it off; it adds Midas-touch risk with ✓ available.
  - Effort: none. Impact: low.
- [ ] **YOLO, unless it does a job**: e.g. detecting a served plate to update order status. Don't add it just to tick a box; the rubric gives 1 mark.
  - Effort: saves L. Impact: medium.

---

### First thing to do tomorrow

Write the **scenario + PACT table + 2 personas**: about 1 hour, worth 3 Phase 1 marks. Then change "Send anyway" so it isn't confirmed by ✓ (`TableState.confirm()`). It's the one flaw an examiner can turn into "your system can poison someone".
