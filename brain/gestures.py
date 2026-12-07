"""Wrist paths from MediaPipe Holistic (Lab 3), recognised with DollarPy (Week 5 lab).

Paths are stored in the USER's view: x grows towards the user's right, as in the mirrored
preview. MediaPipe itself always gets the unmirrored camera frame, so landmark 16 really is
the user's right wrist.
"""
from __future__ import annotations

import json
import math
from dataclasses import dataclass
from pathlib import Path
from typing import Callable, Optional, Sequence

from dollarpy import Point, Recognizer, Template

from . import config

Path2D = Sequence[tuple[float, float]]


@dataclass(frozen=True)
class WristSample:
    x: float               # user's view, 0..1 of the frame width
    y: float               # 0..1 of the frame height
    shoulder_width: float  # same units as x, used to scale speeds and lengths


@dataclass(frozen=True)
class GestureResult:
    name: str    # swipe_left, swipe_right, check or cross
    score: float


def wrist_from_results(results, wrist_id: int = config.RIGHT_WRIST) -> Optional[WristSample]:
    """Read one wrist from MediaPipe Holistic results of an UNMIRRORED frame."""
    if not results or not results.pose_landmarks:
        return None
    lm = results.pose_landmarks.landmark
    wrist, left, right = lm[wrist_id], lm[config.LEFT_SHOULDER], lm[config.RIGHT_SHOULDER]
    if wrist.visibility < config.MIN_VISIBILITY:
        return None
    width = math.hypot(left.x - right.x, left.y - right.y)
    if width <= 1e-6:
        return None
    return WristSample(x=1.0 - wrist.x, y=wrist.y, shoulder_width=width)


def path_length(path: Path2D) -> float:
    return sum(math.dist(path[i - 1], path[i]) for i in range(1, len(path)))


def is_gesture_sized(path: Path2D, shoulder_width: float) -> bool:
    """Enough samples and enough movement to be a gesture (also protects DollarPy from 0-length paths)."""
    if len(path) < config.MIN_POINTS or shoulder_width <= 0:
        return False
    return path_length(path) / shoulder_width >= config.MIN_PATH_LENGTH


def load_templates(file: Path = config.TEMPLATES_FILE) -> dict[str, list[list[list[float]]]]:
    if not file.exists():
        return {}
    with open(file, encoding="utf-8") as f:
        data = json.load(f)
    return {label: paths for label, paths in data.items() if label in config.GESTURES and paths}


def save_templates(data: dict, file: Path = config.TEMPLATES_FILE) -> None:
    with open(file, "w", encoding="utf-8") as f:
        json.dump(data, f)


def _points(path: Path2D) -> list[Point]:
    return [Point(float(x), float(y), 1) for x, y in path]


def recognize(templates: dict, path: Path2D) -> Optional[GestureResult]:
    """Closest template, or None. Templates are rebuilt per call because DollarPy resamples them in place."""
    fresh = [Template(label, _points(p)) for label, paths in templates.items() for p in paths if len(p) >= 2]
    if not fresh or len(path) < 2 or path_length(path) <= 0:
        return None
    name, score = Recognizer(fresh).recognize(_points(path))[:2]
    if name == "swipe":
        # DollarPy compares shapes only, so the direction comes from where the hand started and ended.
        name = "swipe_right" if path[-1][0] > path[0][0] else "swipe_left"
    return GestureResult(name=name, score=float(score))


class LiveGestures:
    """Cuts the live wrist stream into gestures: wait for movement, then for rest, then classify."""

    def __init__(self, templates: dict, clock: Callable[[], float]) -> None:
        self.templates = templates
        self.clock = clock
        self._reset()

    def _reset(self) -> None:
        self.path: list[tuple[float, float]] = []
        self.times: list[float] = []
        self.widths: list[float] = []
        self.started_at: Optional[float] = None
        self.rest_since: Optional[float] = None

    def cancel(self) -> None:
        """Drop the movement in progress (e.g. the hand went up to call a waiter)."""
        self._reset()

    @property
    def is_recording(self) -> bool:
        return self.started_at is not None

    def _speed(self) -> float:
        n = min(config.SPEED_SMOOTHING_FRAMES, len(self.path) - 1)
        if n < 1:
            return 0.0
        dt = self.times[-1] - self.times[-1 - n]
        width = sum(self.widths[-n:]) / n
        if dt <= 0 or width <= 0:
            return 0.0
        return path_length(self.path[-1 - n:]) / width / dt

    def update(self, sample: Optional[WristSample]) -> Optional[GestureResult]:
        """Feed one frame. A lost frame (None) is skipped, not treated as the end of a gesture."""
        if sample is None:
            return None
        now = self.clock()
        self.path.append((sample.x, sample.y))
        self.times.append(now)
        self.widths.append(sample.shoulder_width)
        moving = self._speed() >= config.MOTION_SPEED

        if not self.is_recording:
            if moving:
                keep = config.SPEED_SMOOTHING_FRAMES + 1  # include the frames that built up the speed
                self.path, self.times, self.widths = self.path[-keep:], self.times[-keep:], self.widths[-keep:]
                self.started_at, self.rest_since = self.times[0], None
            else:
                self.path, self.times, self.widths = self.path[-1:], self.times[-1:], self.widths[-1:]
            return None

        if now - self.started_at > config.MAX_GESTURE_SECONDS:
            self._reset()
            return None
        if moving:
            self.rest_since = None
            return None
        if self.rest_since is None:
            self.rest_since = now
            return None
        if now - self.rest_since < config.REST_SECONDS:
            return None
        return self._finish()

    def _finish(self) -> Optional[GestureResult]:
        width = sum(self.widths) / len(self.widths)
        path = list(self.path)
        self._reset()
        if not is_gesture_sized(path, width):
            return None
        result = recognize(self.templates, path)
        if result is None or result.score < config.MIN_SCORE:
            return None
        return result
