"""Socket server for the Java table (Lab 2: threads and sockets).

One UTF-8 line per message, fields separated by '|':
    PROFILE|<name>                 customer found by Bluetooth (Mona, Karim, Guest)
    GESTURE|<label>|<score>        swipe_left, swipe_right, check, cross
    HELP|gesture                   a raised hand: call for assistance
    FACE|<name>|<conf>  EXPR|<label>|<conf>  SEEN|person=2;cup=1   Phase 2 detectors
Java -> Python on the same socket: PRIVACY|face=off / PRIVACY|face=on
"""
from __future__ import annotations

import logging
import socket
import threading
from typing import Callable, Optional

from . import config

log = logging.getLogger(__name__)


def profile_message(name: str) -> str:
    return f"PROFILE|{name}"


def gesture_message(label: str, score: float) -> str:
    return f"GESTURE|{label}|{score:.2f}"


def help_message() -> str:
    return "HELP|gesture"


class TableLink:
    """Waits for the Java table to connect and sends it messages. Survives Java restarts."""

    def __init__(self, host: str = config.HOST, port: int = config.PORT,
                 greeting: Callable[[], list[str]] = lambda: [],
                 on_line: Callable[[str], None] = lambda line: None) -> None:
        self.greeting = greeting  # messages sent to every new connection (current profile)
        self.on_line = on_line    # lines from Java (privacy choices)
        self._client: Optional[socket.socket] = None
        self._lock = threading.Lock()
        self._server = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        self._server.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        try:
            self._server.bind((host, port))
        except OSError as error:
            self._server.close()
            raise SystemExit(f"Port {port} is busy. Is another brain.py running? ({error})") from error
        self._server.listen(1)
        self.port = self._server.getsockname()[1]

    @property
    def connected(self) -> bool:
        return self._client is not None

    def accept_forever(self, stop: threading.Event) -> None:
        self._server.settimeout(0.5)
        while not stop.is_set():
            try:
                client, address = self._server.accept()
            except socket.timeout:
                continue
            except OSError:
                return
            with self._lock:
                if self._client:
                    self._client.close()
                self._client = client
            log.info("Java table connected from %s", address)
            threading.Thread(target=self._read, args=(client,), daemon=True).start()
            for line in self.greeting():
                self.send(line)

    def _read(self, client: socket.socket) -> None:
        try:
            for line in client.makefile(encoding="utf-8"):
                self.on_line(line.strip())
        except (OSError, ValueError):
            pass  # the table disconnected

    def send(self, line: str) -> bool:
        with self._lock:
            if self._client is None:
                return False
            try:
                self._client.sendall((line + "\n").encode("utf-8"))
                return True
            except OSError:
                log.info("Java table disconnected")
                self._client.close()
                self._client = None
                return False

    def close(self) -> None:
        with self._lock:
            if self._client:
                self._client.close()
                self._client = None
        self._server.close()
