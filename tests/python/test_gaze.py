"""Gaze (Lab 8): pupil finding, features, calibration, the CALIB protocol, the heatmap report."""
import tempfile
import unittest
from pathlib import Path

import numpy as np

from brain.gaze import Calibration, GazeTracker, features, pupil_ratio

LAB_PHOTO = Path.home() / "Desktop/University/HCI/labs-phase2/week6/people/obama.jpg"


def eye_image(px, py, w=40, h=20):
    """A light eye crop with a dark pupil centred at (px, py)."""
    img = np.full((h, w), 200, dtype=np.uint8)
    yy, xx = np.mgrid[0:h, 0:w]
    img[(xx - px) ** 2 + (yy - py) ** 2 <= 9] = 20
    return img


def fake_face(pupil_x):
    """Grayscale frame + 68 landmarks with both pupils at the same relative x."""
    gray = np.full((200, 300), 200, dtype=np.uint8)
    lm = np.zeros((68, 2))
    for start, cx in ((36, 100), (42, 200)):
        for i, (dx, dy) in enumerate([(-20, 0), (-10, -6), (10, -6), (20, 0), (10, 6), (-10, 6)]):
            lm[start + i] = (cx + dx, 80 + dy)
        yy, xx = np.mgrid[0:200, 0:300]
        gray[(xx - (cx - 20 + 40 * pupil_x)) ** 2 + (yy - 80) ** 2 <= 9] = 20
    lm[30] = (150, 120)  # nose tip
    return gray, lm


class PupilTest(unittest.TestCase):
    def test_pupil_position_is_found(self):
        rx, ry = pupil_ratio(eye_image(30, 10))
        self.assertAlmostEqual(rx, 30 / 39, places=2)
        self.assertAlmostEqual(ry, 10 / 19, places=2)

    def test_tiny_or_empty_crops(self):
        self.assertIsNone(pupil_ratio(np.zeros((2, 2), dtype=np.uint8)))
        self.assertIsNone(pupil_ratio(np.zeros((0, 10), dtype=np.uint8)))

    def test_features_follow_the_pupils(self):
        left = features(*fake_face(0.25))
        right = features(*fake_face(0.75))
        self.assertEqual(left.shape, (5,))
        self.assertLess(left[0], right[0])
        self.assertEqual(left[4], 1.0)


class CalibrationTest(unittest.TestCase):
    def test_recovers_a_linear_map(self):
        c = Calibration()
        truth = np.array([[2.0, 0.0], [0.0, 2.0], [0.5, 0.0], [0.0, 0.5], [-0.5, -0.5]])
        rng = np.random.default_rng(1)
        now = 0.0
        for dot in [(0.1, 0.1), (0.5, 0.1), (0.9, 0.1), (0.1, 0.9), (0.5, 0.5), (0.9, 0.9)]:
            c.dot(*dot, now)
            for _ in range(10):
                now += 0.1
                f = np.append(rng.random(4), 1.0)
                c.add(f, now)
                c.samples[-1:] = [(f, tuple(f @ truth))] if c.samples else []
        self.assertLess(c.fit(), 1e-9)
        f = np.array([0.2, 0.3, 0.1, 0.1, 1.0])
        np.testing.assert_allclose(c.apply(f), np.clip(f @ truth, 0, 1), atol=1e-9)

    def test_settle_time_skips_first_samples(self):
        c = Calibration()
        c.dot(0.5, 0.5, 10.0)
        c.add(np.ones(5), 10.2)
        c.add(np.ones(5), 10.7)
        self.assertEqual(len(c.samples), 1)

    def test_too_few_dots_fails(self):
        c = Calibration()
        c.dot(0.5, 0.5, 0)
        c.add(np.ones(5), 1)
        with self.assertRaises(ValueError):
            c.fit()


class TrackerTest(unittest.TestCase):
    def test_calib_protocol_then_gaze_lines(self):
        now = [0.0]
        t = GazeTracker(lambda: now[0])
        self.assertEqual(t.update(np.ones(5)), [], "nothing before calibration")
        t.handle("CALIB|start")
        for i, (x, y) in enumerate([(0.1, 0.1), (0.5, 0.1), (0.9, 0.1), (0.1, 0.5), (0.5, 0.5), (0.9, 0.5),
                                    (0.1, 0.9), (0.5, 0.9), (0.9, 0.9)]):
            t.handle(f"CALIB|dot|{x}|{y}")
            for _ in range(8):
                now[0] += 0.15
                self.assertEqual(t.update(np.array([x, y, 0.0, 0.0, 1.0])), [])
        reply = t.handle("CALIB|done")
        self.assertTrue(reply[0].startswith("GAZE|calibrated|"))
        line = t.update(np.array([0.9, 0.1, 0.0, 0.0, 1.0]))[0]
        x, y = (float(v) for v in line.split("|")[1:])
        self.assertAlmostEqual(x, 0.9, places=2)
        self.assertAlmostEqual(y, 0.1, places=2)

    def test_failed_calibration_is_reported(self):
        t = GazeTracker(lambda: 0.0)
        t.handle("CALIB|start")
        self.assertEqual(t.handle("CALIB|done"), ["GAZE|failed|0"])
        self.assertEqual(t.handle("PRIVACY|face=off"), [])


class ReportTest(unittest.TestCase):
    def test_hits_and_heatmap(self):
        import importlib.util
        import sys

        root = Path(__file__).resolve().parents[2]
        spec = importlib.util.spec_from_file_location("gaze_report", root / "evaluation" / "gaze_report.py")
        report = importlib.util.module_from_spec(spec)
        sys.modules["gaze_report"] = report
        spec.loader.exec_module(report)

        d = Path(tempfile.mkdtemp())
        (d / "session_x.csv").write_text(
            "time,elapsed_ms,event,customer,detail\n"
            "t,1,gaze_dwell,Mona,target=category: Desserts;ms=1200\n"
            "t,2,gaze_dwell,Mona,target=order panel;ms=400\n"
            "t,3,gaze_dwell,Mona,target=category: Desserts;ms=800\n", encoding="utf-8")
        totals = report.hits(d / "session_x.csv")
        self.assertEqual(list(totals), ["category: Desserts", "order panel"])
        self.assertEqual(totals["category: Desserts"], (2, 2.0))
        rng = np.random.default_rng(0)
        (d / "points.csv").write_text("\n".join(f"{int(x)}, {int(y)}" for x, y in
                                                rng.normal([700, 450], 80, size=(200, 2))), encoding="utf-8")
        import cv2

        cv2.imwrite(str(d / "bg.png"), np.full((900, 1440, 3), 40, dtype=np.uint8))
        out = report.heatmap(d / "points.csv", d / "bg.png", d / "heat.png")
        self.assertTrue(out.exists() and out.stat().st_size > 1000)
        self.assertTrue(report.hits_chart(totals, d / "hits.png").exists())


@unittest.skipUnless(LAB_PHOTO.exists(), "lab photo not on this Mac")
class LandmarksTest(unittest.TestCase):
    def test_lab_method_finds_68_landmarks_and_features(self):
        import cv2

        from brain.gaze import GazeProcessor

        g = GazeProcessor()
        gray = cv2.cvtColor(cv2.imread(str(LAB_PHOTO)), cv2.COLOR_BGR2GRAY)
        points = g.landmarks(cv2.resize(gray, (0, 0), fx=2, fy=2))
        self.assertEqual(points.shape, (68, 2))
        self.assertIsNotNone(features(cv2.resize(gray, (0, 0), fx=2, fy=2), points))


if __name__ == "__main__":
    unittest.main()
