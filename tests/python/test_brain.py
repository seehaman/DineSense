"""Unit tests for the Python brain. Run from the project folder:  .venv/bin/python -m unittest discover tests/python"""
import socket
import threading
import time
import unittest

from brain import config
from brain.context import Device, Profile, ProfileTracker, load_profiles, match_profile
from brain.gestures import LiveGestures, WristSample, is_gesture_sized, path_length, recognize
from brain.link import TableLink, gesture_message, profile_message

FPS = 30
WIDTH = 0.2  # shoulder width in frame units


def line(x0, y0, x1, y1, n=20):
    return [(x0 + (x1 - x0) * i / (n - 1), y0 + (y1 - y0) * i / (n - 1)) for i in range(n)]


SWIPE = line(0.2, 0.5, 0.8, 0.5)
CHECK = line(0.3, 0.4, 0.4, 0.55, 10) + line(0.4, 0.55, 0.7, 0.2, 16)
CROSS = line(0.3, 0.3, 0.7, 0.7, 13) + line(0.7, 0.3, 0.3, 0.7, 13)
TEMPLATES = {"swipe": [SWIPE], "check": [CHECK], "cross": [CROSS]}


class FakeClock:
    def __init__(self):
        self.now = 0.0

    def __call__(self):
        return self.now


def feed(live, clock, path, rest_frames=20):
    """Hold still, perform the path at camera speed, hold still. Returns every result."""
    results = []
    stream = [path[0]] * 10 + list(path) + [path[-1]] * rest_frames
    for x, y in stream:
        clock.now += 1 / FPS
        result = live.update(WristSample(x, y, WIDTH))
        if result:
            results.append(result)
    return results


class RecognitionTest(unittest.TestCase):
    def test_each_gesture_is_recognised(self):
        for name, path in [("swipe_right", SWIPE), ("check", CHECK), ("cross", CROSS)]:
            self.assertEqual(recognize(TEMPLATES, path).name, name)

    def test_swipe_direction_comes_from_start_and_end(self):
        self.assertEqual(recognize(TEMPLATES, SWIPE[::-1]).name, "swipe_left")

    def test_templates_do_not_grow_between_calls(self):
        sizes = [len(p) for p in TEMPLATES["swipe"]]
        for _ in range(3):
            recognize(TEMPLATES, CHECK)
        self.assertEqual([len(p) for p in TEMPLATES["swipe"]], sizes)

    def test_still_hand_does_not_crash(self):
        self.assertIsNone(recognize(TEMPLATES, [(0.5, 0.5)] * 20))
        self.assertIsNone(recognize({}, SWIPE))

    def test_small_movements_are_not_gestures(self):
        self.assertTrue(is_gesture_sized(SWIPE, WIDTH))
        self.assertFalse(is_gesture_sized(line(0.5, 0.5, 0.52, 0.5), WIDTH))
        self.assertFalse(is_gesture_sized(SWIPE[:5], WIDTH))
        self.assertAlmostEqual(path_length([(0, 0), (3, 4)]), 5)


class LiveGesturesTest(unittest.TestCase):
    def setUp(self):
        self.clock = FakeClock()
        self.live = LiveGestures(TEMPLATES, self.clock)

    def test_gesture_fires_once_after_the_hand_rests(self):
        results = feed(self.live, self.clock, CHECK)
        self.assertEqual([r.name for r in results], ["check"])

    def test_two_gestures_in_a_row(self):
        # the second swipe starts where the first one ended, as a real hand would
        names = [r.name for r in feed(self.live, self.clock, SWIPE) + feed(self.live, self.clock, SWIPE[::-1])]
        self.assertEqual(names, ["swipe_right", "swipe_left"])

    def test_live_cross(self):
        self.assertEqual([r.name for r in feed(self.live, self.clock, CROSS)], ["cross"])

    def test_resting_and_fidgeting_hands_fire_nothing(self):
        wiggle = [(0.5 + (0.005 if i % 2 else -0.005), 0.5) for i in range(90)]
        self.assertEqual(feed(self.live, self.clock, wiggle), [])

    def test_lost_frames_do_not_end_the_gesture(self):
        results = []
        for i, (x, y) in enumerate([CHECK[0]] * 10 + CHECK + [CHECK[-1]] * 20):
            self.clock.now += 1 / FPS
            sample = None if i in (15, 16) else WristSample(x, y, WIDTH)
            result = self.live.update(sample)
            if result:
                results.append(result.name)
        self.assertEqual(results, ["check"])

    def test_endless_movement_is_dropped(self):
        circle = [(0.5 + 0.2 * __import__("math").cos(i / 5), 0.5) for i in range(200)]
        self.assertEqual(feed(self.live, self.clock, circle, rest_frames=0), [])


