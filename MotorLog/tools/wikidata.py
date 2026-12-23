"""Normalize Wikidata SPARQL JSON results, retaining manually verified records first."""
import csv
import json
import re
import sys
import urllib.parse
import urllib.request
from pathlib import Path

root = Path(__file__).resolve().parent
query = 'SELECT DISTINCT ?item ?itemLabel ?brandLabel WHERE { ?item wdt:P31 wd:Q3231690; wdt:P1716 ?brand . SERVICE wikibase:label { bd:serviceParam wikibase:language "en". } } LIMIT 10000'
if len(sys.argv) > 1:
    data = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
else:
    url = "https://query.wikidata.org/sparql?format=json&query=" + urllib.parse.quote(query)
    req = urllib.request.Request(url, headers={"User-Agent": "MotorLogCatalog/1.0 (Android school project)"})
    with urllib.request.urlopen(req, timeout=60) as response:
        data = json.load(response)

with (root / "curated.csv").open(encoding="utf-8", newline="") as src:
    curated = list(csv.reader(src))
ids = {r[0] for r in curated}
models = {(r[1].casefold(), r[2].casefold()) for r in curated if not r[3]}
brands = """AITO Acura Aiways Alpina Alpine Audi BMW BYD Baojun Bentley Bestune Bugatti Buick Cadillac Changan Chery Chevrolet Chrysler Citroën Cupra Dacia Daihatsu Datsun Dodge Exeed Ferrari Fiat Ford GMC Geely Haval Honda Hongqi Hummer Hyundai Infiniti Isuzu Jaguar Jeep Jetour Kia LADA Lamborghini Lancia Lexus Lotus Maserati Mazda McLaren Mercedes-Benz Mini Mitsubishi Nissan Omoda Opel Peugeot Polestar Pontiac Porsche Renault SEAT Saab Subaru Suzuki Tesla Toyota UAZ Volkswagen Volvo XPeng Zeekr Škoda""".split()
brands += ["Alfa Romeo", "Aston Martin", "Land Rover", "Rolls-Royce"]
records = []
for r in data["results"]["bindings"]:
    qid = r["item"]["value"].split("/")[-1]
    label, brand = [r[k]["value"].strip() for k in ("itemLabel", "brandLabel")]
    if not re.fullmatch("Q[0-9]+", qid) or qid in ids:
        continue
    for make in brands:
        if not label.casefold().startswith(make.casefold()+" "):
            continue
        if not (brand.casefold().startswith(make.casefold()) or (make=="BMW" and brand=="Q796364")):
            continue
        model = label[len(make):].strip()
        if not model or len(model)>45 or not model.isprintable() or re.search(
            r"[()/]|\bgeneration\b|\bmk\s*\d|\bconcept\b|\bseries of\b|\bprototype\b",model,re.I):
            continue
        records.append((int(qid[1:]),make,model))
        break
if not records:
    raise ValueError("No matching records")
with (root / "vehicles.csv").open("w",encoding="utf-8",newline="") as out:
    writer = csv.writer(out,lineterminator="\n")
    writer.writerows(curated)
    for num,make,model in sorted(records):
        key = make.casefold(),model.casefold()
        qid = "Q"+str(num)
        if key in models or qid in ids:
            continue
        models.add(key)
        ids.add(qid)
        writer.writerow([qid,make,model,"","","",""])
