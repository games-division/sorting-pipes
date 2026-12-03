"""Build Sorting Pipes textures from a ComfyUI-generated 16x16 copper material.
Usage: python3 -I build_textures.py <material_16.png> <out_texture_dir>
The material supplies colour + grain; the layout (tube shading, arrows, rims) is drawn here.
"""
import sys, zlib, struct, os

def read_png(path):
    data = open(path, "rb").read()
    assert data[:8] == b"\x89PNG\r\n\x1a\n"
    pos, idat, w = 8, b"", None
    while pos < len(data):
        ln = struct.unpack(">I", data[pos:pos+4])[0]; typ = data[pos+4:pos+8]; body = data[pos+8:pos+8+ln]
        if typ == b"IHDR":
            w, h, depth, ctype = struct.unpack(">IIBB", body[:10]); assert depth == 8 and ctype in (2, 6), (depth, ctype)
            bpp = 3 if ctype == 2 else 4
        elif typ == b"IDAT":
            idat += body
        pos += 12 + ln
    raw = zlib.decompress(idat); stride = w * bpp; out = []; prev = bytearray(stride); i = 0
    for _ in range(h):
        f = raw[i]; i += 1; row = bytearray(raw[i:i+stride]); i += stride
        for x in range(stride):
            a = row[x-bpp] if x >= bpp else 0; b = prev[x]; c = prev[x-bpp] if x >= bpp else 0
            if f == 1: row[x] = (row[x] + a) & 255
            elif f == 2: row[x] = (row[x] + b) & 255
            elif f == 3: row[x] = (row[x] + (a + b) // 2) & 255
            elif f == 4:
                p = a + b - c; pa, pb, pc = abs(p-a), abs(p-b), abs(p-c)
                row[x] = (row[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        out.append([tuple(row[x*bpp:x*bpp+3]) for x in range(w)]); prev = row
    return out

def write_png(path, px):
    h, w = len(px), len(px[0]); raw = b""
    for row in px:
        raw += b"\x00" + b"".join(bytes(p if len(p) == 4 else (*p, 255)) for p in row)
    def chunk(t, d): return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    open(path, "wb").write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
                           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))

def lum(c): return 0.299*c[0] + 0.587*c[1] + 0.114*c[2]
def shade(c, f): return tuple(max(0, min(255, int(v * f))) for v in c)

mat = read_png(sys.argv[1]); out = sys.argv[2]; os.makedirs(out, exist_ok=True)
# Base copper colour = average of the material; grain = each pixel's brightness relative to the average.
avg = tuple(sum(p[i] for r in mat for p in r) // 256 for i in range(3))
mean_l = sum(lum(p) for r in mat for p in r) / 256
# Fresh copper is brighter and more orange than the raw material average: lift to a target brightness, warm it.
_f = 128.0 / max(1.0, lum(avg)); avg = (min(255, int(avg[0] * _f * 1.08)), min(255, int(avg[1] * _f)), min(255, int(avg[2] * _f * 0.9)))
grain = [[max(0.85, min(1.15, lum(mat[y][x]) / mean_l)) for x in range(16)] for y in range(16)]

# Cross-section shading for a 6 px wide round tube (columns 5..10): dark edges, highlight left of centre.
TUBE_PROFILE = {5: 0.62, 6: 0.88, 7: 1.18, 8: 1.05, 9: 0.92, 10: 0.66}

def tube_side(arrow=None):
    px = [[shade(avg, 0.55 * grain[y][x]) for x in range(16)] for y in range(16)]
    for y in range(16):
        for x, f in TUBE_PROFILE.items():
            px[y][x] = shade(avg, f * grain[y][x])
    if arrow:
        fill, edge = arrow
        # Arrow pointing "up" in the image (= flow direction after face rotation), centred on the tube.
        shape = {4: (7, 8), 5: (6, 9), 6: (5, 10), 7: (7, 8), 8: (7, 8), 9: (7, 8), 10: (7, 8), 11: (7, 8)}
        for y, (x0, x1) in shape.items():
            for x in range(x0, x1 + 1):
                px[y][x] = fill
        for y, (x0, x1) in shape.items():  # 1 px darker outline at the arrow's sides
            for x in (x0 - 1, x1 + 1):
                if 5 <= x <= 10 and px[y][x] != fill:
                    px[y][x] = edge
    return px

def rim():
    px = [[shade(avg, 0.78 * grain[y][x]) for x in range(16)] for y in range(16)]
    for y in range(16):
        px[y][0] = px[y][15] = shade(avg, 0.55)
    for x in range(16):
        px[0][x] = px[15][x] = shade(avg, 0.55)
    for (x, y) in ((4, 4), (11, 4), (4, 11), (11, 11)):  # rivets
        px[y][x] = shade(avg, 1.35)
    return px

def end_ring():
    px = rim()
    for y in range(5, 11):
        for x in range(5, 11):
            px[y][x] = (38, 22, 16)            # dark bore
    for i in range(5, 11):
        px[5][i] = px[i][5] = (64, 38, 26)     # inner lip shadow
    return px

def funnel_mouth():
    """Funnel mouth (12x12 face, uv 2..14): copper rim with a wide dark opening, inner lip shadow."""
    px = rim()
    for y in range(4, 12):
        for x in range(4, 12):
            px[y][x] = (34, 20, 14)
    for i in range(4, 12):
        px[4][i] = px[i][4] = (70, 42, 28)
    return px

def hub_conflict():
    px = hub()
    for y in (7, 8):
        for x in (7, 8):
            px[y][x] = RED[0]
    return px

def hub():
    px = [[shade(avg, 0.95 * grain[y][x]) for x in range(16)] for y in range(16)]
    for i in range(16):
        px[0][i] = px[15][i] = px[i][0] = px[i][15] = shade(avg, 0.6)
    for (x, y) in ((3, 3), (12, 3), (3, 12), (12, 12)):
        px[y][x] = shade(avg, 1.35)
    return px

def arm_side(arrow):
    """Texture for the exit arm + core (rows 2..10 visible): arrow pointing up (outwards)."""
    px = tube_side()
    fill, edge = arrow
    # A small 2x2 dot near the exit end (its position shows the direction), clear of a flange (rows 0-1).
    shape = {3: (7, 8), 4: (7, 8)}
    for y, (x0, x1) in shape.items():
        for x in range(x0, x1 + 1):
            px[y][x] = fill
        for x in (x0 - 1, x1 + 1):
            if 5 <= x <= 10 and px[y][x] != fill:
                px[y][x] = edge
    return px

def t_arm_pips(n, colour):
    """Junction out-arm texture with n pips on rows 4-5 (visible on the arm even under a flange). 1-3: 2 px tall
    bars; 4-6 (4-way and star exits, 0.10.0): n single-pixel dots in a zigzag across the tube (rows 4 and 5)."""
    px = tube_side()
    fill = colour[0]
    if n >= 4:
        for k in range(n):
            px[4 + k % 2][5 + (6 - n) // 2 + k] = fill
        return px
    cols = {1: [(7, 8)], 2: [(5, 6), (9, 10)], 3: [(5, 5), (7, 8), (10, 10)]}[n]
    for x0, x1 in cols:
        for y in (4, 5):
            for x in range(x0, x1 + 1):
                px[y][x] = fill
    return px

GREEN = ((92, 214, 92), (24, 92, 30))
RED = ((232, 60, 52), (110, 18, 16))
AMBER = ((255, 176, 32), (140, 82, 0))
BLUE = ((80, 156, 255), (20, 60, 140))
PURPLE = ((200, 90, 240), (90, 24, 120))  # block filter (0.10.5): distinct from conflict red and jam amber
GREY = ((58, 58, 58), (20, 20, 20))
write_png(f"{out}/pipe_side.png", tube_side())
write_png(f"{out}/pipe_side_arrow.png", tube_side(GREEN))
write_png(f"{out}/pipe_side_conflict.png", tube_side(RED))
write_png(f"{out}/pipe_rim.png", rim())
write_png(f"{out}/pipe_end.png", end_ring())
write_png(f"{out}/pipe_hub.png", hub())
write_png(f"{out}/funnel_mouth.png", funnel_mouth())
write_png(f"{out}/pipe_arm_arrow.png", arm_side(GREEN))
write_png(f"{out}/pipe_arm_conflict.png", arm_side(RED))
write_png(f"{out}/pipe_arm_jammed.png", arm_side(AMBER))
write_png(f"{out}/pipe_arm_filtered.png", arm_side(BLUE))
write_png(f"{out}/pipe_arm_blocked.png", arm_side(PURPLE))
write_png(f"{out}/pipe_arm_closed.png", arm_side(GREY))
for n in (1, 2, 3, 4, 5, 6):
    for name, col in (("ok", GREEN), ("jammed", AMBER), ("conflict", RED), ("filtered", BLUE), ("blocked", PURPLE), ("closed", GREY)):
        write_png(f"{out}/t_arm_pips{n}_{name}.png", t_arm_pips(n, col))
write_png(f"{out}/pipe_hub_conflict.png", hub_conflict())
print("copper base colour", avg, "->", sorted(os.listdir(out)))
