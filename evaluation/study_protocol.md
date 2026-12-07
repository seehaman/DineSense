# DineSense evaluation: study protocol

Lecture 8 (evaluation): field study, with usability-test measures and SUS.

## 1. Goal

Find out whether diners can order safely and quickly with DineSense, and whether they get help when they need it.

**Questions:**
1. **Efficiency:** how long do diners take to place a correct order, compared with a paper menu?
2. **Errors:** how often do they correct themselves (removed dishes, quantity turned back), and do they act on allergy warnings?
3. **Assistance:** do diners find and use "call for assistance", which trigger do they use, and how long until a waiter responds?
4. **Satisfaction:** System Usability Scale (SUS; 68 = average), plus interview comments. Facial expressions are logged only as a secondary, exploratory signal (section 8).

## 2. Setting

**Field study** (L8): a real or mock dining table at the university café or a restaurant partner, at a quiet hour.
- One evaluator plays the waiter, using the waiter window on a second screen. A second evaluator takes notes.
- reacTIVision camera above the table, person camera facing the diner, laptop running DineSense.
- **Backup:** if the field site is not available, run the same tasks in a quiet room set up as a table. Report this as a usability test, not a field study.

## 3. Participants

| | |
|---|---|
| Number | **8–10** adults (L8: 5–10 is enough to find most usability problems) |
| Mix | At least 2 aged 55+, at least 2 with a real or role-played food allergy, a mix of Arabic- and English-first readers |
| Recruitment | Students, staff and their family members. No payment needed; a drink voucher is fine |
| Excluded | People who helped build DineSense |

## 4. Design

**Within-subjects**, counterbalanced: each participant orders with **paper menu** and with **DineSense**. Half start with paper, half with DineSense.
- Independent variable: ordering interface.
- Dependent variables: time, errors, help use, SUS.
- Profiles: participants play **Mona** (nut allergy) for task 1 and **Guest** for task 2. The evaluator selects the profile with key 1 or 3, because Bluetooth is not reliable in a study.

## 5. Tasks

Read each task aloud and give it on a card. Press **[** to start a task and **]** to end it; the times are logged.

| # | Task | Done when |
|---|---|---|
| 1 | "You are Mona and allergic to nuts. Order breakfast for 2 people, avoiding anything with nuts." (Run at breakfast time; key T if needed) | Order sent, no nut dish |
| 2 | "You're not sure whether the Om Ali has nuts. Call for help about an allergy." | Help request with reason "Allergy question" |
| 3 | "Order a main dish and a drink for yourself, then change your mind and remove the drink." | Order sent without the drink |
| 4 | "You need a waiter but your hands are busy. Get their attention without touching the screen." | Help request by raised hand or HELP card |

**Paper-menu condition:** the same tasks with a printed menu that has allergen icons. The "waiter" is called by raising a hand, and the order is written on a pad. Time each task with a stopwatch.

## 6. Measures

| Measure | Source |
|---|---|
| Task time; time to first order | `task_start` / `task_end` / `order_sent` in `logs/session_*.csv` |
| Corrections (error proxy) | `correction` events (removed dish, quantity reversal) |
| Allergy warnings shown / overridden / heeded | `allergy_warning`, `allergy_override`, `allergy_warning_heeded` |
| Help: trigger, reason, time to acknowledge, escalations | `help_sent`, `help_ack`, `help_escalate`, `help_offer` |
| Expression signal (exploratory) | `expression_*` events |
| Served detection (exploratory) | `yolo_*` events |
| Satisfaction | SUS: on-screen questionnaire after the session (key **Q**), saved to `logs/sus.csv` |
| Qualitative | Think-aloud during tasks; 5-minute interview at the end |

## 7. Procedure (about 25 minutes per participant)

1. Welcome, consent script (section 9), demographics: age band, first language, allergies yes/no (2 minutes).
2. A 1-minute demo of the table: menu card, ✓ / ✗, HELP. Same length for every participant.
3. First condition, tasks 1–4, thinking aloud (8 minutes).
4. Second condition, tasks 1–4 (8 minutes).
5. SUS on the table: press **Q**, about 2 minutes.
6. Short interview: "What was hard? When did you feel unsure? Would you use it in a restaurant?" (4 minutes).

## 8. Analysis

```bash
.venv/bin/python evaluation/analyze.py
```

It prints task times, error rate, allergy warnings, help statistics and SUS, and saves charts to `evaluation/charts/`.
- **Paper vs DineSense:** paired t-test on task times; Wilcoxon signed-rank test if the times are not normal (Shapiro–Wilk). Report the mean, SD and effect size.
- **SUS:** mean and SD, compared with 68.
- **Think-aloud and interview:** group comments into themes, e.g. "unclear how to turn", "worried about allergies", "liked HELP".
- **Expressions are not a satisfaction measure.** People eat, talk and hide expressions. Report them only next to SUS, as an exploratory signal, never as a result on their own.

## 9. Consent script (read aloud)

> "Thank you for helping us test DineSense, a smart restaurant table made for our HCI course. You'll order food on the table and with a paper menu while thinking aloud. It takes about 25 minutes. We are testing the table, not you: there are no wrong answers.
> The table's camera follows your hand and face movements to recognise gestures and expressions. **No video or photos are saved.** We only save numbers, such as how long a task took and which buttons were used, plus your questionnaire answers, under a code, never your name.
> You can stop at any time without giving a reason, and you can ask us to delete your data afterwards. Do you agree to take part?"

Get a signed consent form, keeping only the participant code with the data. Don't serve real food that could contain allergens during the study.

## 10. Limitations to report

- A small sample (8–10).
- Role-played allergies.
- One table and one diner at a time: shared use is not tested.
- The evaluator plays the waiter.
- The novelty effect.
- The paper condition can't measure the same events automatically; it uses stopwatch times only.
