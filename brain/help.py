"""Raised hand = call for assistance (MediaPipe pose, Lab 3).

A wrist counts as raised only when it is clearly above the head: higher than the nose by more than
RAISE_MARGIN shoulder widths. Eating, drinking and touching the face keep the hand at or below the
nose, so they never count. The hand must stay up for RAISE_HOLD_SECONDS, and after a call the
detector waits RAISE_COOLDOWN_SECONDS before it can fire again.
"""
from __future__ import annotations

import math
from typing import Callable, Optional

from . import config

NOSE = 0


def hand_raised(results) -> Optional[bool]:
    """True/False from MediaPipe Holistic results; None when the head or shoulders are not visible."""
    if not results or not results.pose_landmarks:
        return None
    lm = results.pose_landmarks.landmark
    nose, left, right = lm[NOSE], lm[config.LEFT_SHOULDER], lm[config.RIGHT_SHOULDER]
    if min(nose.visibility, left.visibility, right.visibility) < config.MIN_VISIBILITY:
        return None
    width = math.hypot(left.x - right.x, left.y - right.y)
    if width <= 1e-6:
        return None
    top = nose.y - config.RAISE_MARGIN * width  # image y grows downwards
    for wrist_id in (config.LEFT_WRIST, config.RIGHT_WRIST):
        wrist = lm[wrist_id]
        if wrist.visibility >= config.MIN_VISIBILITY and wrist.y < top:
            return True
    return False


class RaisedHand:
    """Fires once when a hand has stayed raised long enough; lost frames do not reset it."""

    def __init__(self, clock: Callable[[], float]) -> None:
        self.clock = clock
        self.since: Optional[float] = None
        self.last_call = -math.inf

    def update(self, raised: Optional[bool]) -> bool:
        if raised is None:
            return False
        now = self.clock()
        if not raised:
            self.since = None
            return False
        if self.since is None:
            self.since = now
        if now - self.since >= config.RAISE_HOLD_SECONDS and now - self.last_call >= config.RAISE_COOLDOWN_SECONDS:
            self.last_call = now
            self.since = None
            return True
        return False