class ContextTest(unittest.TestCase):
    PROFILES = [Profile("Mona", "Mona"), Profile("Karim", "AA:BB"), Profile("Guest", "")]

    def test_profiles_file_has_the_three_customers(self):
        self.assertEqual([p.name for p in load_profiles()], ["Mona", "Karim", "Guest"])

    def test_match_by_name_or_address(self):
        self.assertEqual(match_profile([Device("Mona's iPhone", "11:22")], self.PROFILES), "Mona")
        self.assertEqual(match_profile([Device("", "aa:bb")], self.PROFILES), "Karim")

    def test_unknown_or_nameless_devices_are_guest(self):
        self.assertEqual(match_profile([Device("Speaker", "33:44"), Device("", "")], self.PROFILES), "Guest")
        self.assertEqual(match_profile([], self.PROFILES), "Guest")

    def test_one_missed_scan_keeps_the_customer(self):
        changes = []
        tracker = ProfileTracker(changes.append)
        for found in ["Mona", "Guest", "Mona", "Guest", "Guest"]:
            tracker.apply_scan(found)
        self.assertEqual(changes, ["Mona", "Guest"])

    def test_profiles_are_reloaded_every_scan(self):
        changes, stop, calls = [], threading.Event(), []

        def loader():
            calls.append(1)
            return [Profile("Mona", "Mona")] if len(calls) == 1 else [Profile("Karim", "Mona")]

        def scanner():
            if len(calls) >= 2:
                stop.set()
            return [Device("Mona's iPhone", "1")]

        tracker = ProfileTracker(changes.append)
        original = config.SCAN_INTERVAL_SECONDS
        config.SCAN_INTERVAL_SECONDS = 0
        try:
            tracker.scan_forever(loader, stop, scanner=scanner)
        finally:
            config.SCAN_INTERVAL_SECONDS = original
        self.assertEqual(changes, ["Mona", "Karim"])

    def test_failed_scan_means_guest_and_keeps_running(self):
        changes, stop = [], threading.Event()
        tracker = ProfileTracker(changes.append)
        tracker.current = "Mona"
        tracker.missed = config.MISSED_SCANS_BEFORE_GUEST - 1

        def broken():
            stop.set()
            raise RuntimeError("Bluetooth off")

        tracker.scan_forever(self.PROFILES, stop, scanner=broken)
        self.assertEqual(changes, ["Guest"])


class LinkTest(unittest.TestCase):
    def test_message_formats(self):
        self.assertEqual(profile_message("Mona"), "PROFILE|Mona")
        self.assertEqual(gesture_message("check", 0.876), "GESTURE|check|0.88")

    def test_real_socket_greets_then_sends(self):
        stop = threading.Event()
        link = TableLink(port=0, greeting=lambda: [profile_message("Karim")])
        threading.Thread(target=link.accept_forever, args=(stop,), daemon=True).start()
        try:
            self.assertFalse(link.send("GESTURE|check|0.90"))  # nobody connected yet: no crash
            with socket.create_connection((config.HOST, link.port), timeout=2) as java:
                reader = java.makefile(encoding="utf-8")
                self.assertEqual(reader.readline().strip(), "PROFILE|Karim")
                deadline = time.time() + 2
                while not link.connected and time.time() < deadline:
                    time.sleep(0.01)
                self.assertTrue(link.send("GESTURE|cross|0.70"))
                self.assertEqual(reader.readline().strip(), "GESTURE|cross|0.70")
        finally:
            stop.set()
            link.close()

    def test_busy_port_gives_a_clear_message(self):
        first = TableLink(port=0)
        try:
            with self.assertRaises(SystemExit) as caught:
                TableLink(port=first.port)
            self.assertIn("busy", str(caught.exception))
        finally:
            first.close()


if __name__ == "__main__":
    unittest.main()
