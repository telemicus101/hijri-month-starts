"""Adds the height above the sea to every city in app/src/main/assets/cities.tsv, after tools/cities.py has made it.

Uses the Terrain Tiles on AWS (registry.opendata.aws/terrain-tiles) at zoom 8, about 600 m to a pixel at the equator.
The sea floor is left out: of the nine pixels at a city, the middle height of those above the sea counts, if there are any.

    python3 tools/heights.py app/src/main/assets/cities.tsv      Needs Pillow, and downloads about 4,500 tiles.
"""
import collections, concurrent.futures, io, math, statistics, sys, time, urllib.request
from PIL import Image

ZOOM = 8
PIXELS = 256 * 2 ** ZOOM
path = sys.argv[1]
zones, *cities = open(path, encoding="utf8").read().splitlines()
cities = [line.split("\t") for line in cities]
if cities[0][5:] and cities[0][5].lstrip("-").isdigit():
    sys.exit("The heights are there already")

tiles = collections.defaultdict(list)
for city in cities:
    latitude, longitude = math.radians(float(city[2])), float(city[3])
    x = int((longitude + 180) / 360 * PIXELS)
    y = int((1 - math.asinh(math.tan(latitude)) / math.pi) / 2 * PIXELS)
    tiles[x // 256, y // 256].append((city, x % 256, y % 256))


def picture(tile):
    address = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/%d/%d/%d.png" % (ZOOM, *tile)
    for attempt in range(5):
        try:
            return tile, Image.open(io.BytesIO(urllib.request.urlopen(address, timeout=40).read())).convert("RGB")
        except OSError:
            time.sleep(2 ** attempt)
    raise SystemExit("Could not download " + address)


def height(image, x, y):
    red, green, blue = image.getpixel((x, y))
    return red * 256 + green + blue / 256 - 32768


with concurrent.futures.ThreadPoolExecutor(24) as pool:
    for tile, image in pool.map(picture, tiles):
        for city, x, y in tiles[tile]:
            around = [height(image, i, j) for i in range(max(0, x - 1), min(256, x + 2)) for j in range(max(0, y - 1), min(256, y + 2))]
            city.insert(5, str(round(statistics.median([h for h in around if h > 0] or around))))

open(path, "w", encoding="utf8").write("\n".join([zones] + ["\t".join(city) for city in cities]) + "\n")
