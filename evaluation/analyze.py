"""Analyse DineSense study logs (Lecture 8). Run from the project folder:

    .venv/bin/python evaluation/analyze.py            # all logs/session_*.csv and logs/sus.csv
    .venv/bin/python evaluation/analyze.py logs/session_2026-12-08_101500.csv ...

Prints task times, time to first order, corrections (error proxy), allergy warnings, help requests,
expression / YOLO events and SUS, and saves charts to evaluation/charts/.
"""
from __future__ import annotations

import csv
import statistics
import sys
from dataclasses import dataclass, field
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LOGS = ROOT / "logs"
CHARTS = Path(__file__).resolve().parent / "charts"


@dataclass
class Session:
    name: str
    task_seconds: dict[int, float] = field(default_factory=dict)
    first_order_seconds: float | None = None
    orders: int = 0
    corrections: int = 0
    quantity_changes: int = 0
    allergy_warnings: int = 0
    allergy_overrides: int = 0
    help_requests: int = 0
    help_triggers: dict[str, int] = field(default_factory=dict)
    help_reasons: dict[str, int] = field(default_factory=dict)
    help_ack_seconds: list[float] = field(default_factory=list)
    help_escalations: int = 0
    help_offers: int = 0
    expression_events: int = 0
    yolo_events: int = 0
    gaze_seconds: dict[str, float] = field(default_factory=dict)  # Lab 8 hits: target -> seconds looked at


def details(text: str) -> dict[str, str]:
    """'a=1;b=x' -> {'a': '1', 'b': 'x'}"""
    out = {}
    for part in text.split(";"):
        if "=" in part:
            key, value = part.split("=", 1)
            out[key.strip()] = value.strip()
    return out


