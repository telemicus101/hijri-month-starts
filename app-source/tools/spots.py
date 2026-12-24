"""Makes app/src/main/assets/spots.tsv, the places that stand for each country and region.

    pip install geonamescache
    python3 tools/spots.py app/src/main/assets/cities.tsv ne_50m_land.json app/src/main/assets/spots.tsv

ne_50m_land.json is Natural Earth's land at 1:50 million (naturalearthdata.com, public domain).

At one latitude the crescent is always easier to see further west, because the Moon has had longer to
move away from the Sun. So the westernmost city of every band of latitude is enough to tell whether it
can be seen anywhere in a region. Each line has a key and then its places, west to east by the
calendar: the Pacific islands that keep the date of Asia have longitudes above 180.

The line GRID_AMERICAS is different. It covers mainland America, lived in or not, for the Global Hijri
Calendar. It has the western shore at every degree of latitude, and points inland because that
calendar also asks where the Sun sets just before midnight UTC.
"""
import datetime
import json
import pathlib
import sys
import zoneinfo

import geonamescache

BAND = 2.5
FARTHEST = 60  # Few sightings from beyond this were available to test the models.

MIDDLE_EAST = "SA YE OM AE QA BH KW IQ SY JO LB PS IL TR IR EG CY".split()
SOUTH_ASIA = "PK IN BD LK NP BT MV AF KZ KG TJ TM UZ".split()
REGIONS = {
    "MIDDLE_EAST": lambda code, continent: code in MIDDLE_EAST,
    "AFRICA": lambda code, continent: continent == "AF",
    "EUROPE": lambda code, continent: continent == "EU",
    "SOUTH_ASIA": lambda code, continent: code in SOUTH_ASIA,
    "EAST_ASIA": lambda code, continent: continent in ("AS", "OC") and code not in MIDDLE_EAST + SOUTH_ASIA,
    "AMERICAS": lambda code, continent: continent in ("NA", "SA"),
    "WORLD": lambda code, continent: True,
}

source, land, target = map(pathlib.Path, sys.argv[1:])
countries = geonamescache.GeonamesCache().get_countries()
zones, *lines = source.read_text().splitlines()
zones = zones.split("\t")
cities = []
for line in lines:
    name, code, latitude, longitude, zone = line.split("\t")[:5]
    latitude, longitude = float(latitude), float(longitude)
    noon = datetime.datetime(2027, 1, 1, 12, tzinfo=zoneinfo.ZoneInfo(zones[int(zone)]))
    if longitude < 0 and noon.utcoffset() > datetime.timedelta(hours=6):
        longitude += 360
    cities.append((code, countries.get(code, {}).get("continentcode"), latitude, longitude))


def western_edge(places):
    bands = {}
    for latitude, longitude in places:
        band = round(latitude / BAND)
        if band not in bands or longitude < bands[band][1]:
            bands[band] = (latitude, longitude)
    near = [place for place in bands.values() if abs(place[0]) <= FARTHEST]
    if near:
        return near
    # Greenland and the like: the sky at the limit stands for the places beyond it.
    return [(FARTHEST if place[0] > 0 else -FARTHEST, place[1]) for place in bands.values()][:1]


groups = {code: [city[2:] for city in cities if city[0] == code] for code in sorted({city[0] for city in cities})}
groups |= {key: [city[2:] for city in cities if belongs(*city[:2])] for key, belongs in REGIONS.items()}
rows = {key: western_edge(places) for key, places in groups.items()}


def mainland_america():
    outlines = [
        ring[0]
        for feature in json.loads(land.read_text())["features"]
        for ring in (
            [feature["geometry"]["coordinates"]]
            if feature["geometry"]["type"] == "Polygon"
            else feature["geometry"]["coordinates"]
        )
    ]
    # The longest outline that reaches from Alaska to Brazil.
    shore = max((o for o in outlines if -170 < min(p[0] for p in o) < -160), key=len)
    places = []
    for tenth in range(-539, 720, 5):
        latitude = tenth / 10
        crossings = sorted(
            a[0] + (latitude - a[1]) * (b[0] - a[0]) / (b[1] - a[1])
            for a, b in zip(shore, shore[1:])
            if (a[1] > latitude) != (b[1] > latitude)
        )
        if not crossings:
            continue
        if tenth % 10 == 1:
            places.append((latitude, crossings[0] + 0.01))
        if tenth % 25 == 1:
            for longitude in range(-165, -30, 5):
                if sum(c < longitude for c in crossings) % 2:
                    places.append((latitude, longitude))
    return places


rows["GRID_AMERICAS"] = mainland_america()
target.write_text("".join(
    "\t".join([key] + [f"{latitude:g} {longitude:.2f}" for latitude, longitude in sorted(places, key=lambda p: p[1])]) + "\n"
    for key, places in rows.items()
))
print(len(rows), {key: len(rows[key]) for key in [*REGIONS, "GRID_AMERICAS", "SA", "GB", "RU"]}, target.stat().st_size)
