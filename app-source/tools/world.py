"""Makes app/src/main/assets/world.bin, the coasts and borders of the visibility map.

    npm pack world-atlas@2.0.2 && tar xzf world-atlas-2.0.2.tgz
    python3 tools/world.py package app/src/main/assets/world.bin

The outlines are Natural Earth's (naturalearthdata.com, public domain), as packed by world-atlas.

The file holds a rough world and then a fine one. Each is a list of coasts and a list of borders: the
number of lines, and for each line the number of points and the steps between them. The numbers are
hundredths of a degree, east and north, written as in Protocol Buffers: seven bits at a time, with
the sign in the lowest bit.
"""
import json
import pathlib
import sys

UNITS = 100


def number(value):
    out = bytearray()
    while value > 127:
        out.append(value & 127 | 128)
        value >>= 7
    out.append(value)
    return bytes(out)


def signed(value):
    return number(value * 2 if value >= 0 else -value * 2 - 1)


def arc_points(topology, arc):
    (scale_x, scale_y), (move_x, move_y) = topology["transform"]["scale"], topology["transform"]["translate"]
    x = y = 0
    for dx, dy in arc:
        x, y = x + dx, y + dy
        yield round((x * scale_x + move_x) * UNITS), round((y * scale_y + move_y) * UNITS)


def is_seam(a, b):
    """The edges of the flat map, which are not coasts."""
    return abs(a[0] - b[0]) > 180 * UNITS or (abs(a[0]) == abs(b[0]) >= 179.98 * UNITS) or (a[1] <= -89.9 * UNITS and b[1] <= -89.9 * UNITS)


def lines(points):
    line = []
    for point in points:
        if line and point == line[-1]:
            continue
        if line and is_seam(line[-1], point):
            yield line
            line = []
        line.append(point)
    yield line


def world(path):
    topology = json.loads(path.read_text())
    uses = [set() for _ in topology["arcs"]]
    for index, country in enumerate(topology["objects"]["countries"]["geometries"]):
        def visit(arcs):
            for arc in arcs:
                if isinstance(arc, list):
                    visit(arc)
                else:
                    uses[arc if arc >= 0 else ~arc].add(index)
        visit(country.get("arcs", []))
    out, counts = b"", []
    for kind in (lambda n: n == 1, lambda n: n > 1):
        kept = [
            line for arc, users in zip(topology["arcs"], uses) if kind(len(users))
            for line in lines(arc_points(topology, arc)) if len(line) > 1
        ]
        counts.append((len(kept), sum(map(len, kept))))
        out += number(len(kept))
        for line in kept:
            out += number(len(line))
            x = y = 0
            for px, py in line:
                out += signed(px - x) + signed(py - y)
                x, y = px, py
    print(path.name, counts, len(out), "bytes")
    return out


source, target = map(pathlib.Path, sys.argv[1:])
target.write_bytes(world(source / "countries-110m.json") + world(source / "countries-50m.json"))
