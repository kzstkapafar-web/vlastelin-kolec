"""Every Eldmark block: textures, models, blockstates, items, loot, tags, names and the Java registry.

One table drives everything, so a block cannot exist in one place and be missing in another.
Run from the repository root:  python3 tools/blocks.py
"""
import json, math, os, random, zlib
from PIL import Image

R = "src/main/resources/"
NS = "eldmark"
VANILLA = os.environ.get("VANILLA_ASSETS", "tools/vanilla")


def put(path, data):
    path = R + path
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(json.dumps(data, indent=2, ensure_ascii=False) + "\n")


# ------------------------------------------------------------------ painting
def rng(key):
    return random.Random(zlib.crc32(key.encode()))


def clamp(v):
    return max(0, min(255, int(round(v))))


def mix(a, b, t):
    return tuple(clamp(a[i] + (b[i] - a[i]) * t) for i in range(3))


def shade(c, k):
    return tuple(clamp(v * k) for v in c)


def noise(key, w, h, cell):
    """Tileable value noise in 0..1."""
    r = rng(key + str(cell))
    gw, gh = max(1, w // cell), max(1, h // cell)
    grid = [[r.random() for _ in range(gw)] for _ in range(gh)]
    out = []
    for y in range(h):
        row = []
        for x in range(w):
            fx, fy = x / w * gw, y / h * gh
            ix, iy = int(fx), int(fy)
            u, v = fx - ix, fy - iy
            u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)
            a = grid[iy % gh][ix % gw] * (1 - u) + grid[iy % gh][(ix + 1) % gw] * u
            b = grid[(iy + 1) % gh][ix % gw] * (1 - u) + grid[(iy + 1) % gh][(ix + 1) % gw] * u
            row.append(a * (1 - v) + b * v)
        out.append(row)
    return out


def ramp(palette, t):
    t = max(0.0, min(0.9999, t)) * (len(palette) - 1)
    i = int(t)
    return mix(palette[i], palette[i + 1], t - i)


def field(key, palette, w=16, h=16, grain=0.35, contrast=1.0):
    a, b, c = noise(key + "a", w, h, 8), noise(key + "b", w, h, 4), noise(key + "c", w, h, 1)
    img = Image.new("RGBA", (w, h))
    for y in range(h):
        for x in range(w):
            t = a[y][x] * 0.45 + b[y][x] * 0.55 - 0.5
            t = 0.5 + t * contrast + (c[y][x] - 0.5) * grain
            img.putpixel((x, y), ramp(palette, t) + (255,))
    return img


def px(img, x, y, c, wrap=True):
    w, h = img.size
    if wrap:
        x, y = x % w, y % h
    if 0 <= x < w and 0 <= y < h:
        img.putpixel((x, y), c if len(c) == 4 else c + (255,))


def tone(img, x, y, k):
    w, h = img.size
    r, g, b, a = img.getpixel((x % w, y % h))
    img.putpixel((x % w, y % h), shade((r, g, b), k) + (a,))