def read_session(path: Path) -> Session:
    s = Session(path.stem)
    task_start: dict[int, float] = {}
    first_ms: float | None = None
    with open(path, encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            event, ms, d = row["event"], float(row["elapsed_ms"]), details(row.get("detail", ""))
            if first_ms is None:
                first_ms = ms
            if event == "task_start":
                task_start[int(d.get("task", 0))] = ms
            elif event == "task_end":
                task = int(d.get("task", 0))
                if task in task_start:
                    s.task_seconds[task] = (ms - task_start[task]) / 1000
            elif event == "order_sent":
                s.orders += 1
                if s.first_order_seconds is None:
                    start = min(task_start.values()) if task_start else first_ms
                    s.first_order_seconds = (ms - start) / 1000
            elif event == "correction":
                s.corrections += 1
            elif event == "quantity":
                s.quantity_changes += 1
            elif event == "allergy_warning":
                s.allergy_warnings += 1
            elif event == "allergy_override":
                s.allergy_overrides += 1
            elif event == "help_sent":
                s.help_requests += 1
                s.help_triggers[d.get("trigger", "?")] = s.help_triggers.get(d.get("trigger", "?"), 0) + 1
                s.help_reasons[d.get("reason", "?")] = s.help_reasons.get(d.get("reason", "?"), 0) + 1
            elif event == "help_ack" and "ms" in d:
                s.help_ack_seconds.append(float(d["ms"]) / 1000)
            elif event == "help_escalate":
                s.help_escalations += 1
            elif event == "help_offer":
                s.help_offers += 1
            elif event.startswith("expression"):
                s.expression_events += 1
            elif event.startswith("yolo"):
                s.yolo_events += 1
            elif event == "gaze_dwell":
                target = d.get("target", "?")
                s.gaze_seconds[target] = s.gaze_seconds.get(target, 0.0) + float(d.get("ms", 0)) / 1000
    return s


def sus_score(answers: list[int]) -> float:
    """Standard SUS: odd items (a-1), even items (5-a), sum x 2.5."""
    if len(answers) != 10 or any(a < 1 or a > 5 for a in answers):
        raise ValueError(f"SUS needs 10 answers of 1-5, got {answers}")
    return 2.5 * sum(a - 1 if i % 2 == 0 else 5 - a for i, a in enumerate(answers))


def read_sus(path: Path) -> list[float]:
    if not path.exists():
        return []
    with open(path, encoding="utf-8", newline="") as f:
        return [sus_score([int(row[f"q{i}"]) for i in range(1, 11)]) for row in csv.DictReader(f)]


def describe(values: list[float]) -> str:
    if not values:
        return "no data"
    sd = statistics.stdev(values) if len(values) > 1 else 0.0
    return f"n={len(values)}  mean={statistics.mean(values):.1f}  SD={sd:.1f}  min={min(values):.1f}  max={max(values):.1f}"


def report(sessions: list[Session], sus: list[float]) -> str:
    lines = [f"Sessions: {len(sessions)}"]
    tasks = sorted({t for s in sessions for t in s.task_seconds})
    for t in tasks:
        lines.append(f"Task {t} time (s):        {describe([s.task_seconds[t] for s in sessions if t in s.task_seconds])}")
    lines.append(f"Time to first order (s): {describe([s.first_order_seconds for s in sessions if s.first_order_seconds is not None])}")
    lines.append(f"Corrections per session: {describe([float(s.corrections) for s in sessions])}")
    changes = sum(s.quantity_changes for s in sessions)
    corrections = sum(s.corrections for s in sessions)
    lines.append(f"Error rate (corrections / quantity changes): {corrections / changes:.2f}" if changes else
                 "Error rate: no quantity changes logged")
    warnings = sum(s.allergy_warnings for s in sessions)
    overrides = sum(s.allergy_overrides for s in sessions)
    lines.append(f"Allergy warnings: {warnings} shown, {overrides} overridden")
    acks = [a for s in sessions for a in s.help_ack_seconds]
    lines.append(f"Help requests: {sum(s.help_requests for s in sessions)}  offers shown: "
                 f"{sum(s.help_offers for s in sessions)}  escalations: {sum(s.help_escalations for s in sessions)}")
    triggers: dict[str, int] = {}
    for s in sessions:
        for k, v in s.help_triggers.items():
            triggers[k] = triggers.get(k, 0) + v
    lines.append(f"Help by trigger: {triggers or 'none'}")
    lines.append(f"Time to acknowledge (s): {describe(acks)}")
    lines.append(f"Expression events: {sum(s.expression_events for s in sessions)}  "
                 f"YOLO events: {sum(s.yolo_events for s in sessions)}")
    gaze: dict[str, float] = {}
    for s in sessions:
        for target, seconds in s.gaze_seconds.items():
            gaze[target] = gaze.get(target, 0.0) + seconds
    top = sorted(gaze.items(), key=lambda kv: -kv[1])[:5]
    lines.append("Gaze, most looked at (s): " + (", ".join(f"{t} {v:.1f}" for t, v in top) if top else "none")
                 + "   (heatmap: evaluation/gaze_report.py)")
    lines.append(f"SUS: {describe(sus)}" + (f"  ({'above' if statistics.mean(sus) >= 68 else 'below'} the 68 average)"
                                           if sus else ""))
    return "\n".join(lines)


def charts(sessions: list[Session], sus: list[float]) -> list[Path]:
    import matplotlib

    matplotlib.use("Agg")  # files only, no window
    import matplotlib.pyplot as plt

    CHARTS.mkdir(parents=True, exist_ok=True)
    saved = []
    tasks = sorted({t for s in sessions for t in s.task_seconds})
    if tasks:
        data = [[s.task_seconds[t] for s in sessions if t in s.task_seconds] for t in tasks]
        fig, ax = plt.subplots(figsize=(6, 4))
        ax.boxplot(data)
        ax.set_xticks(range(1, len(tasks) + 1), [f"Task {t}" for t in tasks])
        ax.set_ylabel("Seconds")
        ax.set_title("Task completion time")
        saved.append(save(fig, "task_times.png"))
    if sus:
        fig, ax = plt.subplots(figsize=(6, 4))
        ax.hist(sus, bins=range(0, 105, 10), color="#E8B04B", edgecolor="#14161A")
        ax.axvline(68, color="#FF5C5C", linestyle="--", label="68 = average")
        ax.set_xlabel("SUS score")
        ax.set_ylabel("Participants")
        ax.set_title("SUS scores")
        ax.legend()
        saved.append(save(fig, "sus.png"))
    acks = [a for s in sessions for a in s.help_ack_seconds]
    if acks:
        fig, ax = plt.subplots(figsize=(6, 4))
        ax.hist(acks, bins=10, color="#6AA8FF", edgecolor="#14161A")
        ax.set_xlabel("Seconds from request to 'On my way'")
        ax.set_title("Help: time to acknowledge")
        saved.append(save(fig, "help_ack.png"))
    plt.close("all")
    return saved


def save(fig, name: str) -> Path:
    path = CHARTS / name
    fig.tight_layout()
    fig.savefig(path, dpi=120)
    return path


def main(args: list[str]) -> int:
    paths = [Path(a) for a in args] if args else sorted(LOGS.glob("session_*.csv"))
    if not paths:
        print(f"No session logs in {LOGS}. Run the table first (table/run.sh).")
        return 1
    sessions = [read_session(p) for p in paths]
    sus = read_sus(LOGS / "sus.csv")
    print(report(sessions, sus))
    for path in charts(sessions, sus):
        print(f"Chart: {path}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
