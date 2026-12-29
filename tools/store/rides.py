"""Made-up rides for the store pictures, in the app's own file format (SessionCodec)."""
import gzip
import math
import struct
import time

# Laps around a public field in the middle of Berlin: a neutral place with a nice shape on the map.
LAT, LON, EAST, NORTH = 52.4734, 13.4015, 1050.0, 420.0


def place(way):
    """The position after so many metres, on an ellipse with soft bends."""
    angle = way / 760.0
    wobble = 1 + 0.06 * math.sin(3 * angle)
    x, y = EAST * wobble * math.cos(angle), NORTH * wobble * math.sin(angle)
    return LAT + y / 111_195, LON + x / (111_195 * math.cos(math.radians(LAT)))


def speed_at(second, runs, top):
    """Metres per second: several runs with short stops between, one of them the fastest."""
    for start, length, share in runs:
        if start <= second < start + length:
            part = (second - start) / length
            ramp = min(1.0, part * 9, (1 - part) * 7)
            wave = 0.70 + 0.16 * math.sin(part * 7.5 + share * 9) + 0.14 * math.sin(part * 17)
            return top / 3.6 * share * ramp ** 0.7 * min(1.0, wave)
    return 0.0


def put(out, value):
    rest = ((value << 1) ^ (value >> 63)) & (2**64 - 1)
    while rest & ~0x7F:
        out.append((rest & 0x7F) | 0x80)
        rest >>= 7
    out.append(rest)


def text(value):
    data = value.encode()
    return struct.pack(">H", len(data)) + data


def session(name, days_ago, hour, profile, source, runs, top):
    """(file name, bytes) of one finished ride."""
    day = time.localtime(time.time() - days_ago * 86400)
    start = int(time.mktime((day.tm_year, day.tm_mon, day.tm_mday, hour, 12, 0, 0, 0, -1))) * 1000
    seconds = max(a + b for a, b, _ in runs) + 3
    fixes, way, before = bytearray(), 0.0, (0, 0, 0, 0, start)
    for second in range(seconds):
        speed = speed_at(second, runs, top)
        way += speed
        lat, lon = place(way)
        now = (round(lat * 1e6), round(lon * 1e6), round(speed * 100), round((48 + 3 * math.sin(way / 500)) * 10), start + second * 1000)
        for value in (now[4] - before[4], now[0] - before[0], now[1] - before[1], now[2] - before[2], now[3] - before[3], 30, 40):
            put(fixes, value)
        before = now
    head = struct.pack(">i", 0x53575631) + text(name) + struct.pack(">qq", start, start + seconds * 1000) + text(profile)
    return name + ".swv", gzip.compress(head + struct.pack(">Bi", source, seconds) + bytes(fixes))


def library():
    return [
        session("store-1", 1, 17, "bike", 0, [(0, 420, .84), (470, 380, 1.0), (900, 460, .9), (1410, 330, .78)], 41.6),
        session("store-2", 3, 16, "skateboard", 1, [(0, 60, .8), (75, 80, 1.0), (170, 55, .72), (240, 70, .9)], 27.4),
        session("store-3", 6, 9, "run", 1, [(0, 900, .92), (945, 1000, 1.0)], 14.8),
        session("store-4", 9, 18, "bike", 0, [(0, 700, 1.0), (760, 500, .86)], 38.2),
        session("store-5", 24, 11, "skateboard", 0, [(0, 70, 1.0), (90, 60, .85), (165, 75, .93)], 24.9),
        session("store-6", 41, 10, "bike", 0, [(0, 800, .9), (850, 900, 1.0)], 44.3),
        session("store-7", 73, 15, "bike", 0, [(0, 1200, 1.0)], 36.7),
    ]
