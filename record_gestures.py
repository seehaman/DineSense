"""
DineSense gesture recorder and tester.
Uses MediaPipe Holistic (Lab 3) and DollarPy (Week 5 lab).

Run from the project folder.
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

import cv2
import mediapipe as mp

from brain import config
from brain.brain import read_frame
from brain.gestures import is_gesture_sized, load_templates, recognize, save_templates, wrist_from_results

LABELS = {ord("1"): "swipe", ord("2"): "check", ord("3"): "cross"}


def put(frame, text, y, color=(255, 255, 255)):
    cv2.putText(frame, text, (15, y), cv2.FONT_HERSHEY_SIMPLEX, 0.7, (0, 0, 0), 4)
    cv2.putText(frame, text, (15, y), cv2.FONT_HERSHEY_SIMPLEX, 0.7, color, 2)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--cam", type=int, default=0)
    ap.add_argument("--hand", choices=["right", "left"], default="right")
    ap.add_argument("--test", action="store_true")
    args = ap.parse_args()

    wrist_id = config.RIGHT_WRIST if args.hand == "right" else config.LEFT_WRIST
    data = load_templates()
    if args.test and not data:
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
    widths = []
    message = "Press SPACE to start a sample"

    while True:
        frame = read_frame(cap)  # waits for a phone camera to warm up
        if frame is None:
            print("Camera stopped sending frames.")
            break
        # MediaPipe gets the unmirrored frame, so landmark 16 really is the right wrist.
        # Only the preview is mirrored; wrist positions are converted to that mirrored view.
        results = holistic.process(cv2.cvtColor(frame, cv2.COLOR_BGR2RGB))
        if results.pose_landmarks:
            draw.draw_landmarks(frame, results.pose_landmarks, mp.solutions.holistic.POSE_CONNECTIONS)
        frame = cv2.flip(frame, 1)
        h, w = frame.shape[:2]

        wrist = wrist_from_results(results, wrist_id)
        if wrist:
            cv2.circle(frame, (int(wrist.x * w), int(wrist.y * h)), 12, (0, 255, 255), -1)
            if recording:
                path.append((wrist.x, wrist.y))
                widths.append(wrist.shoulder_width)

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
                save_templates(data)
                message = f"Removed last {label} sample"
        if key == ord(" "):
            if not recording:
                recording = True
                path = []
                widths = []
                message = "Recording... press SPACE when done"
            else:
                recording = False
                width = sum(widths) / len(widths) if widths else 0
                if not is_gesture_sized(path, width):
                    message = "Too short or too small, try again (bigger movement)"
                elif args.test:
                    result = recognize(data, path)
                    if result is None or result.score < config.MIN_SCORE:
                        message = "No gesture recognised"
                    else:
                        message = f"Recognised: {result.name} ({result.score:.2f})"
                    print(message)
                else:
                    data.setdefault(label, []).append(path)
                    save_templates(data)
                    message = f"Saved {label} sample #{len(data[label])}"
                    print(message)

    cap.release()
    holistic.close()
    cv2.destroyAllWindows()


if __name__ == "__main__":
    main()
