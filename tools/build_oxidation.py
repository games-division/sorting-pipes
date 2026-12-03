"""Make the oxidation-stage textures: <name>_s1/_s2/_s3.png (exposed, weathered, oxidised) for every block texture.
Copper pixels are recoloured by matching brightness against vanilla's copper -> exposed/weathered/oxidised blocks;
indicator dots (pixels that differ between a texture's status variants) are left untouched.
Usage: python3 -I build_oxidation.py <textures/block dir> <minecraft client jar>"""
import sys, zlib, struct, zipfile, io, os, glob, re

DIR, JAR = sys.argv[1], sys.argv[2]


def read_png(data):
    pos, idat, plte, trns = 8, b"", None, b""
    while pos < len(data):
        ln = struct.unpack(">I", data[pos:pos + 4])[0]
        typ, body = data[pos + 4:pos + 8], data[pos + 8:pos + 8 + ln]
        if typ == b"IHDR":
            w, h, depth, ctype = struct.unpack(">IIBB", body[:10])
            assert depth == 8, "8-bit only"
            bpp = {2: 3, 6: 4, 3: 1}[ctype]
        elif typ == b"PLTE":
            plte = [tuple(body[i:i + 3]) for i in range(0, len(body), 3)]
        elif typ == b"tRNS":
            trns = body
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
        if ctype == 3:
            out.append([plte[row[x]] + ((trns[row[x]] if row[x] < len(trns) else 255),) for x in range(w)])
        else:
            out.append([tuple(row[x * bpp:x * bpp + bpp]) + ((255,) if bpp == 3 else ()) for x in range(w)])
        prev = row
    return out


def write_png(path, rows):
    h, w = len(rows), len(rows[0])
    raw = b"".join(b"\x00" + b"".join(bytes(p) for p in r) for r in rows)
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    open(path, "wb").write(b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
                           + ch(b"IDAT", zlib.compress(raw, 9)) + ch(b"IEND", b""))


lum = lambda p: 0.299 * p[0] + 0.587 * p[1] + 0.114 * p[2]

# Vanilla brightness-sorted palettes: fresh copper and each stage.
z = zipfile.ZipFile(JAR)
def palette(name):
    px = [p for r in read_png(z.read(f"assets/minecraft/textures/block/{name}.png")) for p in r]
    return sorted(px, key=lum)
FRESH = palette("copper_block")
STAGES = [palette("exposed_copper"), palette("weathered_copper"), palette("oxidized_copper")]
FRESH_L = [lum(p) for p in FRESH]


def recolour(p, stage):
    l = lum(p)
    # quantile of this brightness in vanilla fresh copper
    k = sum(1 for v in FRESH_L if v < l)
    q = min(max(k / len(FRESH_L), 0.0), 1.0)
    pal = STAGES[stage]
    s = pal[min(int(q * (len(pal) - 1) + 0.5), len(pal) - 1)]
    # keep our own contrast where we go darker/brighter than vanilla's range
    ref = FRESH[min(int(q * (len(FRESH) - 1) + 0.5), len(FRESH) - 1)]
    scale = (l + 8) / (lum(ref) + 8)
    return tuple(max(0, min(255, int(c * scale + 0.5))) for c in s[:3]) + (p[3],)


base = sorted(f for f in glob.glob(os.path.join(DIR, "*.png")) if not re.search(r"_s[123]\.png$", f))
imgs = {os.path.basename(f)[:-4]: read_png(open(f, "rb").read()) for f in base}

# Status-variant groups: pixels that differ within a group are indicators (dots/pips), kept as they are.
groups = {}
for name in imgs:
    key = re.sub(r"_(ok|jammed|conflict|closed|filtered|blocked|arrow)$", "", name)
    if name in ("pipe_arm_arrow",):
        key = "pipe_arm"
    if name in ("pipe_hub_conflict", "pipe_hub_jammed", "pipe_hub_closed"):
        key = "pipe_hub"
    groups.setdefault(key, []).append(name)
mask = {}
for key, names in groups.items():
    h, w = len(imgs[names[0]]), len(imgs[names[0]][0])
    m = [[False] * w for _ in range(h)]
    for a in names:
        for b in names:
            if a < b:
                for y in range(h):
                    for x in range(w):
                        if imgs[a][y][x] != imgs[b][y][x]:
                            m[y][x] = True
    for n in names:
        mask[n] = m

count = 0
for name, img in imgs.items():
    for stage in range(3):
        rows = [[p if (mask[name][y][x] or p[3] == 0) else recolour(p, stage) for x, p in enumerate(r)]
                for y, r in enumerate(img)]
        write_png(os.path.join(DIR, f"{name}_s{stage + 1}.png"), rows)
        count += 1
print("wrote", count, "stage textures for", len(imgs), "textures;", "groups:",
      {k: len(v) for k, v in groups.items() if len(v) > 1})
