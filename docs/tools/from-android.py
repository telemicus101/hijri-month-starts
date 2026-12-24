#!/usr/bin/env python3
"""Makes js/strings.js, js/icons.js and the files in data/ and fonts/ from the Android app's source, so that both
apps keep the same words, pictures, cities and coasts. Usage: tools/from-android.py PATH/TO/ANDROID/PROJECT

Words that only fit the web are in js/web-strings.js, which wins. Change those by hand.
"""
import json
import re
import shutil
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent.parent
MAIN = Path(sys.argv[1]) / 'app/src/main'
A = '{http://schemas.android.com/apk/res/android}'


def words(element):
    """The text of a string, with <b> kept, as Android would show it."""
    text = (element.text or '') + ''.join(f'<b>{b.text}</b>{b.tail or ""}' for b in element)
    text = text.replace("\\'", "'").replace('\\"', '"').replace('\\n', '\n')
    text = re.sub(r'\\u([0-9a-fA-F]{4})', lambda m: chr(int(m[1], 16)), text)
    # The web app also runs on computers.
    return re.sub(r"\b([Tt])his phone\b", r'\1his device', text)


def strings():
    root = ET.parse(MAIN / 'res/values/strings.xml').getroot()
    found = {}
    for element in root:
        name = element.get('name')
        if element.tag == 'string':
            found[name] = words(element)
        elif element.tag == 'string-array':
            found[name] = [words(item) for item in element]
        elif element.tag == 'plurals':
            found[name] = {item.get('quantity'): words(item) for item in element}
    return '// Made by tools/from-android.py. Do not edit.\nexport default ' + json.dumps(found, ensure_ascii=False, indent=1) + ';\n'


def icons():
    found = {}
    for file in sorted((MAIN / 'res/drawable').glob('ic_*.xml')):
        root = ET.parse(file).getroot()
        if root.tag != 'vector' or 'launcher' in file.name:
            continue

        def ink(value):
            # White is the colour that Android tints, except in the pictures of events, which have their own.
            if value is None:
                return 'none'
            if value.startswith('@color/'):
                return f"var(--{value[7:].replace('_', '-')})"
            return value if 'event' in file.name else 'currentColor'

        body = ''
        for path in root.iter('path'):
            body += f'<path d="{path.get(A + "pathData")}" fill="{ink(path.get(A + "fillColor"))}"'
            if path.get(A + 'fillType') == 'evenOdd':
                body += ' fill-rule="evenodd"'
            if path.get(A + 'strokeColor'):
                body += f' stroke="{ink(path.get(A + "strokeColor"))}" stroke-width="{path.get(A + "strokeWidth")}"'
                body += ' stroke-linecap="round" stroke-linejoin="round"'
            body += '/>'
        assert body and root.get(A + 'viewportWidth') == '24', file
        found[file.stem[3:]] = body
    return '// Made by tools/from-android.py. Do not edit.\nexport default ' + json.dumps(found, indent=1) + ';\n'


def cities():
    lines = (MAIN / 'assets/cities.tsv').read_text().strip('\n').split('\n')
    return {'zones': lines[0].split('\t'), 'cities': lines[1:]}


def spots():
    lines = (MAIN / 'assets/spots.tsv').read_text().splitlines()
    return {line.split('\t')[0]: [[float(x) for x in spot.split()] for spot in line.split('\t')[1:]] for line in lines}


def world():
    """Coasts and borders, as steps of a hundredth of a degree east and north from point to point."""
    data = iter((MAIN / 'assets/world.bin').read_bytes())

    def number():
        value = shift = 0
        for byte in data:
            value |= (byte & 127) << shift
            if byte < 128:
                return value
            shift += 7

    def signed():
        value = number()
        return (value >> 1) ^ -(value & 1)

    def lines():
        return [[signed() for _ in range(2 * number())] for _ in range(number())]

    return {detail: {'coasts': lines(), 'borders': lines()} for detail in ('rough', 'fine')}


(HERE / 'js/strings.js').write_text(strings())
(HERE / 'js/icons.js').write_text(icons())
for name, make in (('cities', cities), ('spots', spots), ('world', world)):
    (HERE / f'data/{name}.json').write_text(json.dumps(make(), ensure_ascii=False, separators=(',', ':')))
shutil.copy(MAIN / 'assets/month-starts.json', HERE / 'data')
shutil.copy(MAIN / 'assets/amiri-font-licence.txt', HERE / 'fonts')
shutil.copy(MAIN / 'res/font/amiri.ttf', HERE / 'fonts')
