"""Read only TIDE timing markers from a live adb connection or a saved log."""
import argparse
import re
import subprocess
from datetime import datetime
from statistics import median


class Timings:
    def __init__(self):
        self.pending = False
        self.author = None
        self.times = []

    def handle(self, line):
        if "TideCheck" not in line and "TidePerf" not in line:
            return
        stamp = re.search(r"\b\d\d:\d\d:\d\d\.\d{3}", line)
        if not stamp:
            return
        now = datetime.strptime(stamp[0], "%H:%M:%S.%f")
        if "returnTarget=requested" in line:
            self.pending = True
            return "APP requested"
        if "resumeRoute=AUTHOR sent=true" in line:
            self.author = now
        if "redirectConfirmed=AUTHOR" in line and self.author is not None:
            elapsed = (now - self.author).total_seconds() % 86400
            self.author = None
            return f"AUTHOR {round(elapsed * 1000)} ms"
        if any(event in line for event in ("returnTarget=blocked", "returnTarget=failed",
                                            "redirectTimeout=", "waitForUser=", "paused=true rescan=true")):
            self.pending = False
            self.author = None
            return "CHECK " + stamp[0] + " (pause, cancellation or blocked recovery)"
        if "version=" in line:
            self.pending = False
            self.author = None
        hit = re.search(r"resume=(VIDEO|IMAGE|LIST) totalMs=(\d+) afterConfirmMs=(\d+) scans=(\d+) scanMs=(\d+)", line)
        if hit:
            source = "APP" if self.pending else "LOCAL"
            self.pending = False
            if source == "APP" and hit[1] != "LIST":
                self.times.append(int(hit[2]))
            return f"{stamp[0]} {source} {hit[0]}"

    def report(self):
        if self.times:
            ordered = sorted(self.times)
            print(f"APP details n={len(ordered)} medianMs={median(ordered)} maxMs={max(ordered)}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial", default="833605e")
    parser.add_argument("--log")
    args = parser.parse_args()
    proc = None
    if args.log:
        lines = open(args.log, encoding="utf-8-sig")
    else:
        cmd = [args.adb, "-s", args.serial, "logcat", "-T", "1", "-v", "threadtime", "-s", "TideCheck:I", "TidePerf:I"]
        proc = subprocess.Popen(cmd, stdout=subprocess.PIPE, encoding="utf-8", errors="replace")
        lines = proc.stdout
    stats = Timings()
    try:
        for line in lines:
            message = stats.handle(line)
            if message:
                print(message, flush=True)
    except KeyboardInterrupt:
        pass
    finally:
        lines.close()
        if proc:
            if proc.poll() is None:
                proc.terminate()
            proc.wait()
        stats.report()


if __name__ == "__main__":
    main()
