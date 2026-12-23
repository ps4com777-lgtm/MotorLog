"""Build the separate ODbL database. Python 3.10+, no third-party packages."""
import csv
import hashlib
import io
import re
import sys
import urllib.request
from pathlib import Path

REV = 'ad1d97654d7ac50b393bfeafad3b8b21f5f15657'
URL = f'https://raw.githubusercontent.com/gor3a/vehicle-makes-models/{REV}/data/csv/engines.csv'
SHA = '7a540dd03c2f0a009f88355c7b22997e186b15beb67e4a3258a9b06cf40bd43e'
ASSETS = Path(__file__).resolve().parents[1] / 'app/src/main/assets'

# Explicit period mappings only. Sources listed in CATALOG.md.
phases = {
    ('Ford','Mondeo'): {2000:'Mk III',2003:'Mk III · рестайлинг 1',2005:'Mk III · рестайлинг 2',2010:'Mk IV · рестайлинг'},
    ('Škoda','Octavia'): {2004:'II',2008:'II · рестайлинг',2013:'III',2017:'III · рестайлинг',2019:'IV',2024:'IV · рестайлинг'},
    ('Volkswagen','Golf'): {2012:'VII',2017:'VII · рестайлинг',2019:'VIII',2024:'VIII · рестайлинг'},
    ('Volkswagen','Tiguan'): {2011:'I · рестайлинг',2016:'II',2020:'II · рестайлинг'},
    ('Toyota','Camry'): {2004:'XV30 · рестайлинг',2009:'XV40 · рестайлинг',2014:'XV50 · рестайлинг'},
}
bodies = {'sedan':'Седан','hatchback':'Хэтчбек','wagon':'Универсал','stationwagen':'Универсал',
          'combi':'Универсал','coupe':'Купе','cabriolet':'Кабриолет','convertible':'Кабриолет',
          'liftback':'Лифтбек','pickup':'Пикап','roadster':'Родстер','suv':'Внедорожник'}
fuels = {'gasoline':'Бензин','petrol':'Бензин','diesel':'Дизель','electric':'Электричество',
         'mild hybrid':'Мягкий гибрид','hybrid gasoline':'Гибрид · бензин','hybrid':'Гибрид',
         'plug-in hybrid':'Подключаемый гибрид','mild hybrid diesel':'Мягкий гибрид · дизель',
         'natural gas':'Метан','lpg':'Газ','ethanol':'Этанол','regular gasoline':'Бензин',
         'liquefied petroleum gas (lpg)':'Газ'}
drives = {'Front Wheel Drive':'Передний','Rear Wheel Drive':'Задний','All Wheel Drive':'Полный'}

def normalize(row):
    make, model, gen, first, last, body, motor, fuel, box, drive = (
        ' '.join(row[k].split()) for k in ('make','model','generation','gen_year_start',
        'gen_year_end','body_type','engine_label','fuel_type','transmission','drivetrain'))
    if not all((make, model, gen, motor, first)) or not 1886 <= int(first) <= 2026:
        return
    if last and not int(first) <= int(last) <= 2100:
        return
    if make == 'Škoda':
        model = model.removeprefix('SKODA ')
        gen = gen.removeprefix('SKODA ')
        if model == 'Octavia Combi':
            model = 'Octavia'
    if make == 'Lada':
        make = 'LADA'
    body = bodies.get(body.lower()) or next((v for k,v in bodies.items() if re.search(r'\b'+k+r'\b',gen,re.I)), '')
    phase = phases.get((make,model),{}).get(int(first))
    if phase:
        if model == 'Golf':
            body = re.sub(r'Golf (\d) Doors .*',r'Хэтчбек · \1 дв.',gen) if 'Doors' in gen else body
        if model == 'Octavia' and not body:
            body = 'Лифтбек'
        gen = phase
    else:
        gen = re.sub(r'\s*\(\d{4}\)$','',gen)
        if gen.startswith(model+' '):
            gen = gen[len(model)+1:]
        if gen == model or gen.lower() in bodies:
            gen = ''
    period = first + ('–'+last if last and last != first else '' if last else ' · начало выпуска')
    gen = ' · '.join(filter(None,[gen,period]))
    if box:
        box = re.sub(r'^(\d+)[ -]speed (manual|automatic)\b',
                     lambda m: ('МКПП' if m[2].lower()=='manual' else 'АКПП')+' · '+m[1]+' ст.',box,flags=re.I)
        if box.upper()=='CVT':
            box='Вариатор'
        if len(box)>100:
            box=''
    motor = re.sub(r'\b(?:\d{1,2}(?:AT|MT|DCT)|CVT|FWD|RWD|AWD|4WD)\b','',motor) if box and drive else motor
    motor = ' '.join(motor.replace(' HP)',' л.с.)').split())
    if not motor:
        return
    values = (make,model,gen,first,body,motor,fuels.get(fuel.lower(),fuel),box,drives.get(drive,''),last)
    assert all(len(s)<=100 and s.isprintable() for s in values), values
    return values

def build(raw):
    if hashlib.sha256(raw).hexdigest()!=SHA:
        raise ValueError('Unexpected source checksum')
    data = {}
    for row in csv.DictReader(io.StringIO(raw.decode('utf-8-sig'))):
        values = normalize(row)
        if values:
            data.setdefault(tuple(v.casefold() for v in values), values)
    lines = []
    for key in sorted(data):
        uid = 'vmm-' + hashlib.sha256('\t'.join(key).encode()).hexdigest()[:24]
        lines.append('\t'.join((uid,*data[key])))
    return '\n'.join(lines)+'\n'

if __name__ == '__main__':
    raw = Path(sys.argv[1]).read_bytes() if len(sys.argv)>1 else urllib.request.urlopen(URL,timeout=60).read()
    output = build(raw)
    (ASSETS/'variants.tsv').write_bytes(output.encode())
    rows = [r.split('\t')[1:] for r in output.splitlines()]
    base = [r.split('\t')[1:] for r in (ASSETS/'vehicles.tsv').read_text('utf8').splitlines()]
    for group in (rows,rows+base):
        print('makes, models, periods:', *(len({tuple(x.casefold() for x in r[:i]) for r in group if r[i-1]}) for i in (1,2,3)))
    print('variants, with gearbox, engine labels, restyling periods:',len(rows),sum(bool(r[7]) for r in rows),
          len({r[5] for r in rows}),len({tuple(r[:3]) for r in rows if 'рестайлинг' in r[2]}))
