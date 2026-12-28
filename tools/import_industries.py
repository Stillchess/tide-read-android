"""Rebuild the local industry index. Python 3 + PyMuPDF 1.27.2.2."""
import collections
import hashlib
from pathlib import Path
import re
import sys
import fitz

SOURCE = "https://www.stats.gov.cn/sj/tjbz/gmjjhyfl/202501/P020250116506795831658.pdf"
SHA256 = "edc8f135ef8242cc634e05a0d29331c00342cf58211776e57d4a838be9618c05"
TARGET = Path(__file__).resolve().parents[1] / "app/src/main/resources/tide/industries.tsv"


def extract(doc):
    rows = {}
    current = []
    # Table 1, pages 4–86. The first page includes a caption. Codes and
    # names have separate columns and some rows share a name across levels.
    for i in range(9, 92):
        groups = {}
        for x, y, _, _, word, *_ in doc[i].get_text("words"):
            if x >= 352 or y < (135 if i == 9 else 96) or y > 775:
                continue
            line = next((k for k in groups if abs(k - y) < 4), y)
            groups.setdefault(line, []).append((x, word))
        for line in sorted(groups):
            words = sorted(groups[line])
            codes = [
                value for x, value in words
                if x < 185 and re.fullmatch(r"[A-T]|[0-9]{2,4}", value)
            ]
            name = "".join(value for x, value in words if x >= 185)
            if codes:
                current = codes
                for code in codes:
                    if code in rows:
                        raise ValueError(f"Repeated code {code}")
                    rows[code] = ""
            for code in current:
                rows[code] += name
    return rows


def main(pdf_path):
    data = Path(pdf_path).read_bytes()
    if hashlib.sha256(data).hexdigest() != SHA256:
        raise ValueError(f"Review new PDF layout before importing. Expected {SOURCE}")
    with fitz.open(stream=data, filetype="pdf") as doc:
        rows = extract(doc)
    if collections.Counter(map(len, rows)) != {1: 20, 2: 97, 3: 473, 4: 1382}:
        raise ValueError("Unexpected totals compared to appendix A")
    path = {}
    result = []
    for code, name in rows.items():
        level = len(code)
        parent = path.get(level - 1, "-")
        if not name or (level > 2 and parent != code[:-1]):
            raise ValueError(code)
        path[level] = code
        result.append(f"{code}\t{parent}\t{name}\n")
    TARGET.parent.mkdir(parents=True, exist_ok=True)
    TARGET.write_bytes("".join(result).encode("utf-8"))
    print(f"Validated {len(result)} entries")


if __name__ == "__main__":
    main(sys.argv[1])
