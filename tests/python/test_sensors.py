"""Shared frames, expression smoothing, privacy switch (no camera or models needed)."""
import socket
import threading
import time
import unittest

from brain import config
from brain.link import TableLink
from brain.sensors import (ExpressionSmoother, FrameHub, Privacy, expression_message, face_message, seen_message)


class FakeProcessor:
    def __init__(self, name, every_n, fail=False):
        self.name, self.every_n, self.fail, self.frames = name, every_n, fail, 0

    def process(self, frame):
        self.frames += 1
        if self.fail:
            raise RuntimeError("model crashed")
        return [f"{self.name}|{frame}"]


class FrameHubTest(unittest.TestCase):
    def test_each_detector_on_its_own_schedule(self):
        face, yolo = FakeProcessor("face", 10), FakeProcessor("yolo", 3)
        hub = FrameHub([face, yolo])
        for i in range(30):
            hub.push(i)
        self.assertEqual((face.frames, yolo.frames), (3, 10))

    def test_one_failing_detector_does_not_stop_the_others(self):
        bad, good = FakeProcessor("expr", 1, fail=True), FakeProcessor("yolo", 1)
        hub = FrameHub([bad, good])
        self.assertEqual(hub.push("f"), ["yolo|f"])

    def test_privacy_switches_face_off_only(self):
        privacy = Privacy()
        face, yolo = FakeProcessor("face", 1), FakeProcessor("yolo", 1)
        hub = FrameHub([face, yolo], privacy.allows)
        privacy.handle("PRIVACY|face=off")
        self.assertEqual(hub.push("f"), ["yolo|f"])
        privacy.handle("PRIVACY|face=on")
        self.assertEqual(len(hub.push("f")), 2)


class SmootherTest(unittest.TestCase):
    def test_never_reacts_to_a_single_frame(self):
        s = ExpressionSmoother(window=10, min_share=0.6)
        readings = [s.add(lbl) for lbl in ["neutral"] * 10 + ["angry"] + ["neutral"] * 5]
        self.assertEqual([r.label for r in readings if r], ["neutral"])

    def test_sustained_change_is_reported_once(self):
        s = ExpressionSmoother(window=10, min_share=0.6)
        readings = [s.add(lbl, 0.8) for lbl in ["neutral"] * 10 + ["sad"] * 15]
        self.assertEqual([r.label for r in readings if r], ["neutral", "sad"])
        self.assertAlmostEqual([r for r in readings if r][-1].confidence, 0.8)

    def test_mixed_frames_report_nothing(self):
        s = ExpressionSmoother(window=10, min_share=0.6)
        self.assertTrue(all(s.add(lbl) is None for lbl in ["happy", "sad"] * 10))

    def test_missing_faces_are_skipped(self):
        s = ExpressionSmoother(window=3, min_share=0.6)
        self.assertEqual([r.label for r in map(s.add, ["happy", None, "happy", None, "happy"]) if r], ["happy"])

    def test_defaults_and_messages(self):
        self.assertEqual(ExpressionSmoother().frames.maxlen, config.EXPRESSION_WINDOW)
        s = ExpressionSmoother(window=1, min_share=0.5)
        self.assertEqual(expression_message(s.add("happy", 0.712)), "EXPR|happy|0.71")
        self.assertEqual(face_message("Mona", 0.5), "FACE|Mona|0.50")
        self.assertEqual(seen_message({"person": 2, "cup": 1}), "SEEN|cup=1;person=2")


class PrivacyOverSocketTest(unittest.TestCase):
    def test_java_can_switch_face_off(self):
        privacy, stop = Privacy(), threading.Event()
        link = TableLink(port=0, on_line=privacy.handle)
        threading.Thread(target=link.accept_forever, args=(stop,), daemon=True).start()
        try:
            with socket.create_connection((config.HOST, link.port), timeout=2) as java:
                java.sendall(b"PRIVACY|face=off\n")
                deadline = time.time() + 2
                while privacy.allows("face") and time.time() < deadline:
                    time.sleep(0.01)
                self.assertFalse(privacy.allows("face"))
                self.assertTrue(privacy.allows("yolo"))
        finally:
            stop.set()
            link.close()


if __name__ == "__main__":
    unittest.main()