def bricks(key, palette, mortar, course=8, length=8, bevel=True, irregular=False):
    img = field(key, palette, grain=0.28)
    r = rng(key + "brick")
    for row in range(16 // course):
        y0 = row * course
        x = (row % 2) * (length // 2) + (r.randrange(3) if irregular else 0)
        joints = []
        while len(joints) < 16 // length:
            joints.append(x % 16)
            x += length
        tint = {}
        for x in range(16):
            k = sum(1 for j in joints if j <= x)
            if k not in tint:
                tint[k] = 0.91 + r.random() * 0.17
            for y in range(y0, y0 + course):
                tone(img, x, y, tint[k % len(joints)] if k % len(joints) in tint else tint[k])
        for x in range(16):
            px(img, x, y0 + course - 1, shade(mortar, 0.94 + r.random() * 0.12))
            if bevel and x not in joints:
                tone(img, x, y0, 1.13)
                tone(img, x, y0 + course - 2, 0.86)
        for j in joints:
            for y in range(y0, y0 + course - 1):
                px(img, j, y, shade(mortar, 0.94 + r.random() * 0.12))
                if bevel:
                    tone(img, j + 1, y, 1.1)
                    tone(img, j - 1, y, 0.88)
    return img


def cracks(img, key, n=2, k=0.6):
    img = img.copy()
    r = rng(key)
    for _ in range(n):
        x, y = r.randrange(16), r.randrange(16)
        for _ in range(r.randrange(5, 10)):
            tone(img, x, y, k)
            tone(img, x + 1, y, 1.12)
            x += r.choice((-1, 0, 1))
            y += 1
    return img


MOSS = [(52, 74, 30), (78, 104, 38), (112, 138, 50), (150, 168, 72)]


def mossed(img, key, cover=0.5):
    """Moss that creeps down from the upper edge and sits in clumps."""
    img = img.copy()
    a, b = noise(key + "m", 16, 16, 4), noise(key + "n", 16, 16, 1)
    for y in range(16):
        for x in range(16):
            v = a[y][x] * 0.7 + b[y][x] * 0.3 + max(0, 3 - y) * 0.02
            if v > 1 - cover:
                px(img, x, y, ramp(MOSS, b[y][x] * 0.6 + (v - 1 + cover)))
            elif v > 0.96 - cover:
                tone(img, x, y, 0.82)
    return img


def rock(key, palette, strata=0.0, veins=None):
    img = field(key, palette, grain=0.3, contrast=1.5)
    r = rng(key + "r")
    if strata:
        a = noise(key + "s", 16, 16, 4)
        for y in range(16):
            for x in range(16):
                if int((y + a[y][x] * 4) % 5) == 0:
                    tone(img, x, y, 1 - strata)
    for _ in range(5):
        x, y = r.randrange(16), r.randrange(16)
        for i in range(r.randrange(2, 6)):
            tone(img, x + i, y, 0.78)
            tone(img, x + i, y - 1, 1.12)
            y += r.choice((0, 0, 1))
    if veins:
        for _ in range(9):
            x, y = r.randrange(16), r.randrange(16)
            px(img, x, y, veins)
            px(img, x + 1, y, shade(veins, 0.9))
    return img


def lichen(img, key):
    img = img.copy()
    r = rng(key)
    for colour, n in (((156, 168, 118), 5), ((196, 170, 82), 2), ((200, 204, 188), 3)):
        for _ in range(n):
            x, y = r.randrange(16), r.randrange(16)
            for dx in range(-2, 3):
                for dy in range(-2, 3):
                    if dx * dx + dy * dy <= r.random() * 4:
                        px(img, x + dx, y + dy, shade(colour, 0.9 + r.random() * 0.2))
    return img


def pebbles(key):
    img = field(key, [(62, 58, 50), (92, 84, 70)], grain=0.5)
    r = rng(key + "p")
    stones = [(150, 145, 132), (128, 118, 104), (170, 160, 140), (105, 108, 106), (140, 122, 100)]
    for _ in range(17):
        cx, cy, rx, ry = r.randrange(16), r.randrange(16), r.uniform(1.4, 2.9), r.uniform(1.1, 2.1)
        c = r.choice(stones)
        for dx in range(-3, 4):
            for dy in range(-3, 4):
                q = (dx / rx) ** 2 + (dy / ry) ** 2
                if q <= 1:
                    px(img, cx + dx, cy + dy, shade(c, 1.12 - 0.3 * (dy + ry) / (2 * ry) - 0.1 * q))
    return img


def bark(key, palette, groove, gap=4):
    img = field(key, palette, grain=0.45)
    r = rng(key + "b")
    x = 0
    while x < 16:
        wobble = 0
        for y in range(16):
            if r.random() < 0.25:
                wobble = max(-1, min(1, wobble + r.choice((-1, 1))))
            if r.random() > 0.12:
                px(img, x + wobble, y, shade(groove, 0.9 + r.random() * 0.2))
                tone(img, x + wobble + 1, y, 1.18)
        x += gap
    return img


def rings(key, wood, bark_img):
    img = Image.new("RGBA", (16, 16))
    r = rng(key)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5) + math.sin(math.atan2(y - 7.5, x - 7.5) * 3) * 0.45
            k = 1.12 if int(d * 1.35) % 2 == 0 else 0.9
            px(img, x, y, shade(wood, k * (0.95 + r.random() * 0.1)))
            if x in (0, 15) or y in (0, 15):
                px(img, x, y, bark_img.getpixel((x, y)))
    return img


def planks(key, base):
    img = field(key, [shade(base, 0.9), base, shade(base, 1.1)], grain=0.2)
    r = rng(key + "p")
    for board in range(4):
        y0 = board * 4
        k = 0.92 + r.random() * 0.16
        joint = r.randrange(16)
        for x in range(16):
            for y in range(y0, y0 + 4):
                tone(img, x, y, k)
            tone(img, x, y0 + 3, 0.66)
            tone(img, x, y0, 1.1)
        for y in range(y0, y0 + 3):
            tone(img, joint, y, 0.7)
        for _ in range(3):
            x, y = r.randrange(16), y0 + 1 + r.randrange(2)
            for i in range(r.randrange(3, 7)):
                tone(img, x + i, y, 0.87)
    return img


def shingles(key, base):
    """Scalloped roof tiles in overlapping courses."""
    img = Image.new("RGBA", (16, 16))
    r = rng(key)
    tint = {}
    for y in range(16):
        for x in range(16):
            row = y // 4
            sx = (x + (row % 2) * 2) % 16
            tile, u, v = sx // 4, sx % 4, y % 4
            if (row, tile) not in tint:
                tint[(row, tile)] = 0.86 + r.random() * 0.28
            k = tint[(row, tile)] * (1.16 - v * 0.08)
            if v == 3:
                k *= 0.55 if u in (0, 3) else 0.78
            if u == 0:
                k *= 0.72
            px(img, x, y, shade(base, k * (0.95 + r.random() * 0.1)))
    return img


def plaster(key, beams=False):
    img = field(key, [(206, 190, 160), (224, 210, 182), (236, 225, 200)], grain=0.25)
    if beams:
        wood = planks(key + "w", (84, 58, 36))
        for y in range(16):
            for x in range(16):
                if y < 2 or y > 13 or x < 2 or x > 13 or abs(x - y) <= 1:
                    img.putpixel((x, y), wood.getpixel((y, x)))
    return img


def leafage(key, palette, blooms=None, fill=0.80):
    """A canopy of small leaf clusters with gaps between them."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    r = rng(key)
    a = noise(key + "a", 16, 16, 4)
    for y in range(16):
        for x in range(16):
            if r.random() < fill - 0.25 + a[y][x] * 0.3:
                px(img, x, y, shade(palette[0], 0.8 + r.random() * 0.3))
    for _ in range(34):
        x, y, t = r.randrange(16), r.randrange(16), r.random()
        c = ramp(palette, 0.3 + t * 0.7)
        for dx, dy, k in ((0, 0, 1.0), (1, 0, 0.93), (0, 1, 0.82), (1, -1, 1.1)):
            px(img, x + dx, y + dy, shade(c, k))
    if blooms:
        for _ in range(9):
            x, y = r.randrange(16), r.randrange(16)
            for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
                px(img, x + dx, y + dy, blooms[0])
            px(img, x, y, blooms[1])
    return img


def tendrils(key, stem, leaf, h=32, strands=6):
    img = Image.new("RGBA", (16, h), (0, 0, 0, 0))
    r = rng(key)
    for s in range(strands):
        x = 2 + (s * 12) // max(1, strands - 1) + r.choice((-1, 0, 0))
        length = r.randrange(h // 2, h - 1)
        for y in range(length):
            if r.random() < 0.16:
                x = max(1, min(14, x + r.choice((-1, 1))))
            px(img, x, y, stem, wrap=False)
            if y % 2 == 0 or r.random() < 0.3:
                side = r.choice((-1, 1))
                px(img, x + side, y, ramp(leaf, r.random()), wrap=False)
                if r.random() < 0.45:
                    px(img, x + side, y + 1, ramp(leaf, r.random() * 0.6), wrap=False)
        px(img, x, length, leaf[-1], wrap=False)
    return img


def blades(key, palette, count, lo, hi, w=16, h=16, heads=None):
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    r = rng(key)
    for i in range(count):
        x = 1 + r.random() * (w - 3)
        height = r.randrange(lo, hi)
        lean = (x - w / 2) / w * r.uniform(0.3, 1.3) + r.uniform(-0.2, 0.2)
        k = 0.82 + r.random() * 0.35
        for j in range(height):
            t = j / max(1, height - 1)
            cx = int(round(x + lean * j * t))
            px(img, cx, h - 1 - j, shade(ramp(palette, t), k), wrap=False)
        if heads and i % heads[1] == 0:
            cx, top = int(round(x + lean * (height - 1))), h - height
            for j in range(heads[2]):
                px(img, cx, top + j, shade(heads[0], 1.0 - 0.07 * j), wrap=False)
                px(img, cx + 1, top + j, shade(heads[0], 0.78), wrap=False)
    return img


def fronds(key, palette, w=32, h=32):
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    r = rng(key)
    for i, angle in enumerate((-68, -42, -18, 6, 27, 50, 72)):
        a = math.radians(angle + r.uniform(-5, 5))
        length = h * (0.93 - abs(angle) / 260)
        x, y = w / 2, h - 1.0
        for s in range(int(length)):
            t = s / length
            bend = a + (1 if a > 0 else -1) * t * t * 0.9
            x += math.sin(bend)
            y -= math.cos(bend)
            px(img, int(x), int(y), shade(palette[0], 0.9), wrap=False)
            if s > 3 and s % 2 == 0:
                leaf = int(5 * (1 - t)) + 1
                for side in (-1, 1):
                    for j in range(1, leaf):
                        lx = x + math.cos(bend) * j * side
                        ly = y + math.sin(bend) * j * side - j * 0.35
                        px(img, int(lx), int(ly), ramp(palette, 0.25 + t * 0.55 + r.random() * 0.2), wrap=False)
    return img


def flower(key, petal, heart, shape):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    r = rng(key)
    stem, leaf = (64, 112, 42), (92, 142, 56)
    heads = {"starflower": [(5, 5), (11, 3), (9, 9)], "sunbell": [(8, 4), (4, 8), (12, 7)],
             "moonbell": [(5, 3), (10, 6)], "redcrown": [(9, 3), (5, 8)]}[key]
    for hx, hy in heads:
        x = hx
        for y in range(hy + 1, 16):
            if y > 10 and x != 8:
                x += 1 if x < 8 else -1
            px(img, x, y, stem, wrap=False)
        px(img, x - 1, 13, leaf, wrap=False)
        px(img, x - 2, 12, leaf, wrap=False)
        px(img, x + 1, 14, leaf, wrap=False)
        px(img, x + 2, 13, shade(leaf, 1.15), wrap=False)
        if shape == "star":
            for dx, dy, k in ((0, -2, 1.1), (0, -1, 1), (-2, 0, 1), (-1, 0, 1), (1, 0, 0.9), (2, 0, 0.9), (-1, 1, .82), (1, 1, .82), (0, 1, .9)):
                px(img, hx + dx, hy + dy, shade(petal, k), wrap=False)
            px(img, hx, hy, heart, wrap=False)
        elif shape == "bell":
            for ox, oy in ((0, 0), (2, 3)):
                for dx, dy, k in ((0, 0, 1.15), (-1, 1, 1), (0, 1, 1), (1, 1, .85), (-1, 2, .9), (1, 2, .75)):
                    px(img, hx + dx + ox - 1, hy + dy + oy, shade(petal, k), wrap=False)
                px(img, hx + ox - 1, hy + oy + 2, heart, wrap=False)
        else:
            for dy in range(-1, 2):
                for dx in range(-2, 3):
                    if abs(dx) + abs(dy) < 3:
                        px(img, hx + dx, hy + dy, shade(petal, 1.1 - 0.1 * dy - 0.05 * dx), wrap=False)
            px(img, hx, hy, heart, wrap=False)
    return img


def litter(key, palette, n):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    r = rng(key)
    for _ in range(n):
        x, y = r.randrange(16), r.randrange(16)
        c = ramp(palette, r.random())
        dx = r.choice((-1, 1))
        px(img, x, y, c)
        px(img, x + dx, y, shade(c, 0.9))
        if r.random() < 0.5:
            px(img, x, y + 1, shade(c, 0.78))
    return img


def glowcaps():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for cx, top, half in ((5, 8, 3), (11, 5, 4), (8, 11, 2)):
        for y in range(top + 2, 16):
            px(img, cx, y, (206, 214, 196), wrap=False)
            px(img, cx + 1, y, (160, 170, 156), wrap=False)
        for row, w in enumerate((half - 2, half - 1, half)):
            for x in range(cx - w, cx + w + 2):
                px(img, x, top - 1 + row, shade((86, 214, 196), 1.18 - 0.16 * row - 0.03 * abs(x - cx)), wrap=False)
        px(img, cx - 1, top, (214, 255, 244), wrap=False)
        px(img, cx + 2, top + 1, (214, 255, 244), wrap=False)
    return img


def lantern_sheet():
    """Laid out for minecraft:block/template_lantern."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    iron, lit = (52, 46, 40), (255, 196, 96)
    for y in range(2, 9):
        for x in range(6):
            if y in (2, 8) or x in (0, 5):
                px(img, x, y, shade(iron, 1.3 if y == 2 else 1.0))
            else:
                d = math.hypot(x - 2.5, y - 5.5)
                px(img, x, y, mix((255, 240, 186), (222, 128, 44), min(1, d / 3.2)))
        px(img, 3, y, shade(iron, 1.15))
    for y in range(9, 15):
        for x in range(6):
            px(img, x, y, shade(iron, 0.85 + 0.35 * (x in (1, 4) and y in (10, 13))))
    for y in range(0, 2):
        for x in range(1, 5):
            px(img, x, y, shade(iron, 1.4 - 0.4 * y))
    for y in range(10, 14):
        for x in range(1, 5):
            px(img, x, y, shade(iron, 1.1))
    px(img, 2, 11, lit)
    for y in range(1, 13):
        for x in (11, 13):
            if y % 3:
                px(img, x, y, shade(iron, 1.25))
        if y % 3 == 0:
            px(img, 12, y, iron)
    return img


def banner():
    """A red hanging: a gold eight-point star above three waves."""
    img = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    r = rng("banner")
    gold, red = (226, 184, 84), (148, 34, 34)
    for y in range(2, 32):
        for x in range(2, 14):
            if y > 26 and abs(x - 7.5) < (y - 26):
                continue
            fold = 1.0 + 0.14 * math.sin(x * 1.15) - 0.1 * (y > 26)
            c = shade(red, fold * (0.94 + r.random() * 0.12))
            if x in (2, 13) or y == 3:
                c = shade(gold, fold * 0.85)
            px(img, x, y, c, wrap=False)
    for x in range(0, 16):
        px(img, x, 0, (96, 68, 40), wrap=False)
        px(img, x, 1, (62, 42, 26), wrap=False)
    for x, y in ((0, 0), (15, 0), (0, 1), (15, 1)):
        px(img, x, y, gold, wrap=False)
    cx, cy = 7, 11
    for i in range(-4, 5):
        for x, y in ((cx + i, cy), (cx + 1 + i, cy + 1), (cx, cy + i), (cx + 1, cy + 1 + i)):
            if 3 <= x <= 12:
                px(img, x, y, shade(gold, 1.1 - abs(i) * 0.04), wrap=False)
    for i in range(-2, 3):
        for x, y in ((cx + i, cy + i), (cx + 1 - i, cy + i)):
            px(img, x, y, gold, wrap=False)
    for w, y0 in enumerate((19, 22)):
        for x in range(4, 12):
            px(img, x, y0 + (0, 0, 1, 1)[(x + w * 2) % 4], shade(gold, 0.95), wrap=False)
    return img


def round_frame(size, inner, frame_width, frame):
    """Shared by the round door and window: a ring of dressed timber around a painted disc."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    c = (size - 1) / 2
    r = rng("ring%d" % size)
    for y in range(size):
        for x in range(size):
            d = math.hypot(x - c, y - c)
            if d > size / 2:
                continue
            if d > size / 2 - frame_width:
                ang = math.atan2(y - c, x - c)
                seam = (ang * 8 / math.pi) % 1 < 0.08
                light = 1.0 - 0.28 * math.sin(ang) - (0.25 if d > size / 2 - 1.2 else 0)
                px(img, x, y, shade(frame, light * (0.6 if seam else 0.94 + r.random() * 0.12)), wrap=False)
            else:
                k = 0.62 if d > size / 2 - frame_width - 1.6 else 1.0
                px(img, x, y, shade(inner(x, y), k), wrap=False)
    return img


def round_door():
    r = rng("door")
    board = [0.88 + r.random() * 0.24 for _ in range(10)]

    def inner(x, y):
        k = board[x // 5 % 10] * (0.62 if x % 5 == 0 else 0.95 + r.random() * 0.1)
        c = shade((150, 96, 50), k)
        for yy in (13, 33):
            if yy <= y < yy + 3:
                c = shade((64, 58, 54), 1.25 - 0.2 * (y - yy))
                if x % 5 == 2 and y == yy + 1:
                    c = (182, 172, 156)
        d = math.hypot(x - 33, y - 24)
        if d < 2.6:
            c = shade((226, 184, 84), 1.25 - d * 0.16)
        return c

    return round_frame(48, inner, 5, (168, 156, 134))


def round_window():
    def inner(x, y):
        if x in (15, 16) or y in (15, 16):
            return (96, 66, 40)
        warm = mix((255, 222, 140), (186, 112, 58), min(1, math.hypot(x - 15.5, y - 15.5) / 14))
        return shade(warm, 1.14 if (x + y) % 11 < 2 else 1.0)

    return round_frame(32, inner, 4, (126, 88, 52))


def blend(base, other, key):
    """A second look for a tile that still meets its neighbours: only the inside changes."""
    out = base.copy()
    jitter = noise(key + "j", 16, 16, 2)
    for y in range(16):
        for x in range(16):
            if min(x, 15 - x, y, 15 - y) / 4.0 + (jitter[y][x] - 0.5) * 0.9 > 0.55:
                out.putpixel((x, y), other.getpixel((x, y)))
    return out


def lily_pad():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    r = rng("lily")
    for cx, cy, rad in ((5, 5, 4.4), (11, 11, 3.6), (12, 3, 2.3)):
        for x in range(16):
            for y in range(16):
                d = math.hypot(x - cx, y - cy)
                notch = x > cx and abs(y - cy) < (x - cx) * 0.35
                if d <= rad and not notch:
                    vein = abs(x - cx) < 0.6 or abs((x - cx) - (y - cy)) < 0.7
                    k = 0.75 if d > rad - 1 else 1.15 if vein else 0.94 + r.random() * 0.12
                    px(img, x, y, shade((66, 118, 52), k), wrap=False)
    return img


def lily_bloom():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, lo, hi, c in ((10, 4, 5, (255, 240, 246)), (10, 10, 11, (255, 240, 246)), (11, 4, 11, (250, 214, 228)),
                         (12, 5, 10, (242, 190, 212)), (13, 5, 10, (226, 160, 190)), (14, 6, 9, (190, 120, 150)),
                         (15, 7, 8, (86, 130, 60))):
        for x in range(lo, hi + 1):
            px(img, x, y, c, wrap=False)
    for x, y in ((7, 9), (8, 9), (7, 10), (8, 10)):
        px(img, x, y, (246, 206, 80), wrap=False)
    px(img, 7, 8, (255, 246, 214), wrap=False)
    return img


def ivy():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    r = rng("ivy")
    greens = [(46, 82, 34), (70, 112, 42), (102, 144, 54), (138, 172, 70)]
    for start in (2, 7, 12):
        x = start
        for y in range(16):
            if 1 < y < 13 and r.random() < 0.4:
                x = max(1, min(14, x + r.choice((-1, 1))))
            elif y >= 13:
                x += (start > x) - (start < x)
            px(img, x, y, (84, 66, 44))
    for _ in range(30):
        x, y = r.randrange(16), r.randrange(16)
        c = r.choice(greens)
        for dx, dy, k in ((0, 0, 1.12), (1, 0, 1.0), (0, 1, 0.92), (1, 1, 0.78), (-1, 0, 0.9)):
            px(img, x + dx, y + dy, shade(c, k))
    return img


# ------------------------------------------------------------------ the table
TEX, BLOCKS = {}, []


def tex(name, img):
    TEX[name] = img
    return name


def add(name, ru, kind, **kw):
    BLOCKS.append(dict(name=name, ru=ru, kind=kind, **kw))


def masonry(name, ru, img, stem=None, forms=("stairs", "slab", "wall"), more=()):
    """A full block and the shapes cut from it. `more` are other looks the world picks between."""
    tex(name, img)
    looks = [name] + [tex(f"{name}_{i}", blend(img, other, f"{name}{i}")) for i, other in enumerate(more, 1)]
    add(name, ru, "cube", tex=name, looks=looks, tool="pickaxe")
    stem = stem or (name[:-1] if name.endswith(("bricks", "tiles")) else name)
    names = {"stairs": ("Ступени", "stairs"), "slab": ("Плита", "slab"), "wall": ("Ограда", "wall")}
    for f in forms:
        add(f"{stem}_{f}", f"{names[f][0]}: {ru.lower()}", f, tex=name, base=name, tool="pickaxe")


WHITE = [(188, 186, 176), (206, 204, 194), (222, 220, 210), (236, 233, 222)]
masonry("white_stone", "Белый камень", rock("white_stone", WHITE, veins=(196, 190, 170)),
        more=[rock(f"white_stone{i}", WHITE, veins=(196, 190, 170)) for i in "bc"])
masonry("white_bricks", "Белые кирпичи", bricks("white_bricks", WHITE, (170, 165, 150), length=16))
masonry("mossy_white_bricks", "Замшелые белые кирпичи", mossed(TEX["white_bricks"], "mwb", 0.3),
        more=[mossed(TEX["white_bricks"], f"mwb{i}", 0.3) for i in "bc"])
pillar_side = field("pillar", WHITE, grain=0.18)
for y in range(16):
    for x in range(16):
        tone(pillar_side, x, y, (1.12, 1.04, 0.9, 0.74)[x % 4])
tex("white_pillar", pillar_side)
tex("white_pillar_top", rings("white_pillar_top", (214, 210, 198), TEX["white_stone"]))
add("white_pillar", "Белая колонна", "pillar", side="white_pillar", end="white_pillar_top", tool="pickaxe")

WARM = [(146, 122, 92), (170, 144, 108), (190, 166, 128), (204, 184, 148)]
masonry("warm_bricks", "Тёплая кладка", bricks("warm_bricks", WARM, (112, 96, 74), course=4, length=8, irregular=True))
masonry("mossy_warm_bricks", "Замшелая тёплая кладка", mossed(TEX["warm_bricks"], "mwarm", 0.32),
        more=[mossed(TEX["warm_bricks"], f"mwarm{i}", 0.32) for i in "bc"])

ANCIENT = [(94, 98, 92), (114, 118, 108), (132, 134, 122), (148, 148, 134)]
masonry("ancient_bricks", "Древние кирпичи", bricks("ancient", ANCIENT, (66, 68, 62)))
masonry("mossy_ancient_bricks", "Замшелые древние кирпичи", mossed(TEX["ancient_bricks"], "manc", 0.38),
        more=[mossed(TEX["ancient_bricks"], f"manc{i}", 0.38) for i in "bc"])
masonry("cracked_ancient_bricks", "Треснувшие древние кирпичи", cracks(TEX["ancient_bricks"], "cracked", 3), forms=())

CRAG = [(124, 126, 124), (152, 153, 148), (176, 175, 167), (200, 198, 188)]
masonry("crag_stone", "Камень белых круч", rock("crag", CRAG, strata=0.14), forms=("stairs", "slab"),
        more=[rock(f"crag{i}", CRAG, strata=0.14) for i in "bc"])
masonry("mossy_crag_stone", "Замшелый камень круч", mossed(TEX["crag_stone"], "mcrag", 0.38), forms=("stairs", "slab"),
        more=[mossed(TEX[f"crag_stone"], f"mcrag{i}", 0.38) for i in "bc"])
LICHEN = [(90, 92, 88), (110, 111, 104), (130, 130, 122)]
masonry("lichen_stone", "Лишайниковый камень", lichen(rock("lichen", LICHEN), "lich"),
        more=[lichen(rock(f"lichen{i}", LICHEN), f"lich{i}") for i in "bc"])
masonry("river_pebbles", "Речная галька", pebbles("pebbles"), forms=("slab",), more=[pebbles("pebblesb"), pebbles("pebblesc")])

masonry("red_tiles", "Красная черепица", shingles("red_tiles", (158, 66, 44)), forms=("stairs", "slab"))
masonry("blue_tiles", "Синяя черепица", shingles("blue_tiles", (58, 88, 122)), forms=("stairs", "slab"))

tex("plaster", plaster("plaster"))
add("plaster", "Штукатурка", "cube", tex="plaster", tool="pickaxe")
tex("timbered_plaster", plaster("timbered", beams=True))
add("timbered_plaster", "Фахверк", "cube", tex="timbered_plaster", tool="axe")
tex("dark_beam", bark("beam", [(66, 46, 30), (84, 58, 38)], (44, 30, 20), gap=5))
tex("dark_beam_top", rings("beam_top", (110, 80, 50), TEX["dark_beam"]))
add("dark_beam", "Тёмная балка", "pillar", side="dark_beam", end="dark_beam_top", tool="axe")

for wood, ru, ru_adj, bark_cols, groove, inner in (
        ("blossom", "цветущего дерева", "цветущего дерева", [(78, 50, 54), (102, 68, 70), (120, 82, 80)], (50, 30, 36), (206, 144, 134)),
        ("goldwood", "златодрева", "златодрева", [(148, 128, 92), (174, 154, 112), (198, 178, 132)], (112, 92, 62), (222, 186, 108))):
    tex(f"{wood}_log", bark(f"{wood}_log", bark_cols, groove))
    tex(f"{wood}_log_top", rings(f"{wood}_top", inner, TEX[f"{wood}_log"]))
    tex(f"{wood}_planks", planks(f"{wood}_planks", inner))
    add(f"{wood}_log", f"Бревно {ru}", "pillar", side=f"{wood}_log", end=f"{wood}_log_top", tool="axe", log=True)
    add(f"{wood}_wood", f"Древесина {ru}", "pillar", side=f"{wood}_log", end=f"{wood}_log", tool="axe", log=True)
    add(f"{wood}_planks", f"Доски {ru_adj}", "cube", tex=f"{wood}_planks", tool="axe", planks=True)
    for f, label in (("stairs", "Ступени"), ("slab", "Плита"), ("fence", "Забор")):
        add(f"{wood}_{f}", f"{label} из {ru}", f, tex=f"{wood}_planks", base=f"{wood}_planks", tool="axe")

tex("blossom_leaves", leafage("blossom_leaves", [(176, 86, 128), (222, 138, 170), (244, 182, 204), (255, 220, 232)],
                              blooms=((252, 214, 228, 255), (226, 150, 110, 255))))
add("blossom_leaves", "Листва цветущего дерева", "leaves", tex="blossom_leaves")
tex("golden_leaves", leafage("golden_leaves", [(160, 112, 28), (206, 156, 40), (236, 194, 62), (255, 228, 116)]))
add("golden_leaves", "Золотая листва", "leaves", tex="golden_leaves", light=4)

tex("blossom_fall", tendrils("blossom_fall", (112, 76, 70), [(214, 122, 160), (244, 178, 200), (255, 222, 234)]))
add("blossom_fall", "Цветочные пряди", "hanging", tex="blossom_fall")
tex("golden_fall", tendrils("golden_fall", (150, 116, 46), [(198, 148, 36), (238, 196, 62), (255, 234, 128)]))
add("golden_fall", "Золотые пряди", "hanging", tex="golden_fall", light=5)
tex("moss_drape", tendrils("moss_drape", (62, 84, 40), [(72, 100, 44), (104, 132, 60), (142, 160, 92)], strands=7))
add("moss_drape", "Лесной мох-бородач", "hanging", tex="moss_drape")

GREEN = [(58, 96, 34), (96, 140, 48), (146, 180, 70)]
tex("river_grass", blades("river_grass", GREEN, 17, 6, 15))
add("river_grass", "Речная осока", "grass", tex="river_grass")
tex("golden_grass", blades("golden_grass", [(128, 104, 36), (184, 152, 52), (232, 204, 92)], 15, 6, 15, heads=((244, 214, 108), 3, 3)))
add("golden_grass", "Золотой ковыль", "grass", tex="golden_grass")
reed = blades("reeds", [(62, 92, 36), (104, 136, 48), (160, 170, 78)], 13, 17, 31, h=32, heads=((110, 70, 36), 3, 5))
tex("reeds_bottom", reed.crop((0, 16, 16, 32)))
tex("reeds_top", reed.crop((0, 0, 16, 16)))
add("reeds", "Камыш", "double", bottom="reeds_bottom", top="reeds_top")
fern = fronds("giant_fern", [(36, 82, 34), (66, 122, 44), (118, 164, 64)])
tex("giant_fern", fern)
add("giant_fern", "Великанский папоротник", "big_plant", tex="giant_fern")
for name, ru, petal, heart, shape in (
        ("starflower", "Звездоцвет", (244, 244, 232), (236, 186, 48), "star"),
        ("sunbell", "Солнечник", (246, 196, 44), (170, 96, 24), "disc"),
        ("moonbell", "Лунный колокольчик", (128, 156, 236), (232, 240, 255), "bell"),
        ("redcrown", "Алый венец", (206, 52, 52), (250, 210, 90), "disc")):
    tex(name, flower(name, petal, heart, shape))
    add(name, ru, "flower", tex=name)
tex("glowcap", glowcaps())
add("glowcap", "Светогриб", "grass", tex="glowcap", light=7)

tex("fallen_petals", litter("petals", [(214, 128, 164), (246, 184, 206), (255, 228, 238)], 30))
add("fallen_petals", "Опавшие лепестки", "carpet", tex="fallen_petals")
tex("golden_litter", litter("gold_litter", [(150, 100, 30), (210, 160, 44), (248, 214, 90)], 34))
add("golden_litter", "Золотой листопад", "carpet", tex="golden_litter")

tex("elven_lantern", lantern_sheet())
add("elven_lantern", "Кованый фонарь", "lantern", tex="elven_lantern", light=15, tool="pickaxe")
tex("red_banner", banner())
add("red_banner", "Алое знамя", "banner", tex="red_banner", tool="axe")
tex("round_door", round_door())
add("round_door", "Круглая дверь", "round_door", tex="round_door", tool="axe")
tex("round_window", round_window())
add("round_window", "Круглое окно", "round_window", tex="round_window", tool="axe", light=10)

add("boulder", "Валун", "boulder", tex="lichen_stone", tool="pickaxe")
tex("mossy_boulder", mossed(TEX["lichen_stone"], "mboulder", 0.46))
add("mossy_boulder", "Замшелый валун", "boulder", tex="mossy_boulder", tool="pickaxe")
add("small_stones", "Россыпь камней", "stones", tex="river_pebbles")
tex("water_lily_pad", lily_pad())
tex("water_lily_bloom", lily_bloom())
add("water_lily", "Кувшинка", "lily", tex="water_lily_pad")
tex("flowering_bush", leafage("flowering_bush", [(46, 78, 32), (72, 110, 42), (112, 146, 56), (150, 176, 80)],
                              blooms=((196, 132, 200, 255), (244, 214, 240, 255)), fill=0.9))
add("flowering_bush", "Цветущий куст", "bush", tex="flowering_bush")
tex("wall_ivy", ivy())
add("wall_ivy", "Плющ", "ivy", tex="wall_ivy")

BY_NAME = {b["name"]: b for b in BLOCKS}
assert len(BY_NAME) == len(BLOCKS), "duplicate block names"


# ------------------------------------------------------------------ models
def t(name):
    return f"{NS}:block/{name}"


def model(name, data):
    put(f"assets/{NS}/models/block/{name}.json", data)


def plate(img_tex, x0, y0, x1, y1, z, w=16, h=16):
    """A thin board against the north side of the block space (a ladder faces away from its wall)."""
    uv = [0, 0, 16, 16]
    return {"textures": {"particle": img_tex, "p": img_tex}, "ambientocclusion": False, "render_type": "minecraft:cutout",
            "elements": [{"from": [x0, y0, z], "to": [x1, y1, z + 1], "faces": {
                "north": {"uv": uv, "texture": "#p"}, "south": {"uv": [16, 0, 0, 16], "texture": "#p"}}}]}


def crossed(img_tex, lo, hi, top):
    faces = lambda: {"uv": [0, 0, 16, 16], "texture": "#cross"}
    rot = {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True}
    return {"ambientocclusion": False, "render_type": "minecraft:cutout", "textures": {"particle": img_tex, "cross": img_tex},
            "elements": [
                {"from": [lo, 0, 8], "to": [hi, top, 8], "rotation": rot, "shade": False, "faces": {"north": faces(), "south": faces()}},
                {"from": [8, 0, lo], "to": [8, top, hi], "rotation": rot, "shade": False, "faces": {"west": faces(), "east": faces()}}]}


def box(x0, y0, z0, x1, y1, z1, tex_key="#all"):
    """Cuboids split on the block grid, so that textures stay at one texel per pixel however large the shape."""
    def spans(a, b):
        cuts = [a] + [c for c in (0, 16) if a < c < b] + [b]
        return list(zip(cuts, cuts[1:]))

    def local(a, b):
        base = 16 * math.floor(a / 16)
        return a - base, b - base

    out = []
    for ax, bx in spans(x0, x1):
        for ay, by in spans(y0, y1):
            for az, bz in spans(z0, z1):
                (u0, u1), (v0, v1), (w0, w1) = local(ax, bx), local(ay, by), local(az, bz)
                side = lambda a, b: {"uv": [a, 16 - v1, b, 16 - v0], "texture": tex_key}
                flat = {"uv": [u0, w0, u1, w1], "texture": tex_key}
                faces = {}
                if ax == x0: faces["west"] = side(w0, w1)
                if bx == x1: faces["east"] = side(16 - w1, 16 - w0)
                if az == z0: faces["north"] = side(16 - u1, 16 - u0)
                if bz == z1: faces["south"] = side(u0, u1)
                if ay == y0: faces["down"] = dict(flat)
                if by == y1: faces["up"] = dict(flat)
                if faces:
                    out.append({"from": [ax, ay, az], "to": [bx, by, bz], "faces": faces})
    return out


# every cuboid stands on the ground or on the cuboid under it: tools/check_blocks.py enforces it
BOULDERS = (
    ((-4, 0, -2, 19, 10, 18), (-1, 10, 1, 15, 17, 14), (2, 17, 3, 11, 20, 11), (14, 0, -6, 22, 6, 4), (-7, 0, 9, 1, 5, 19)),
    ((-6, 0, 1, 16, 13, 17), (1, 0, -5, 21, 8, 9), (-3, 13, 4, 12, 18, 15), (15, 0, 10, 23, 4, 20)),
    ((-2, 0, -4, 17, 8, 20), (1, 8, -1, 19, 14, 13), (4, 14, 1, 14, 18, 10), (-8, 0, -1, -2, 6, 8)),
)
STONES = ((2, 0, 3, 7, 2, 7), (3, 2, 4, 6, 3, 6), (10, 0, 2, 13, 1, 5), (8, 0, 10, 14, 3, 15), (1, 0, 12, 4, 1, 15), (12, 0, 7, 15, 1, 9))


def shaped(name, tex_name, boxes, **extra):
    elements = []
    for b in boxes:
        elements += box(*b)
    model(name, dict({"parent": "minecraft:block/block", "textures": {"particle": t(tex_name), "all": t(tex_name)},
                      "elements": elements}, **extra))


def turned(names):
    return [dict({"model": t(n)}, **({"y": y} if y else {})) for n in names for y in (0, 90, 180, 270)]


def retarget(state_file, old, new):
    with open(f"{VANILLA}/blockstates/{state_file}.json") as f:
        text = f.read()
    return json.loads(text.replace(f"minecraft:block/{old}", f"{NS}:block/{new}"))


def write_block(b):
    name, kind = b["name"], b["kind"]
    state = {"variants": {"": {"model": t(name)}}}
    item = t(name)
    flat = None
    if kind == "cube":
        looks = b.get("looks", [b["tex"]])
        for i, look in enumerate(looks):
            model(f"{name}_{i}" if i else name, {"parent": "minecraft:block/cube_all", "textures": {"all": t(look)}})
        if len(looks) > 1:
            # loose rock may also lie turned any way; masonry keeps its courses
            turns = (0, 90, 180, 270) if "brick" not in name else (0,)
            state = {"variants": {"": [dict({"model": t(f"{name}_{i}" if i else name), "weight": 2 if i == 0 else 1},
                                            **({"y": y} if y else {}))
                                       for i in range(len(looks)) for y in turns]}}
    elif kind == "boulder":
        names = [f"{name}_{i}" if i else name for i in range(len(BOULDERS))]
        for n, boxes in zip(names, BOULDERS):
            shaped(n, b["tex"], boxes)
        state = {"variants": {"": turned(names)}}
    elif kind == "stones":
        shaped(name, b["tex"], STONES, ambientocclusion=False)
        state = {"variants": {"": turned([name])}}
    elif kind == "bush":
        shaped(name, b["tex"], ((1, 0, 1, 15, 10, 15), (3, 10, 3, 13, 14, 13)), render_type="minecraft:cutout_mipped")
        state = {"variants": {"": turned([name])}}
    elif kind == "lily":
        data = {"render_type": "minecraft:cutout", "ambientocclusion": False,
                "textures": {"particle": t(b["tex"]), "p": t(b["tex"]), "f": t("water_lily_bloom")},
                "elements": [{"from": [0, 0.25, 0], "to": [16, 0.25, 16], "faces": {
                    "up": {"uv": [0, 0, 16, 16], "texture": "#p"}, "down": {"uv": [0, 16, 16, 0], "texture": "#p"}}}]}
        rot = {"origin": [5, 0, 5], "axis": "y", "angle": 45, "rescale": False}
        for lo, hi, dirs in (((1, 0, 5), (9, 16, 5), ("north", "south")), ((5, 0, 1), (5, 16, 9), ("west", "east"))):
            data["elements"].append({"from": list(lo), "to": list(hi), "rotation": rot, "shade": False,
                                     "faces": {d: {"uv": [0, 0, 16, 16], "texture": "#f"} for d in dirs}})
        model(name, data)
        state = {"variants": {"": turned([name])}}
        flat = t(b["tex"])
    elif kind == "ivy":
        model(name, plate(t(b["tex"]), 0, 0, 16, 16, 14.8))
        state = {"variants": {f"facing={d}": dict({"model": t(name)}, **({"y": y} if y else {}))
                              for d, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}}
        flat = t(b["tex"])
    elif kind == "pillar":
        tx = {"side": t(b["side"]), "end": t(b["end"])}
        model(name, {"parent": "minecraft:block/cube_column", "textures": tx})
        model(name + "_horizontal", {"parent": "minecraft:block/cube_column_horizontal", "textures": tx})
        state = retarget("oak_log", "oak_log", name)
    elif kind == "stairs":
        tx = {k: t(b["tex"]) for k in ("bottom", "top", "side")}
        for suffix, parent in (("", "stairs"), ("_inner", "inner_stairs"), ("_outer", "outer_stairs")):
            model(name + suffix, {"parent": f"minecraft:block/{parent}", "textures": tx})
        state = retarget("oak_stairs", "oak_stairs", name)
    elif kind == "slab":
        tx = {k: t(b["tex"]) for k in ("bottom", "top", "side")}
        model(name, {"parent": "minecraft:block/slab", "textures": tx})
        model(name + "_top", {"parent": "minecraft:block/slab_top", "textures": tx})
        state = {"variants": {"type=bottom": {"model": t(name)}, "type=top": {"model": t(name + "_top")},
                              "type=double": {"model": t(b["base"])}}}
    elif kind == "wall":
        tx = {"wall": t(b["tex"])}
        for suffix, parent in (("_post", "template_wall_post"), ("_side", "template_wall_side"),
                               ("_side_tall", "template_wall_side_tall"), ("_inventory", "wall_inventory")):
            model(name + suffix, {"parent": f"minecraft:block/{parent}", "textures": tx})
        state = retarget("cobblestone_wall", "cobblestone_wall", name)
        item = t(name + "_inventory")
    elif kind == "fence":
        tx = {"texture": t(b["tex"])}
        for suffix in ("_post", "_side", "_inventory"):
            model(name + suffix, {"parent": f"minecraft:block/fence{suffix}", "textures": tx})
        state = retarget("oak_fence", "oak_fence", name)
        item = t(name + "_inventory")
    elif kind == "leaves":
        model(name, {"parent": "minecraft:block/cube_all", "render_type": "minecraft:cutout_mipped",
                     "textures": {"all": t(b["tex"])}})
    elif kind in ("grass", "flower"):
        model(name, {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout", "textures": {"cross": t(b["tex"])}})
        flat = t(b["tex"])
    elif kind == "double":
        for half, key in (("lower", "bottom"), ("upper", "top")):
            model(f"{name}_{key}", {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout",
                                    "textures": {"cross": t(b[key])}})
        state = {"variants": {"half=lower": {"model": t(name + "_bottom")}, "half=upper": {"model": t(name + "_top")}}}
        flat = t(b["top"])
    elif kind == "big_plant":
        model(name, crossed(t(b["tex"]), -6, 22, 26))
        flat = t(b["tex"])
    elif kind == "hanging":
        # one block of support, two blocks of drape
        data = crossed(t(b["tex"]), 0.8, 15.2, 16)
        for e in data["elements"]:
            e["from"][1], e["to"][1] = -14, 16
        model(name, data)
        state = {"variants": {"tip=false": {"model": t(name)}, "tip=true": {"model": t(name)}}}
        flat = t(b["tex"])
    elif kind == "carpet":
        model(name, {"render_type": "minecraft:cutout", "ambientocclusion": False,
                     "textures": {"particle": t(b["tex"]), "p": t(b["tex"])},
                     "elements": [{"from": [0, 0.25, 0], "to": [16, 0.25, 16], "faces": {
                         "up": {"uv": [0, 0, 16, 16], "texture": "#p"}}}]})
        flat = t(b["tex"])
    elif kind == "lantern":
        for suffix, parent in (("", "template_lantern"), ("_hanging", "template_hanging_lantern")):
            model(name + suffix, {"parent": f"minecraft:block/{parent}", "render_type": "minecraft:cutout",
                                  "textures": {"lantern": t(b["tex"])}})
        state = {"variants": {"hanging=false": {"model": t(name)}, "hanging=true": {"model": t(name + "_hanging")}}}
    elif kind in ("banner", "round_door", "round_window"):
        # facing north means the wall is to the south, so the board lies at the south face
        box = {"banner": (0, -16, 16, 16), "round_door": (-16, -16, 32, 32), "round_window": (-8, -8, 24, 24)}[kind]
        model(name, plate(t(b["tex"]), *box, 14.5 if kind != "round_window" else 15))
        state = {"variants": {f"facing={d}": dict({"model": t(name)}, **({"y": y} if y else {}))
                              for d, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}}
        flat = t(b["tex"])
    put(f"assets/{NS}/blockstates/{name}.json", state)

    if flat:
        put(f"assets/{NS}/models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": flat}})
        item = f"{NS}:item/{name}"
    put(f"assets/{NS}/items/{name}.json", {"model": {"type": "minecraft:model", "model": item}})

    entry = {"type": "minecraft:item", "name": f"{NS}:{name}"}
    pool = {"rolls": 1, "entries": [entry], "conditions": [{"condition": "minecraft:survives_explosion"}]}
    if kind == "slab":
        entry["functions"] = [{"function": "minecraft:set_count", "count": 2, "conditions": [
            {"condition": "minecraft:block_state_property", "block": f"{NS}:{name}", "properties": {"type": "double"}}]}]
    if kind == "double":
        pool["conditions"].append({"condition": "minecraft:block_state_property", "block": f"{NS}:{name}",
                                   "properties": {"half": "lower"}})
    put(f"data/{NS}/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [pool]})


# ------------------------------------------------------------------ tags
def write_tags():
    tags = {}

    def tag(key, name):
        tags.setdefault(key, []).append(f"{NS}:{name}")

    for b in BLOCKS:
        n, k = b["name"], b["kind"]
        wooden = b.get("tool") == "axe"
        if b.get("tool"):
            tag("block/mineable/" + b["tool"], n)
        if k in ("stairs", "slab"):
            group = "stairs" if k == "stairs" else "slabs"
            for root in ("block", "item"):
                tag(f"{root}/{'wooden_' if wooden else ''}{group}", n)
        if k == "wall":
            tag("block/walls", n)
            tag("item/walls", n)
        if k == "fence":
            tag("block/wooden_fences", n)
            tag("item/wooden_fences", n)
        if b.get("log"):
            tag("block/logs_that_burn", n)
            tag("item/logs_that_burn", n)
        if b.get("planks"):
            tag("block/planks", n)
            tag("item/planks", n)
        if k == "leaves":
            tag("block/leaves", n)
            tag("item/leaves", n)
            tag("block/mineable/hoe", n)
        if k == "flower":
            tag("block/small_flowers", n)
            tag("item/small_flowers", n)
    for key, values in tags.items():
        put(f"data/minecraft/tags/{key}.json", {"replace": False, "values": values})


def write_lang():
    for code in ("en_us", "ru_ru"):
        path = f"{R}assets/{NS}/lang/{code}.json"
        with open(path, encoding="utf-8") as f:
            lang = json.load(f)
        lang = {k: v for k, v in lang.items() if not k.startswith(("block.", "itemGroup."))}
        lang[f"itemGroup.{NS}"] = "Eldmark" if code == "en_us" else "Эльдмарк"
        for b in BLOCKS:
            lang[f"block.{NS}.{b['name']}"] = b["name"].replace("_", " ").title() if code == "en_us" else b["ru"]
        put(f"assets/{NS}/lang/{code}.json", lang)


# ------------------------------------------------------------------ java
SOUND = {"pickaxe": "STONE", "axe": "WOOD", None: "GRASS"}


def props(b):
    k = b["kind"]
    p = "BlockBehaviour.Properties.of().setId(BLOCKS.key(name))"
    if k in ("cube", "pillar", "stairs", "slab", "wall", "fence"):
        if b["tool"] == "pickaxe":
            p += ".strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)"
        else:
            p += ".strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()"
    elif k == "leaves":
        p += (".strength(0.2F).sound(SoundType.GRASS).noOcclusion().ignitedByLava().pushReaction(PushReaction.DESTROY)"
              ".isSuffocating((s, l, q) -> false).isViewBlocking((s, l, q) -> false).isRedstoneConductor((s, l, q) -> false)")
    elif k in ("grass", "flower", "double", "big_plant", "hanging"):
        p += ".noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY)"
        if k == "grass" or k == "big_plant":
            p += ".replaceable()"
        if k in ("grass", "flower"):
            p += ".offsetType(BlockBehaviour.OffsetType.XZ)"
    elif k == "boulder":
        p += ".strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion()"
    elif k == "bush":
        p += ".noCollision().instabreak().noOcclusion().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY)"
    elif k == "stones":
        p += ".instabreak().noCollision().sound(SoundType.STONE).pushReaction(PushReaction.DESTROY)"
    elif k == "lily":
        p += ".instabreak().noOcclusion().sound(SoundType.LILY_PAD).pushReaction(PushReaction.DESTROY)"
    elif k == "carpet":
        p += ".strength(0.1F).sound(SoundType.GRASS).noCollision().pushReaction(PushReaction.DESTROY)"
    elif k == "lantern":
        p += ".strength(3.5F).sound(SoundType.LANTERN).noOcclusion().pushReaction(PushReaction.DESTROY)"
    else:
        p += ".strength(0.6F).sound(SoundType.WOOD).noOcclusion().noCollision().pushReaction(PushReaction.DESTROY)"
    if b.get("light"):
        p += f".lightLevel(s -> {b['light']})"
    return p


def construct(b):
    k, p = b["kind"], props(b)
    base = b.get("base", "").upper()
    return {
        "cube": f"new Block({p})",
        "boulder": f"new Block({p})",
        "bush": f"new BushBlock({p}) {{}}",
        "stones": f"new CarpetBlock({p}) {{}}",
        "lily": f"new WaterlilyBlock({p}) {{}}",
        "ivy": f"new LadderBlock({p}) {{}}",
        "pillar": f"new RotatedPillarBlock({p})",
        "stairs": f"new StairBlock({base}.get().defaultBlockState(), {p}) {{}}",
        "slab": f"new SlabBlock({p})",
        "wall": f"new WallBlock({p})",
        "fence": f"new FenceBlock({p})",
        "leaves": f"new TintedParticleLeavesBlock(0.0F, {p})",
        "grass": f"new TallGrassBlock({p}) {{}}",
        "big_plant": f"new TallGrassBlock({p}) {{}}",
        "flower": f"new FlowerBlock(MobEffects.REGENERATION, 6.0F, {p})",
        "double": f"new DoublePlantBlock({p})",
        "hanging": f"new HangingMossBlock({p}) {{}}",
        "carpet": f"new CarpetBlock({p}) {{}}",
        "lantern": f"new LanternBlock({p})",
        # wall hangings reuse the ladder: it faces, needs a wall behind it and falls with that wall
        "banner": f"new LadderBlock({p}) {{}}",
        "round_door": f"new LadderBlock({p}) {{}}",
        "round_window": f"new LadderBlock({p}) {{}}",
    }[k]


def write_java():
    lines = ["package com.eldmark.registry;", "", "import com.eldmark.Eldmark;",
             "import java.util.ArrayList;", "import java.util.List;", "import java.util.function.Function;",
             "import net.minecraft.core.registries.Registries;", "import net.minecraft.network.chat.Component;",
             "import net.minecraft.world.effect.MobEffects;", "import net.minecraft.world.item.BlockItem;",
             "import net.minecraft.world.item.CreativeModeTab;", "import net.minecraft.world.item.Item;",
             "import net.minecraft.world.item.ItemStack;", "import net.minecraft.world.item.PlaceOnWaterBlockItem;", "import net.minecraft.world.level.block.*;",
             "import net.minecraft.world.level.block.state.BlockBehaviour;",
             "import net.minecraft.world.level.material.PushReaction;",
             "import net.minecraftforge.eventbus.api.bus.BusGroup;",
             "import net.minecraftforge.registries.DeferredRegister;",
             "import net.minecraftforge.registries.RegistryObject;", "",
             "/** Written by tools/blocks.py: edit the table there, not this file. */",
             "public final class ModBlocks {",
             "    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, Eldmark.ID);",
             "    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, Eldmark.ID);",
             "    private static final DeferredRegister<CreativeModeTab> TABS =",
             "            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Eldmark.ID);",
             "    private static final List<RegistryObject<Item>> ORDER = new ArrayList<>();", ""]
    for b in BLOCKS:
        lines.append(f'    public static final RegistryObject<Block> {b["name"].upper()} = block("{b["name"]}", name -> {construct(b)});')
    lines = [line.replace(' = block("water_lily"', ' = floating("water_lily"') for line in lines]
    lines += ["",
              "    static {",
              '        TABS.register("eldmark", () -> CreativeModeTab.builder()',
              f'                .title(Component.translatable("itemGroup.{NS}"))',
              "                .icon(() -> new ItemStack(ORDER.get(0).get()))",
              "                .displayItems((parameters, output) -> ORDER.forEach(item -> output.accept(item.get())))",
              "                .build());",
              "    }", "",
              "    private static RegistryObject<Block> block(String name, Function<String, Block> factory) {",
              "        RegistryObject<Block> block = BLOCKS.register(name, () -> factory.apply(name));",
              "        ORDER.add(ITEMS.register(name, () -> new BlockItem(block.get(),",
              "                new Item.Properties().setId(ITEMS.key(name)).useBlockDescriptionPrefix())));",
              "        return block;",
              "    }", "",
              "    /** Placed by using it on water, like a lily pad. */",
              "    private static RegistryObject<Block> floating(String name, Function<String, Block> factory) {",
              "        RegistryObject<Block> block = BLOCKS.register(name, () -> factory.apply(name));",
              "        ORDER.add(ITEMS.register(name, () -> new PlaceOnWaterBlockItem(block.get(),",
              "                new Item.Properties().setId(ITEMS.key(name)).useBlockDescriptionPrefix())));",
              "        return block;",
              "    }", "",
              "    public static void register(BusGroup bus) {",
              "        BLOCKS.register(bus);",
              "        ITEMS.register(bus);",
              "        TABS.register(bus);",
              "    }", "}", ""]
    os.makedirs("src/main/java/com/eldmark/registry", exist_ok=True)
    with open("src/main/java/com/eldmark/registry/ModBlocks.java", "w") as f:
        f.write("\n".join(lines))


if __name__ == "__main__":
    import shutil
    # generated folders are rebuilt whole, so nothing stale stays behind
    for folder in (f"assets/{NS}/textures/block", f"assets/{NS}/models", f"assets/{NS}/blockstates", f"assets/{NS}/items",
                   f"data/{NS}/loot_table/blocks"):
        shutil.rmtree(R + folder, ignore_errors=True)
    os.makedirs(f"{R}assets/{NS}/textures/block", exist_ok=True)
    for name, img in TEX.items():
        img.save(f"{R}assets/{NS}/textures/block/{name}.png")
    for b in BLOCKS:
        write_block(b)
    write_tags()
    write_lang()
    write_java()
    print(len(BLOCKS), "blocks,", len(TEX), "textures")
