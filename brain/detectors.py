"""The Phase 2 lab detectors, as FrameHub processors on the shared person-camera frames.

- YoloProcessor        Lab 7: Ultralytics YOLO11n (the lab's yolo11n.pt), model.predict(imgsz=640)
- ExpressionProcessor  Week 6: DeepFace.analyze(actions=['emotion']) with the lab's OpenCV face detector
- FaceProcessor        Week 6: face_recognition, as in face.ipynb (1/4-size frame, face_encodings,
                       compare_faces + the closest face_distance)
- GazeProcessor        Lab 8: dlib 68 landmarks -> pupil + head features -> calibrated screen point (gaze.py)

Each one is optional: if its library or files are missing, make_processors() skips it and says why.
No camera frame is stored; only counts, labels and face-encoding comparisons leave this module.
"""
from __future__ import annotations

import logging
import time
from pathlib import Path
from typing import Callable, Optional

import cv2
import numpy as np

from . import config
from .sensors import ExpressionSmoother, expression_message, face_message, seen_message

log = logging.getLogger(__name__)


class YoloProcessor:
    name = "yolo"

    def __init__(self, weights: Path = config.YOLO_WEIGHTS) -> None:
        from ultralytics import YOLO  # Lab 7

        self.model = YOLO(str(weights))
        self.every_n = config.YOLO_EVERY_N
        self.offset = 1
        self.boxes: list[tuple[int, int, int, int, str, float]] = []  # for the Y-key debug overlay

    def process(self, frame) -> list[str]:
        result = self.model.predict(frame, imgsz=640, conf=config.YOLO_CONF, verbose=False)[0]
        counts = {name: 0 for name in config.YOLO_CLASSES}
        boxes = []
        for cls, conf, xyxy in zip(result.boxes.cls.tolist(), result.boxes.conf.tolist(), result.boxes.xyxy.tolist()):
            name = result.names[int(cls)]
            if name in counts:
                counts[name] += 1
                x1, y1, x2, y2 = (int(v) for v in xyxy)
                boxes.append((x1, y1, x2, y2, name, float(conf)))
        self.boxes = boxes
        return [seen_message(counts)]


class ExpressionProcessor:
    name = "expression"

    def __init__(self) -> None:
        from deepface import DeepFace  # Week 6

        self.deepface = DeepFace
        self.every_n = config.EXPRESSION_EVERY_N
        self.offset = 2
        self.smoother = ExpressionSmoother()

    def read(self, frame) -> tuple[Optional[str], float]:
        """Dominant emotion of the biggest face, or (None, 0) when no face is found."""
        faces = self.deepface.analyze(frame, actions=["emotion"], detector_backend="opencv",
                                      enforce_detection=False, silent=True)
        faces = [f for f in faces if f.get("face_confidence", 0) > 0]
        if not faces:
            return None, 0.0
        face = max(faces, key=lambda f: f["region"]["w"] * f["region"]["h"])
        label = face["dominant_emotion"]
        return label, float(face["emotion"][label]) / 100.0

    def process(self, frame) -> list[str]:
        label, confidence = self.read(frame)
        reading = self.smoother.add(label, confidence)
        return [expression_message(reading)] if reading else []


def enrol(folder: Path, encode: Callable) -> tuple[list, list[str]]:
    """data/faces/<Name>/*.jpg -> (encodings, names). Photos with no face are skipped with a warning."""
    encodings, names = [], []
    for person in sorted(p for p in folder.iterdir() if p.is_dir()) if folder.exists() else []:
        for photo in sorted(person.glob("*")):
            if photo.suffix.lower() not in (".jpg", ".jpeg", ".png"):
                continue
            found = encode(photo)
            if found is None:
                log.warning("No face found in %s; photo skipped", photo)
                continue
            encodings.append(found)
            names.append(person.name)
    return encodings, names


class FaceProcessor:
    name = "face"

    def __init__(self, folder: Path = config.FACES_DIR, clock: Callable[[], float] = time.monotonic) -> None:
        import face_recognition  # Week 6

        self.fr = face_recognition
        self.every_n = config.FACE_EVERY_N
        self.offset = 3
        self.clock = clock
        self.last_sent: dict[str, float] = {}

        def encode(photo: Path):
            found = face_recognition.face_encodings(face_recognition.load_image_file(str(photo)))
            return found[0] if found else None

        self.known, self.names = enrol(folder, encode)
        if not self.known:
            raise FileNotFoundError(f"no enrolment photos in {folder}")
        log.info("Face identification: %d photos of %s", len(self.known), ", ".join(sorted(set(self.names))))

    def process(self, frame) -> list[str]:
        small = cv2.resize(frame, (0, 0), fx=0.25, fy=0.25)  # as in the lab: 1/4 size for speed
        rgb = np.ascontiguousarray(small[:, :, ::-1])
        lines = []
        for encoding in self.fr.face_encodings(rgb, self.fr.face_locations(rgb)):
            matches = self.fr.compare_faces(self.known, encoding, tolerance=config.FACE_TOLERANCE)
            distances = self.fr.face_distance(self.known, encoding)
            best = int(np.argmin(distances))
            if not matches[best]:
                continue
            name, now = self.names[best], self.clock()
            if now - self.last_sent.get(name, -1e9) >= config.FACE_REPEAT_SECONDS:
                self.last_sent[name] = now
                lines.append(face_message(name, 1.0 - float(distances[best])))
        return lines


def make_processors() -> list:
    """Every lab detector whose library and files are present. Missing ones are skipped with the reason."""
    made = []
    from .gaze import GazeProcessor  # Lab 8

    for factory in (YoloProcessor, ExpressionProcessor, FaceProcessor, GazeProcessor):
        try:
            made.append(factory())
        except (ImportError, FileNotFoundError, OSError) as error:
            log.warning("%s not available: %s", factory.name, error)
    return made
