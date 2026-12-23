"""Build the offline catalogue from normalized, reviewed records."""
import csv
import sys
import unicodedata
from pathlib import Path

root = Path(__file__).resolve().parents[1]
src = Path(sys.argv[1]) if len(sys.argv)>1 else root / "tools/vehicles.csv"
rows, ids, specs = [], set(), set()
with src.open(encoding="utf-8-sig", newline="") as f:
    reader = csv.reader(f)
    if next(reader) != "id make model generation year body engine".split():
        raise ValueError("Invalid column names")
    for line, row in enumerate(reader, 2):
        fields = [unicodedata.normalize("NFC", x.strip()) for x in row]
        if len(fields)!=7 or not all(fields[:3]) or any(len(x)>100 or not x.isprintable() for x in fields):
            raise ValueError(f"Invalid fields on line {line}")
        key, *spec = [x.casefold() for x in fields]
        if key in ids or tuple(spec) in specs:
            raise ValueError(f"Duplicate on line {line}")
        if fields[4] and not 1886 <= int(fields[4]) <= 2100:
            raise ValueError(f"Invalid year on line {line}")
        ids.add(key)
        specs.add(tuple(spec))
        rows.append(fields)
if not rows:
    raise ValueError("Empty catalog")
for i, label in enumerate(["makes", "models", "generations", "engines"]):
    print(label, len({r[:i+1] if i<3 else r[:3]+r[5:] for r in specs if r[i if i<3 else 5]}))
out = root / "app/src/main/assets/vehicles.tsv"
out.write_text("".join("\t".join(r)+"\n" for r in sorted(rows)), encoding="utf-8", newline="\n")
