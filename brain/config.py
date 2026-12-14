"""Shared settings for the DineSense Python brain."""
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MENU_FILE = ROOT / "menu.csv"
PROFILES_FILE = ROOT / "profiles.csv"
TEMPLATES_FILE = ROOT / "gesture_templates.json"
FACES_DIR = ROOT / "data" / "faces"
YOLO_WEIGHTS = ROOT / "models" / "yolo11n.pt"  # the Lab 7 weights

# Socket to the Java table (Lab 2: Python is the server, port from the python-server example)
HOST = "localhost"
PORT = 65434

# MediaPipe pose landmarks (Lab 3)
LEFT_SHOULDER, RIGHT_SHOULDER = 11, 12
LEFT_WRIST, RIGHT_WRIST = 15, 16
MIN_VISIBILITY = 0.5
MIN_DETECTION_CONFIDENCE = 0.5
MIN_TRACKING_CONFIDENCE = 0.5

# Gestures (Week 5 DollarPy). Distances are in shoulder widths so they work at any distance from the camera.
GESTURES = ("swipe", "check", "cross")
MIN_POINTS = 10            # a recorded or live path needs at least this many wrist samples
MIN_PATH_LENGTH = 1.5      # shorter movements are fidgeting, not gestures
MOTION_SPEED = 2.0         # wrist speed (shoulder widths per second) that counts as moving
REST_SECONDS = 0.4         # the hand must rest this long to end a gesture
MAX_GESTURE_SECONDS = 3.0  # longer movements are dropped
MIN_SCORE = 0.4            # DollarPy scores below this are "no gesture"
SPEED_SMOOTHING_FRAMES = 3

# Gaze (Lab 8 landmarks): pupil + head direction, mapped to the screen by a 9-dot calibration
GAZE_EVERY_N = 3              # about 10 gaze points a second
GAZE_DETECT_SCALE = 0.5       # dlib face detection on a half-size frame for speed
GAZE_DARK_SHARE = 0.12        # the darkest 12 % of an eye crop is the pupil/iris
GAZE_SETTLE_SECONDS = 0.6     # calibration samples start once the eyes have moved to the dot
GAZE_SMOOTH_FRAMES = 5

# Call for assistance: raised hand
RAISE_MARGIN = 0.6           # wrist must be this many shoulder widths above the nose (above the head)
RAISE_HOLD_SECONDS = 1.0
RAISE_COOLDOWN_SECONDS = 10.0

# Phase 2 detectors on the shared camera frames
EXPRESSION_WINDOW = 10        # frames the expression smoother looks at
EXPRESSION_MIN_SHARE = 0.6    # share of those frames that must agree
EXPRESSION_EVERY_N = 5        # DeepFace on every 5th frame
YOLO_EVERY_N = 6              # YOLO11n on every 6th frame, so gestures stay smooth
YOLO_CONF = 0.35              # the lab used 0.05 to show many boxes; 0.35 avoids phantom cups
YOLO_CLASSES = ("person", "cup", "bottle", "wine glass", "bowl", "fork", "knife", "spoon", "cell phone")
FACE_EVERY_N = 15             # face_recognition is the slowest; twice a second is plenty
FACE_TOLERANCE = 0.5          # stricter than the library default 0.6: a wrong match shows wrong allergies
FACE_REPEAT_SECONDS = 5.0     # the same face is reported at most every 5 s

# Bluetooth (Lab 3, bleak)
SCAN_SECONDS = 4.0
SCAN_INTERVAL_SECONDS = 10.0
MISSED_SCANS_BEFORE_GUEST = 2
GUEST = "Guest"
