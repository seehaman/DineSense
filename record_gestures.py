"""
DineSense gesture recorder and tester.
Uses MediaPipe Holistic (Lab 3) and DollarPy (Week 5 lab).

Record templates:  python record_gestures.py
Test recognition:  python record_gestures.py --test
Options:           --cam 0 or 1     --hand right or left

Keys (record mode)
  1 = swipe    2 = check (tick)    3 = cross (X)
  SPACE = start / stop one sample
  U = undo last sample of the current gesture
  Q = quit
Keys (test mode)
  SPACE = start / stop one gesture, then the result shows on screen
  Q = quit
"""
import argparse
import json
import os

import cv2
import mediapipe as mp
from dollarpy import Recognizer, Template, Point

LABELS = {ord("1"): "swipe", ord("2"): "check", ord("3"): "cross"}
FILE = "gesture_templates.json"
MIN_POINTS = 10  # ignore accidental very short samples


def load():
    if os.path.exists(FILE):
        with open(FILE) as f:
            return json.load(f)
    return {}


def save(data):
    with open(FILE, "w") as f:
        json.dump(data, f)


def build_recognizer(data):
    templates = []
    for label, samples in data.items():
        for path in samples:
            templates.append(Template(label, [Point(x, y, 1) for x, y in path]))
    return Recognizer(templates) if templates else None


def classify(recognizer, path):
    result = recognizer.recognize([Point(x, y, 1) for x, y in path])
    name, score = result[0], result[1]
    # DollarPy compares the SHAPE of the path, not its direction,
    # so a left and a right swipe look the same to it.
    # The direction comes from where the hand started and ended.
    if name == "swipe":
        name = "swipe_right" if path[-1][0] > path[0][0] else "swipe_left"
    return name, score


def put(frame, text, y, color=(255, 255, 255)):
    cv2.putText(frame, text, (15, y), cv2.FONT_HERSHEY_SIMPLEX, 0.7, (0, 0, 0), 4)
    cv2.putText(frame, text, (15, y), cv2.FONT_HERSHEY_SIMPLEX, 0.7, color, 2)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--cam", type=int, default=0)
    ap.add_argument("--hand", choices=["right", "left"], default="right")
    ap.add_argument("--test", action="store_true")
    args = ap.parse_args()

    wrist_id = 16 if args.hand == "right" else 15  # MediaPipe pose wrist landmarks
    data = load()
    recognizer = None
    if args.test:
        recognizer = build_recognizer(data)
        if recognizer is None:
            print("No templates yet. Record first: python record_gestures.py")
            return

    cap = cv2.VideoCapture(args.cam)
    if not cap.isOpened():
        print(f"Camera {args.cam} did not open. Try --cam 1")
        return

    holistic = mp.solutions.holistic.Holistic(
        min_detection_confidence=0.5, min_tracking_confidence=0.5
    )
    draw = mp.solutions.drawing_utils

    label = "swipe"
    recording = False
    path = []
    message = "Press SPACE to start a sample"

    while True:
        ok, frame = cap.read()
        if not ok:
            print("Camera stopped sending frames.")
            break
        frame = cv2.flip(frame, 1)  # mirror view, as in the Lab 3 notebook
        h, w = frame.shape[:2]
        results = holistic.process(cv2.cvtColor(frame, cv2.COLOR_BGR2RGB))

        if results.pose_landmarks:
            draw.draw_landmarks(
                frame, results.pose_landmarks, mp.solutions.holistic.POSE_CONNECTIONS
            )
            lm = results.pose_landmarks.landmark[wrist_id]
            if lm.visibility > 0.5:
                cv2.circle(frame, (int(lm.x * w), int(lm.y * h)), 12, (0, 255, 255), -1)
                if recording:
                    path.append((lm.x, lm.y))

        for i in range(1, len(path)):
            p1 = (int(path[i - 1][0] * w), int(path[i - 1][1] * h))
            p2 = (int(path[i][0] * w), int(path[i][1] * h))
            cv2.line(frame, p1, p2, (0, 0, 255) if recording else (0, 200, 0), 3)

        mode = "TEST" if args.test else "RECORD"
        put(frame, f"{mode} mode | tracking {args.hand} wrist (yellow dot)", 30)
        if not args.test:
            counts = "  ".join(f"{k}:{len(data.get(k, []))}" for k in LABELS.values())
            put(frame, f"Gesture: {label.upper()}   samples -> {counts}", 60)
            put(frame, "1 swipe  2 check  3 cross  SPACE start/stop  U undo  Q quit", h - 20)
        else:
            put(frame, "SPACE start/stop  Q quit", h - 20)
        put(frame, message, 90, (0, 255, 255))
        if recording:
            cv2.circle(frame, (w - 30, 30), 12, (0, 0, 255), -1)

        cv2.imshow("DineSense gestures", frame)
        key = cv2.waitKey(1) & 0xFF

        if key == ord("q"):
            break
        if not args.test and key in LABELS and not recording:
            label = LABELS[key]
            message = f"Selected {label}. Press SPACE to start"
        if not args.test and key == ord("u") and not recording:
            if data.get(label):
                data[label].pop()
                save(data)
                message = f"Removed last {label} sample"
        if key == ord(" "):
            if not recording:
                recording = True
                path = []
                message = "Recording... press SPACE when done"
            else:
                recording = False
                if len(path) < MIN_POINTS:
                    message = "Too short, try again (move slower)"
                elif args.test:
                    name, score = classify(recognizer, path)
                    message = f"Recognised: {name} ({score:.2f})"
                    print(message)
                else:
                    data.setdefault(label, []).append(path)
                    save(data)
                    message = f"Saved {label} sample #{len(data[label])}"
                    print(message)

    cap.release()
    holistic.close()
    cv2.destroyAllWindows()


if __name__ == "__main__":
    main()
