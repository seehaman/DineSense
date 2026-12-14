"""Webcam gaze for the table screen, built on Lab 8 (dlib 68 facial landmarks).

The lab gives the landmarks (dlib.get_frontal_face_detector + shape_predictor_68) and a heatmap of screen
gaze points; it has no gaze estimator, so this module turns landmarks into a screen point:

  1. eye features: in each eye region (landmarks 36-41, 42-47) the pupil is the centre of the darkest pixels;
     its position inside the eye box gives (rx, ry). The nose tip (30) against the eyes gives head direction.
  2. calibration: the diner looks at 9 dots (key G on the table); a least-squares linear map from the features
     to the screen point is fitted from those samples.
  3. output: GAZE|x|y in screen fractions (0..1), smoothed over the last frames, about 10 times a second.

A webcam gaze estimate is coarse (a few centimetres on the screen): good enough to tell which pie slice,
dish or panel someone is looking at, which is what the hit report uses. No frame is stored.
"""
from __future__ import annotations

import logging
import threading
from collections import deque
from typing import Callable, Optional

import numpy as np

from . import config

log = logging.getLogger(__name__)

LEFT_EYE = range(36, 42)
RIGHT_EYE = range(42, 48)
NOSE_TIP = 30
OUTER_LEFT, OUTER_RIGHT = 36, 45


def pupil_ratio(gray_eye: np.ndarray, dark_share: float = config.GAZE_DARK_SHARE) -> Optional[tuple[float, float]]:
    """Centre of the darkest pixels of an eye crop, as 0..1 of its width and height (None if nothing dark)."""
    if gray_eye.size == 0 or gray_eye.shape[0] < 3 or gray_eye.shape[1] < 5:
        return None
    darkest, median = float(gray_eye.min()), float(np.median(gray_eye))
    if median - darkest < 10:  # no contrast: eyes closed or the crop missed the eye
        return None
    # the darkest share of the crop, but never brighter than halfway to the median (a small pupil must not
    # pull the threshold up into the white of the eye)
    level = min(np.percentile(gray_eye, dark_share * 100), darkest + 0.5 * (median - darkest))
    ys, xs = np.nonzero(gray_eye <= level)
    if len(xs) == 0:
        return None
    return float(xs.mean() / max(1, gray_eye.shape[1] - 1)), float(ys.mean() / max(1, gray_eye.shape[0] - 1))


def eye_box(points: np.ndarray, pad: float = 0.25) -> tuple[int, int, int, int]:
    """Bounding box (x0, y0, x1, y1) around 6 eye landmarks, padded a little."""
    x0, y0 = points.min(axis=0)
    x1, y1 = points.max(axis=0)
    px, py = (x1 - x0) * pad, (y1 - y0) * pad
    return int(x0 - px), int(y0 - py * 2), int(x1 + px), int(y1 + py * 2)


def features(gray: np.ndarray, landmarks: np.ndarray) -> Optional[np.ndarray]:
    """[rx, ry, head_x, head_y, 1] from a grayscale frame and its 68 landmarks, or None."""
    ratios = []
    for eye in (LEFT_EYE, RIGHT_EYE):
        x0, y0, x1, y1 = eye_box(landmarks[list(eye)])
        crop = gray[max(0, y0):max(0, y1), max(0, x0):max(0, x1)]
        r = pupil_ratio(crop)
        if r is None:
            return None
        ratios.append(r)
    rx, ry = np.mean(ratios, axis=0)
    eye_width = np.linalg.norm(landmarks[OUTER_RIGHT] - landmarks[OUTER_LEFT])
    if eye_width <= 1e-6:
        return None
    eyes_mid = (landmarks[OUTER_LEFT] + landmarks[OUTER_RIGHT]) / 2.0
    head = (landmarks[NOSE_TIP] - eyes_mid) / eye_width
    return np.array([rx, ry, head[0], head[1], 1.0])


