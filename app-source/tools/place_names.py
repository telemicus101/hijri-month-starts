"""Makes app/src/main/assets/place-names-ar.tsv and place-names-ur.tsv: what cities are called in Arabic and Urdu.

The names are from Natural Earth's populated places (public domain, ne_10m_populated_places.dbf). Bigger cities that it
does not have get theirs from GeoNames (CC BY 4.0, as packaged in geonamescache), if it is clear which one is right.
place_names_by_hand.tsv has the usual names where the lists have none, an older one or a wrong one.
The first two columns are the name and country in cities.tsv.

    python3 tools/place_names.py ne_10m_populated_places app/src/main/assets
"""
import difflib
import os
import re
import sys
import unicodedata

import geonamescache
import shapefile

ARAB = set("SA EG MA DZ TN LY SD SO DJ MR SY LB JO PS IQ KW BH QA AE OM YE KM TD".split())
ARABIC = re.compile(r"^[\u0621-\u063a\u0641-\u064a \-]+$")
# Letters that Urdu has and Arabic, Persian and the other languages of the list have not.
URDU = re.compile(r"[ٹڈڑےں]")
URDU_ONLY = re.compile(r"^[\u0621-\u063a\u0641-\u064a\u0679\u067e\u0686\u0688\u0691\u0698\u06a9\u06af\u06ba\u06be\u06c1-\u06c3\u06cc\u06d2\u06d3 \-]+$")
NOT_URDU = re.compile(r"[يكىةه]")
# How Arabic consonants are usually written in English, to find out whether two names can be the same.
SOUNDS = dict(zip("بتثجحخدذرزسشصضطظعغفقكلمنهوية", "b t t j h k d d r z s s s d t z - g f k k l m n h w y -".split()))
SAME = str.maketrans("qcgvpx", "kkjfbk")


def tidy(name):
    name = re.sub(r"^(بلدية|دائرة) | (ضلع|شہر)$", "", name.strip())
    return re.sub(r"\s*[(،,].*", "", name.replace("\u200e", "").replace("\u200f", "").replace("\xa0", " ")).strip()


def sound(name):
    plain = "".join(letter for letter in unicodedata.normalize("NFD", name.lower()) if "a" <= letter <= "z")
    return re.sub(r"[aeiouhwy]", "", plain.translate(SAME))


def sounds_like(local, name):
    letters = "".join(SOUNDS.get(letter, "") for letter in re.sub(r"\bال", "", local)).replace("-", "")
    name = re.sub(r"^(a[a-z]|el)[ -]", "", "".join(c for c in unicodedata.normalize("NFD", name.lower()) if not unicodedata.combining(c)))
    return difflib.SequenceMatcher(None, sound(letters), sound(name)).ratio() > 0.5


natural = {}
with shapefile.Reader(sys.argv[1], encoding="utf-8") as places:
    for record in places.iterRecords():
        natural.setdefault(int(record["GEONAMESID"] or 0), record)

cities = sorted(geonamescache.GeonamesCache(min_city_population=15000).get_cities().values(), key=lambda city: -city["population"])


def arabic(city, record):
    name = tidy(record["NAME_AR"]) if record else ""
    if name:
        return name
    names = [name for name in city["alternatenames"] if ARABIC.match(name) and sounds_like(name, city["name"])]
    return tidy(names[0]) if len(names) == 1 or names and city["countrycode"] in ARAB else ""


def urdu(city, record):
    name = tidy(record["NAME_UR"]) if record else ""
    if name:
        return name
    names = [name for name in city["alternatenames"] if URDU_ONLY.match(name) and not NOT_URDU.search(name)]
    if city["countrycode"] == "PK" and names:
        return names[0]
    names = [name for name in names if URDU.search(name)]
    if len(names) == 1:
        return names[0]
    # Urdu writes the names of Arab cities as Arabic does, with its own form of some letters.
    return arabic(city, record).translate(str.maketrans("يىكهةأإ", "ییکہہاا")) if city["countrycode"] in ARAB else ""


by_hand = {}
with open(os.path.join(os.path.dirname(__file__), "place_names_by_hand.tsv"), encoding="utf-8") as file:
    for name, country, *local in (line.rstrip("\n").split("\t") for line in file):
        by_hand[name, country] = local

for column, (language, name_of) in enumerate((("ar", arabic), ("ur", urdu))):
    names = {}
    for city in cities:
        key = (city["name"], city["countrycode"])
        name = by_hand[key][column] if key in by_hand else name_of(city, natural.get(city["geonameid"]))
        # Of two cities with one name in one country, the list can't tell which is meant.
        if name and not re.search("[A-Za-z]", name) and key not in names:
            names[key] = name
    with open(f"{sys.argv[2]}/place-names-{language}.tsv", "w", encoding="utf-8") as file:
        for (name, country), local in sorted(names.items()):
            file.write(f"{name}\t{country}\t{local}\n")
    print(language, len(names))
