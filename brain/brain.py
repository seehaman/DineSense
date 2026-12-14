"""DineSense Python brain. Run from the project folder:  python -m brain.brain

Camera loop (main thread, macOS needs windows there) -> MediaPipe -> DollarPy -> GESTURE lines.
Bluetooth thread -> PROFILE lines. Socket thread waits for the Java table.
Options: --cam N  --hand right|left  --no-camera  --no-bluetooth
"""
from __future__ import annotations

import argparse
import logging
import threading
import time

from . import config
from .context import ProfileTracker, load_profiles
from .gestures import LiveGestures, load_templates, wrist_from_results
from .help import RaisedHand, hand_raised
from .link import TableLink, gesture_message, help_message, profile_message
from .sensors import FrameHub, Privacy, make_processors

log = logging.getLogger("brain")
CAMERA_WARMUP_TRIES = 60  # phone cameras can take a moment before the first frame


def read_frame(cap):
    for _ in range(CAMERA_WARMUP_TRIES):
        ok, frame = cap.read()
        if ok and frame is not None:
            return frame
        time.sleep(0.05)
    return None


def put(cv2, frame, text: str, y: int, color=(255, 255, 255)) -> None:
    cv2.putText(frame, text, (15, y), cv2.FONT_HERSHEY_SIMPLEX, 0.7, (0, 0, 0), 4)
    cv2.putText(frame, text, (15, y), cv2.FONT_HERSHEY_SIMPLEX, 0.7, color, 2)


def draw_boxes(cv2, view, boxes) -> None:
    """YOLO boxes on the mirrored preview (boxes come from the unmirrored frame)."""
    w = view.shape[1]
    for x1, y1, x2, y2, name, conf in boxes:
        left, right = w - x2, w - x1
        cv2.rectangle(view, (left, y1), (right, y2), (0, 200, 255), 2)
        cv2.putText(view, f"{name} {conf:.2f}", (left + 4, max(18, y1 - 6)), cv2.FONT_HERSHEY_SIMPLEX, 0.6,
                    (0, 200, 255), 2)


def run_camera(link: TableLink, tracker: ProfileTracker, cam: int, wrist_id: int, stop: threading.Event,
               privacy: Privacy, handlers: list) -> None:
    import cv2
    import mediapipe as mp

    templates = load_templates()
    missing = [g for g in config.GESTURES if g not in templates]
    if missing:
        log.warning("No recordings for %s. Record them with record_gestures.py", ", ".join(missing))
    live = LiveGestures(templates, time.monotonic)
    raiser = RaisedHand(time.monotonic)
    hub = FrameHub(make_processors(), privacy.allows)  # the same frames feed face ID, expressions and YOLO
    log.info("Phase 2 detectors: %s", ", ".join(p.name for p in hub.processors) or "none installed")
    yolo = next((p for p in hub.processors if p.name == "yolo"), None)
    gaze = next((p for p in hub.processors if p.name == "gaze"), None)
    if gaze:  # calibration lines from the table go to the gaze tracker; its answers go back
        handlers.append(lambda line: [link.send(reply) for reply in gaze.tracker.handle(line)])
    show_boxes = False  # Y toggles the YOLO debug overlay for the demo

    cap = cv2.VideoCapture(cam)
    if not cap.isOpened() or read_frame(cap) is None:
        raise SystemExit(f"Camera {cam} did not open. Try --cam 1, or allow Terminal to use the camera.")
    holistic = mp.solutions.holistic.Holistic(
        min_detection_confidence=config.MIN_DETECTION_CONFIDENCE,
        min_tracking_confidence=config.MIN_TRACKING_CONFIDENCE,
    )
    last = "none yet"
    try:
        while not stop.is_set():
            frame = read_frame(cap)
            if frame is None:
                log.error("Camera stopped sending frames")
                break
            results = holistic.process(cv2.cvtColor(frame, cv2.COLOR_BGR2RGB))  # unmirrored for MediaPipe
            for line in hub.push(frame):
                link.send(line)
            raised = hand_raised(results)
            if raised:
                live.cancel()  # a hand going up to call a waiter is not a swipe or a check
                result = None
            else:
                result = live.update(wrist_from_results(results, wrist_id))
            if raiser.update(raised):
                last = "raised hand: HELP"
                log.info("Raised hand: calling a waiter")
                link.send(help_message())
            if result:
                last = f"{result.name} ({result.score:.2f})"
                log.info("Gesture %s", last)
                link.send(gesture_message(result.name, result.score))

            view = cv2.flip(frame, 1)  # mirrored only for the person watching
            if results.pose_landmarks:
                h, w = view.shape[:2]
                for (x1, y1), (x2, y2) in zip(live.path, live.path[1:]):
                    cv2.line(view, (int(x1 * w), int(y1 * h)), (int(x2 * w), int(y2 * h)), (0, 0, 255), 3)
            state = "recording" if live.is_recording else "waiting for a gesture"
            put(cv2, view, f"Customer: {tracker.current}   Java: {'connected' if link.connected else 'waiting'}", 30)
            put(cv2, view, f"Gesture: {state}   last: {last}", 60, (0, 255, 255))
            if show_boxes and yolo:
                draw_boxes(cv2, view, yolo.boxes)
            put(cv2, view, "Q quit   Y object boxes" if yolo else "Q quit", view.shape[0] - 20)
            cv2.imshow("DineSense brain", view)
            key = cv2.waitKey(1) & 0xFF
            if key == ord("q"):
                break
            if key == ord("y"):
                show_boxes = not show_boxes
    finally:
        cap.release()
        holistic.close()
        cv2.destroyAllWindows()


def main() -> None:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(name)s: %(message)s", datefmt="%H:%M:%S")
    ap = argparse.ArgumentParser(description="DineSense Python brain")
    ap.add_argument("--cam", type=int, default=0)
    ap.add_argument("--hand", choices=["right", "left"], default="right")
    ap.add_argument("--no-camera", action="store_true", help="socket and Bluetooth only")
    ap.add_argument("--no-bluetooth", action="store_true", help="always Guest")
    args = ap.parse_args()

    stop = threading.Event()
    privacy = Privacy()
    handlers = [privacy.handle]  # every line from the table goes to each handler (privacy, gaze calibration)
    link = TableLink(greeting=lambda: [profile_message(tracker.current)],  # tracker exists before Java connects
                     on_line=lambda line: [handle(line) for handle in handlers])
    tracker = ProfileTracker(on_change=lambda name: link.send(profile_message(name)))
    log.info("Waiting for the Java table on %s:%d", config.HOST, link.port)
    threading.Thread(target=link.accept_forever, args=(stop,), daemon=True).start()
    if not args.no_bluetooth:
        threading.Thread(target=tracker.scan_forever, args=(load_profiles, stop), daemon=True).start()

    wrist_id = config.RIGHT_WRIST if args.hand == "right" else config.LEFT_WRIST
    try:
        if args.no_camera:
            while True:
                time.sleep(1)
        else:
            run_camera(link, tracker, args.cam, wrist_id, stop, privacy, handlers)
    except KeyboardInterrupt:
        pass
    finally:
        stop.set()
        link.close()


if __name__ == "__main__":
    main()
