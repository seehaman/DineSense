"""Raised hand = call a waiter; eating must never count."""
import unittest
from types import SimpleNamespace as NS

from brain import config
from brain.help import RaisedHand, hand_raised
from brain.link import help_message


def pose(nose_y=0.30, left_wrist_y=0.70, right_wrist_y=0.70, visible=1.0):
    """Fake MediaPipe pose: shoulders at y=0.45, 0.2 apart (shoulder width 0.2)."""
    lm = [NS(x=0.5, y=0.9, visibility=visible) for _ in range(33)]
    lm[0] = NS(x=0.5, y=nose_y, visibility=visible)
    lm[config.LEFT_SHOULDER] = NS(x=0.6, y=0.45, visibility=visible)
    lm[config.RIGHT_SHOULDER] = NS(x=0.4, y=0.45, visibility=visible)
    lm[config.LEFT_WRIST] = NS(x=0.65, y=left_wrist_y, visibility=visible)
    lm[config.RIGHT_WRIST] = NS(x=0.35, y=right_wrist_y, visibility=visible)
    return NS(pose_landmarks=NS(landmark=lm))


class Clock:
    def __init__(self):
        self.now = 0.0

    def __call__(self):
        return self.now


class HandRaisedTest(unittest.TestCase):
    def test_hand_above_the_head_is_raised(self):
        self.assertTrue(hand_raised(pose(right_wrist_y=0.10)))  # nose 0.30 - 0.6 * 0.2 = 0.18
        self.assertTrue(hand_raised(pose(left_wrist_y=0.10)))

    def test_eating_and_touching_the_face_are_not(self):
        self.assertFalse(hand_raised(pose(right_wrist_y=0.33)))  # at the mouth
        self.assertFalse(hand_raised(pose(right_wrist_y=0.28)))  # at the nose / eyes
        self.assertFalse(hand_raised(pose(right_wrist_y=0.20)))  # forehead, still below the threshold

    def test_no_person_is_unknown(self):
        self.assertIsNone(hand_raised(NS(pose_landmarks=None)))
        self.assertIsNone(hand_raised(pose(visible=0.1)))


class RaisedHandTest(unittest.TestCase):
    def run_frames(self, detector, clock, raised, seconds, fps=30):
        fired = 0
        for _ in range(int(seconds * fps)):
            clock.now += 1 / fps
            fired += detector.update(raised)
        return fired

    def test_fires_once_after_one_second(self):
        clock = Clock()
        d = RaisedHand(clock)
        self.assertEqual(self.run_frames(d, clock, True, 0.8), 0)
        self.assertEqual(self.run_frames(d, clock, True, 0.4), 1)
        self.assertEqual(self.run_frames(d, clock, True, 3.0), 0, "keeping the hand up does not call again")

    def test_quick_waves_do_not_fire(self):
        clock = Clock()
        d = RaisedHand(clock)
        for _ in range(10):
            self.assertEqual(self.run_frames(d, clock, True, 0.5) + self.run_frames(d, clock, False, 0.3), 0)

    def test_lost_frames_do_not_reset(self):
        clock = Clock()
        d = RaisedHand(clock)
        self.run_frames(d, clock, True, 0.6)
        self.run_frames(d, clock, None, 0.2)
        self.assertEqual(self.run_frames(d, clock, True, 0.5), 1)

    def test_cooldown_then_again(self):
        clock = Clock()
        d = RaisedHand(clock)
        self.assertEqual(self.run_frames(d, clock, True, 1.2), 1)
        self.run_frames(d, clock, False, 2)
        self.assertEqual(self.run_frames(d, clock, True, 1.2), 0, "within the 10 s cooldown")
        self.run_frames(d, clock, False, config.RAISE_COOLDOWN_SECONDS)
        self.assertEqual(self.run_frames(d, clock, True, 1.2), 1)

    def test_message(self):
        self.assertEqual(help_message(), "HELP|gesture")


if __name__ == "__main__":
    unittest.main()
