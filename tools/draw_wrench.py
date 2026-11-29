"""Draw a 16x16 copper wrench in vanilla item style (vanilla copper ingot palette), plus an x10 preview.
Usage: python3 -I draw_wrench.py <out.png> <preview.png>"""
import sys, math, zlib, struct

OUT, PREV = sys.argv[1], sys.argv[2]
# Vanilla copper ingot palette, dark -> light.
P = [(109, 52, 33), (138, 65, 41), (156, 78, 49), (193, 90, 54), (231, 124, 86), (252, 153, 130), (251, 195, 182)]
S2 = math.sqrt(2)

def inside(px, py):
    """Wrench shape in local coords: u runs along the diagonal (bottom-left -> top-right), v across it."""
    u = ((px - 1.0) + (15.0 - py)) / S2     # 0 at bottom-left
    v = ((px - 1.0) - (15.0 - py)) / S2     # 0 on the diagonal
    handle = 0.6 <= u <= 10.5 and abs(v) <= 1.05
    hu = 13.0                               # head centre along the diagonal
    head = (u - hu) ** 2 + v ** 2 <= 3.8 ** 2
    jaw = u > hu - 0.4 and abs(v) <= 1.45   # the open jaw, opening towards the top-right corner
    return (handle or head) and not jaw, u, v

grid = [[None] * 16 for _ in range(16)]
for y in range(16):
    for x in range(16):
        # 4x supersampling for coverage
        hits = sum(inside(x + (i + 0.5) / 4, y + (j + 0.5) / 4)[0] for i in range(4) for j in range(4))
        if hits >= 7:
            _, u, v = inside(x + 0.5, y + 0.5)
            grid[y][x] = (u, v)

img = [[(0, 0, 0, 0)] * 16 for _ in range(16)]
for y in range(16):
    for x in range(16):
        if grid[y][x] is None:
            continue
        u, v = grid[y][x]
        edge = any(not (0 <= x + dx < 16 and 0 <= y + dy < 16) or grid[y + dy][x + dx] is None
                   for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        if edge:
            # outline: lit side (towards top-left, v < 0) a shade lighter than the shadow side
            c = P[1] if v < -0.2 and u < 13 else P[0]
        else:
            # body shading: lit towards top-left (v < 0), highlight line just above the centre
            c = P[5] if v < -0.35 else P[4] if v < 0.35 else P[3]
            if u > 10.5 and v < -1.1:
                c = P[6]  # glint on the head
        img[y][x] = c + (255,)

def png(path, rows):
    h, w = len(rows), len(rows[0])
    raw = b"".join(b"\x00" + b"".join(bytes(p) for p in r) for r in rows)
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    open(path, "wb").write(b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
                           + ch(b"IDAT", zlib.compress(raw, 9)) + ch(b"IEND", b""))

png(OUT, img)
k = 10
prev = []
for y in range(16 * k):
    row = []
    for x in range(16 * k):
        r, g, b, a = img[y // k][x // k]
        bg = 205 if ((x // k + y // k) % 2) else 235
        row.append((r, g, b, 255) if a else (bg, bg, bg, 255))
    prev.append(row)
png(PREV, prev)
print("\n".join("".join("#" if img[y][x][3] else "." for x in range(16)) for y in range(16)))
