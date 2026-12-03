"""Draw the switchable extractor's switch textures (original pixel art), in the mod's own copper colour.
Usage: python3 -I draw_switch.py <textures/block dir>
Reads the mod's pipe_rim.png there for the copper base colour, writes:
  switch_base.png          housing plate: copper, dark outline, a dark slot the lever pivots in, two rivets
  switch_lever_ok.png      lever: copper rod (rows 4..15, lit column left of centre) + green knob (rows 0..3) = on
  switch_lever_closed.png  the same with a grey knob = off (the status colours of DESIGN.md section 6)
Then run build_oxidation.py for the _s1.._s3 copies (the knob pixels differ between the two, so they stay coloured)."""
import sys, os, zlib, struct

DIR = sys.argv[1]


def read_png(path):
    data = open(path, "rb").read()
    pos, idat = 8, b""
    while pos < len(data):
        ln = struct.unpack(">I", data[pos:pos + 4])[0]
        typ, body = data[pos + 4:pos + 8], data[pos + 8:pos + 8 + ln]
        if typ == b"IHDR":
            w, h, depth, ctype = struct.unpack(">IIBB", body[:10])
            assert depth == 8 and ctype in (2, 6)
            bpp = 3 if ctype == 2 else 4
        elif typ == b"IDAT":
            idat += body
        pos += 12 + ln
    raw = zlib.decompress(idat)
    stride, out, prev, i = w * bpp, [], bytearray(w * bpp), 0
    for _ in range(h):
        f = raw[i]; i += 1
        row = bytearray(raw[i:i + stride]); i += stride
        for x in range(stride):
            a = row[x - bpp] if x >= bpp else 0
            b = prev[x]
            c = prev[x - bpp] if x >= bpp else 0
            if f == 1: row[x] = (row[x] + a) & 255
            elif f == 2: row[x] = (row[x] + b) & 255
            elif f == 3: row[x] = (row[x] + (a + b) // 2) & 255
            elif f == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                row[x] = (row[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        out.append([tuple(row[x * bpp:x * bpp + 3]) for x in range(w)])
        prev = row
    return out


def write_png(path, px):
    h, w = len(px), len(px[0])
    raw = b"".join(b"\x00" + b"".join(bytes((*p, 255)) for p in r) for r in px)
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    open(path, "wb").write(b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
                           + ch(b"IDAT", zlib.compress(raw, 9)) + ch(b"IEND", b""))


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


rim = read_png(os.path.join(DIR, "pipe_rim.png"))
inner = [p for r in rim[1:15] for p in r[1:15]]  # skip the dark outline
base = tuple(sum(p[i] for p in inner) // len(inner) for i in range(3))
base = shade(base, 1.0 / 0.78)  # pipe_rim is drawn at 0.78 of the copper colour
# A little deterministic grain so flat faces don't look plastic.
grain = [[1.0 + (((x * 7 + y * 13) % 5) - 2) * 0.025 for x in range(16)] for y in range(16)]


def switch_base():
    px = [[shade(base, 0.9 * grain[y][x]) for x in range(16)] for y in range(16)]
    for i in range(16):
        px[0][i] = px[15][i] = px[i][0] = px[i][15] = shade(base, 0.55)
        px[1][i] = shade(base, 1.08) if 0 < i < 15 else px[1][i]   # lit top edge
    for y in range(5, 11):                                         # the slot the lever sits in
        for x in range(6, 10):
            px[y][x] = (40, 24, 17)
    for x in range(6, 10):
        px[5][x] = (66, 40, 27)
    for (x, y) in ((3, 3), (12, 12)):                              # rivets
        px[y][x] = shade(base, 1.35)
    return px


def lever(knob):
    fill, edge = knob
    px = [[shade(base, 0.8 * grain[y][x]) for x in range(16)] for y in range(16)]
    profile = {5: 0.7, 6: 1.0, 7: 1.25, 8: 1.05, 9: 0.85, 10: 0.65}  # round rod, lit left of centre
    for y in range(4, 16):
        for x, f in profile.items():
            px[y][x] = shade(base, f * grain[y][x])
    for y in range(0, 4):                                            # knob
        for x in range(16):
            px[y][x] = fill
        px[y][0] = px[y][15] = edge
    for x in range(16):
        px[3][x] = edge
    px[0][6] = px[0][7] = shade(fill, 1.25)                          # glint
    return px


GREEN = ((92, 214, 92), (24, 92, 30))
GREY = ((58, 58, 58), (20, 20, 20))
write_png(os.path.join(DIR, "switch_base.png"), switch_base())
write_png(os.path.join(DIR, "switch_lever_ok.png"), lever(GREEN))
write_png(os.path.join(DIR, "switch_lever_closed.png"), lever(GREY))
print("switch textures written; copper base", base)
