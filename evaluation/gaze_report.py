"""Gaze reports (Lab 8): a heatmap of where people looked, and the hits per pie slice, dish and panel.

    .venv/bin/python evaluation/gaze_report.py                  # the newest session in logs/
    .venv/bin/python evaluation/gaze_report.py 2026-12-15_101500 # one session (the part after session_)
    .venv/bin/python evaluation/gaze_report.py --lab             # the lab's own data-6.csv + bg-image.png

The heatmap is drawn exactly as in Lab 8's Heatmap.ipynb: seaborn kdeplot of the X, Y gaze points over a
screenshot of the table. Hits come from the gaze_dwell events in the session log.
"""
from __future__ import annotations

import csv
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LOGS = ROOT / "logs"
CHARTS = Path(__file__).resolve().parent / "charts"
LAB8 = Path.home() / "Desktop/University/HCI/labs-phase2/lab8"


def heatmap(points_csv: Path, background_png: Path, out_png: Path) -> Path:
    """Lab 8 Heatmap.ipynb: kdeplot of the gaze points over the background image."""
    import cv2
    import matplotlib

    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    import pandas as pd
    import seaborn as sns

    eye_data = pd.read_csv(points_csv, header=None, names=["X", "Y"])
    img = cv2.cvtColor(cv2.imread(str(background_png)), cv2.COLOR_BGR2RGB)
    fig, ax = plt.subplots(figsize=(10, 8))
    # as in the lab: the image with origin='upper' and a pixel extent. That axis counts y from the bottom, while
    # screen gaze points count y from the top, so Y is flipped (checked on the lab's own data-6.csv)
    ax.imshow(img, extent=[0, img.shape[1], 0, img.shape[0]], origin="upper")
    sns.kdeplot(x=eye_data["X"], y=img.shape[0] - eye_data["Y"], fill=True, cmap="RdBu_r", cbar=False, ax=ax,
                alpha=0.4)
    ax.set_xticks([])
    ax.set_yticks([])
    ax.set_frame_on(False)
    ax.set_xlabel("")
    ax.set_ylabel("")
    out_png.parent.mkdir(parents=True, exist_ok=True)
    fig.savefig(out_png, bbox_inches="tight", pad_inches=0)
    plt.close(fig)
    return out_png


def hits(session_csv: Path) -> dict[str, tuple[int, float]]:
    """target -> (number of looks, total seconds) from gaze_dwell events."""
    totals: dict[str, tuple[int, float]] = {}
    with open(session_csv, encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            if row["event"] != "gaze_dwell":
                continue
            detail = dict(part.split("=", 1) for part in row["detail"].split(";") if "=" in part)
            target, seconds = detail.get("target", "?"), float(detail.get("ms", 0)) / 1000
            looks, total = totals.get(target, (0, 0.0))
            totals[target] = (looks + 1, total + seconds)
    return dict(sorted(totals.items(), key=lambda kv: -kv[1][1]))


def hits_chart(totals: dict[str, tuple[int, float]], out_png: Path) -> Path:
    import matplotlib

    matplotlib.use("Agg")
    import matplotlib.pyplot as plt

    top = list(totals.items())[:12]
    fig, ax = plt.subplots(figsize=(8, 0.5 * len(top) + 1.5))
    ax.barh([t for t, _ in top][::-1], [s for _, (_, s) in top][::-1], color="#E8B04B")
    ax.set_xlabel("Seconds looked at")
    ax.set_title("Gaze hits")
    fig.tight_layout()
    out_png.parent.mkdir(parents=True, exist_ok=True)
    fig.savefig(out_png, dpi=120)
    plt.close(fig)
    return out_png


def report(totals: dict[str, tuple[int, float]]) -> str:
    if not totals:
        return "No gaze hits logged (calibrate with G on the table first)."
    lines = [f"{'Target':40} {'Looks':>6} {'Seconds':>8}"]
    lines += [f"{t:40} {n:>6} {s:>8.1f}" for t, (n, s) in totals.items()]
    return "\n".join(lines)


def main(args: list[str]) -> int:
    if args[:1] == ["--lab"]:
        out = heatmap(LAB8 / "data-6.csv", LAB8 / "bg-image.png", CHARTS / "gaze_heatmap_lab.png")
        print(f"Lab 8 heatmap: {out}")
        return 0
    sessions = sorted(LOGS.glob("gaze_*.csv"))
    sessions = [p for p in sessions if not p.name.startswith("gaze_bg_")]
    if args:
        sessions = [LOGS / f"gaze_{args[0]}.csv"]
    if not sessions or not sessions[-1].exists():
        print(f"No gaze points in {LOGS}. Run the table and brain, press G to calibrate, then look around.")
        return 1
    points = sessions[-1]
    name = points.stem.replace("gaze_", "")
    background = LOGS / f"gaze_bg_{name}.png"
    if background.exists():
        print(f"Heatmap: {heatmap(points, background, CHARTS / f'gaze_heatmap_{name}.png')}")
    else:
        print(f"No screenshot {background.name}: it is saved 1 s after a calibration finishes.")
    totals = hits(LOGS / f"session_{name}.csv")
    print(report(totals))
    if totals:
        print(f"Hits chart: {hits_chart(totals, CHARTS / f'gaze_hits_{name}.png')}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
