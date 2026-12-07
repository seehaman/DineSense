"""Shared camera frames for the Phase 2 detectors (face ID, expressions, YOLO).

The brain opens the person camera ONCE (brain.py). Each frame goes to MediaPipe, and every Nth frame to the
other detectors through FrameHub, so no camera is opened twice and slow models do not freeze the gestures.
Each detector is a Processor: it gets the frame and returns protocol lines for the Java table.

Detectors follow the course labs (Week 6 faces/expressions, Lab 7 YOLO11n): see detectors.py.
Without their libraries the brain still runs gestures and help.
"""
from __future__ import annotations

import logging
import threading
from collections import Counter, deque
from dataclasses import dataclass
from typing import Callable, Optional, Protocol

from . import config

log = logging.getLogger(__name__)


class Processor(Protocol):
    name: str
    every_n: int  # run on every Nth frame

    def process(self, frame) -> list[str]: ...


class FrameHub:
    """Runs each processor on its own schedule; one failing detector never stops the others."""

    def __init__(self, processors: list[Processor], enabled: Callable[[str], bool] = lambda name: True) -> None:
        self.processors = processors
        self.enabled = enabled
        self.frame_no = 0

    def push(self, frame) -> list[str]:
        self.frame_no += 1
        lines: list[str] = []
        for p in self.processors:
            # offsets spread the slow models over different frames
            if (self.frame_no + getattr(p, "offset", 0)) % max(1, p.every_n) or not self.enabled(p.name):
                continue
            try:
                lines.extend(p.process(frame))
            except Exception as error:  # a model error must not kill the camera loop
                log.warning("%s failed on frame %d: %s", p.name, self.frame_no, error)
        return lines


@dataclass(frozen=True)
class Smoothed:
    label: str
    confidence: float


class ExpressionSmoother:
    """Majority label over the last frames; reports only a label that most recent frames agree on."""

    def __init__(self, window: int = config.EXPRESSION_WINDOW, min_share: float = config.EXPRESSION_MIN_SHARE) -> None:
        self.frames: deque[tuple[str, float]] = deque(maxlen=window)
        self.min_share = min_share
        self.current: Optional[str] = None

    def add(self, label: Optional[str], confidence: float = 1.0) -> Optional[Smoothed]:
        """Feed one frame (None = no face). Returns a reading when the smoothed label changes."""
        if label is None:
            return None
        self.frames.append((label, confidence))
        if len(self.frames) < self.frames.maxlen:
            return None
        top, count = Counter(lbl for lbl, _ in self.frames).most_common(1)[0]
        if count / len(self.frames) < self.min_share or top == self.current:
            return None
        self.current = top
        confidences = [c for lbl, c in self.frames if lbl == top]
        return Smoothed(top, sum(confidences) / len(confidences))


def expression_message(reading: Smoothed) -> str:
    return f"EXPR|{reading.label}|{reading.confidence:.2f}"


def face_message(name: str, confidence: float) -> str:
    return f"FACE|{name}|{confidence:.2f}"


def seen_message(counts: dict[str, int]) -> str:
    return "SEEN|" + ";".join(f"{name}={n}" for name, n in sorted(counts.items()))


class Privacy:
    """What the diner allowed: PRIVACY|face=off from the table switches face identification off."""

    def __init__(self) -> None:
        self._face = threading.Event()
        self._face.set()

    def handle(self, line: str) -> None:
        if line.strip() == "PRIVACY|face=off":
            self._face.clear()
            log.info("Face identification switched off by the diner")
        elif line.strip() == "PRIVACY|face=on":
            self._face.set()

    def allows(self, processor_name: str) -> bool:
        return processor_name != "face" or self._face.is_set()


def make_processors() -> list[Processor]:
    """The lab detectors that are installed (see detectors.py)."""
    from .detectors import make_processors as lab_processors

    return lab_processors()
