"""Python half of the end-to-end test: the real brain socket and profile tracker, driven from stdin.

stdin commands:  profile <name>   |   gesture <label> <score>   |   quit
"""
import sys
import threading

from brain.context import ProfileTracker
from brain.link import TableLink, gesture_message, profile_message


def main() -> None:
    port = int(sys.argv[1])
    stop = threading.Event()
    link = TableLink(port=port, greeting=lambda: [profile_message(tracker.current)])
    tracker = ProfileTracker(on_change=lambda name: link.send(profile_message(name)))
    threading.Thread(target=link.accept_forever, args=(stop,), daemon=True).start()
    print("ready", flush=True)
    for line in sys.stdin:
        parts = line.split()
        if not parts or parts[0] == "quit":
            break
        if parts[0] == "profile":
            tracker.apply_scan(parts[1])
        elif parts[0] == "gesture":
            link.send(gesture_message(parts[1], float(parts[2])))
        print("done " + line.strip(), flush=True)
    stop.set()
    link.close()


if __name__ == "__main__":
    main()
