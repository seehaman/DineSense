"""Who is at the table: Bluetooth scan with bleak (Lab 3) matched against profiles.csv."""
from __future__ import annotations

import asyncio
import csv
import logging
import threading
from dataclasses import dataclass
from pathlib import Path
from typing import Callable, Iterable, Optional

from . import config

log = logging.getLogger(__name__)


@dataclass(frozen=True)
class Profile:
    name: str
    device: str  # part of the phone's Bluetooth name, or its address; empty for Guest


@dataclass(frozen=True)
class Device:
    name: str
    address: str


def load_profiles(file: Path = config.PROFILES_FILE) -> list[Profile]:
    with open(file, encoding="utf-8", newline="") as f:
        return [Profile(row["name"].strip(), row["device"].strip()) for row in csv.DictReader(f)]


def match_profile(devices: Iterable[Device], profiles: Iterable[Profile]) -> str:
    """First profile whose device text is in a nearby device's name, or equals its address."""
    devices = list(devices)
    for profile in profiles:
        key = profile.device.lower()
        if not key:
            continue
        for device in devices:
            if key == device.address.lower() or key in device.name.lower():
                return profile.name
    return config.GUEST


async def _discover(seconds: float) -> list[Device]:
    from bleak import BleakScanner

    found = await BleakScanner.discover(timeout=seconds)
    return [Device(d.name or "", d.address or "") for d in found]


def scan_devices(seconds: float = config.SCAN_SECONDS) -> list[Device]:
    return asyncio.run(_discover(seconds))


class ProfileTracker:
    """Smooths scans: a customer is only dropped to Guest after several missed scans in a row."""

    def __init__(self, on_change: Callable[[str], None]) -> None:
        self.current = config.GUEST
        self.missed = 0
        self.on_change = on_change
        self._lock = threading.Lock()

    def apply_scan(self, found: str) -> None:
        with self._lock:
            if found == config.GUEST and self.current != config.GUEST:
                self.missed += 1
                if self.missed < config.MISSED_SCANS_BEFORE_GUEST:
                    return
            self.missed = 0
            if found == self.current:
                return
            self.current = found
        self.on_change(found)

    def scan_forever(self, profiles: list[Profile] | Callable[[], list[Profile]], stop: threading.Event,
                     scanner: Callable[[], list[Device]] = scan_devices) -> None:
        """profiles may be a loader: then profiles.csv is re-read every scan, so staff edits apply at once."""
        while not stop.is_set():
            try:
                current = profiles() if callable(profiles) else profiles
                self.apply_scan(match_profile(scanner(), current))
            except Exception as error:  # Bluetooth off or not permitted: keep running as Guest
                log.warning("Bluetooth scan failed: %s", error)
                self.apply_scan(config.GUEST)
            stop.wait(config.SCAN_INTERVAL_SECONDS)


def print_nearby(seconds: float = config.SCAN_SECONDS) -> None:
    """Helper: list nearby devices so you can copy your phone's name into profiles.csv."""
    for device in sorted(scan_devices(seconds), key=lambda d: d.name):
        print(f"{device.name or '(no name)':30} {device.address}")


if __name__ == "__main__":
    print_nearby()
