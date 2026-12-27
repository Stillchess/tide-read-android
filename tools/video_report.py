"""Summarize a TideVideo-only logcat export. Never include raw accessibility labels."""
import re
import sys
from collections import defaultdict
from pathlib import Path


def parse(lines):
    runs = {}
    run = None
    item = None
    for line in lines:
        fields = dict(re.findall(r"(\w+)=([A-Za-z0-9]+)", line))
        if "run" in fields:
            run = fields["run"]
            item = None
        if run is None:
            continue
        if "start" in fields:
            item = None
            if fields["item"] == "0" or fields["resumed"] == "true":
                continue
            key = run, fields["origin"], fields["item"]
            item = runs.setdefault(key, set())
            if fields["cover"].isdigit():
                item.add("cover")
        if item is None:
            continue
        if "sample" in fields:
            item.add("sample")
            if fields["total"].isdigit():
                item.add("total")
            for name in ("clock", "range", "hints"):
                if fields[name] == "true":
                    item.add(name)
            if int(fields["bars"]) > 0:
                item.add("bar")
        if "end" in fields:
            item = None
    return runs


def summary(runs):
    groups = defaultdict(list)
    for (_, origin, _), item in runs.items():
        if "sample" in item:
            groups[origin].append(item)
    for origin, items in sorted(groups.items()):
        metrics = ["cover", "total", "clock", "range", "bar", "hints"]
        counts = {name: sum(name in s for s in items) for name in metrics}
        recognized = sum(bool(s & {"cover", "total"}) for s in items)
        print(origin, "samples", len(items), counts, "duration", recognized,
              "unresolved", len(items) - recognized, "coverage", f"{recognized/len(items):.1%}")


if __name__ == "__main__":
    summary(parse(Path(sys.argv[1]).read_text(encoding="utf-8-sig").splitlines()))