class Calibration:
    """Least-squares map from eye/head features to a screen point, fitted from the 9-dot calibration."""

    def __init__(self) -> None:
        self.weights: Optional[np.ndarray] = None  # 5 x 2
        self.samples: list[tuple[np.ndarray, tuple[float, float]]] = []
        self.target: Optional[tuple[float, float]] = None
        self.target_since = 0.0

    @property
    def ready(self) -> bool:
        return self.weights is not None

    def start(self) -> None:
        self.samples, self.target = [], None

    def dot(self, x: float, y: float, now: float) -> None:
        self.target, self.target_since = (x, y), now

    def add(self, feature: np.ndarray, now: float) -> None:
        """Keep samples only after the eyes have had time to settle on the dot."""
        if self.target is not None and now - self.target_since >= config.GAZE_SETTLE_SECONDS:
            self.samples.append((feature, self.target))

    def fit(self) -> float:
        """Fit the map; returns the mean error in screen fractions. Needs samples from at least 5 dots."""
        dots = {t for _, t in self.samples}
        if len(dots) < 5:
            raise ValueError(f"calibration needs at least 5 dots with samples, got {len(dots)}")
        f = np.array([s for s, _ in self.samples])
        y = np.array([t for _, t in self.samples])
        self.weights, *_ = np.linalg.lstsq(f, y, rcond=None)
        self.target = None
        return float(np.mean(np.linalg.norm(f @ self.weights - y, axis=1)))

    def apply(self, feature: np.ndarray) -> tuple[float, float]:
        x, y = feature @ self.weights
        return float(np.clip(x, 0.0, 1.0)), float(np.clip(y, 0.0, 1.0))


class GazeTracker:
    """Features in, smoothed GAZE lines out; handles the CALIB lines from the table."""

    def __init__(self, clock: Callable[[], float]) -> None:
        self.clock = clock
        self.calibration = Calibration()
        self.calibrating = False
        self.recent: deque[tuple[float, float]] = deque(maxlen=config.GAZE_SMOOTH_FRAMES)
        self.lock = threading.Lock()  # CALIB lines arrive on the socket thread, frames on the camera thread

    def handle(self, line: str) -> list[str]:
        """CALIB|start, CALIB|dot|x|y, CALIB|done from the table. Returns lines to send back."""
        with self.lock:
            return self._handle(line)

    def _handle(self, line: str) -> list[str]:
        parts = line.strip().split("|")
        if parts[0] != "CALIB":
            return []
        if parts[1:2] == ["start"]:
            self.calibration.start()
            self.calibrating = True
        elif parts[1:2] == ["dot"] and len(parts) == 4:
            self.calibration.dot(float(parts[2]), float(parts[3]), self.clock())
        elif parts[1:2] == ["done"]:
            self.calibrating = False
            try:
                error = self.calibration.fit()
                log.info("Gaze calibrated, mean error %.3f of the screen", error)
                return [f"GAZE|calibrated|{error:.3f}"]
            except (ValueError, np.linalg.LinAlgError) as problem:
                log.warning("Gaze calibration failed: %s", problem)
                return ["GAZE|failed|0"]
        return []

    def update(self, feature: Optional[np.ndarray]) -> list[str]:
        with self.lock:
            return self._update(feature)

    def _update(self, feature: Optional[np.ndarray]) -> list[str]:
        if feature is None:
            return []
        if self.calibrating:
            self.calibration.add(feature, self.clock())
            return []
        if not self.calibration.ready:
            return []
        self.recent.append(self.calibration.apply(feature))
        x, y = np.mean(self.recent, axis=0)
        return [f"GAZE|{x:.3f}|{y:.3f}"]


class GazeProcessor:
    """FrameHub processor: Lab 8 dlib detector + 68-landmark predictor on the shared person-camera frames."""

    name = "gaze"

    def __init__(self, clock: Callable[[], float] = None) -> None:
        import time

        import cv2
        import dlib  # Lab 8
        import face_recognition_models  # ships the same shape_predictor_68_face_landmarks.dat the lab uses

        self.cv2 = cv2
        self.detector = dlib.get_frontal_face_detector()
        self.predictor = dlib.shape_predictor(face_recognition_models.pose_predictor_model_location())
        self.dlib = dlib
        self.tracker = GazeTracker(clock or time.monotonic)
        self.every_n = config.GAZE_EVERY_N
        self.offset = 0

    def landmarks(self, gray: np.ndarray) -> Optional[np.ndarray]:
        scale = config.GAZE_DETECT_SCALE
        small = self.cv2.resize(gray, (0, 0), fx=scale, fy=scale)
        faces = self.detector(small)
        if not faces:
            return None
        f = max(faces, key=lambda r: r.width() * r.height())
        rect = self.dlib.rectangle(int(f.left() / scale), int(f.top() / scale), int(f.right() / scale),
                                   int(f.bottom() / scale))
        shape = self.predictor(gray, rect)
        return np.array([(shape.part(i).x, shape.part(i).y) for i in range(68)], dtype=float)

    def process(self, frame) -> list[str]:
        gray = self.cv2.cvtColor(frame, self.cv2.COLOR_BGR2GRAY)
        points = self.landmarks(gray)
        return self.tracker.update(features(gray, points) if points is not None else None)
