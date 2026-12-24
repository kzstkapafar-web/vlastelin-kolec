"""Reads the block models the way the game does: checks every Eldmark block and exports the shapes for Render.java.

    python3 tools/models.py <vanilla assets/minecraft folder>              check only
    python3 tools/models.py <vanilla assets/minecraft folder> out.txt      check and export
"""
import json, math, os, re, sys
from PIL import Image

MOD = "src/main/resources/assets/eldmark"
DATA = "src/main/resources/data/eldmark"
VAN = sys.argv[1]
ERRORS = []


def error(msg):
    ERRORS.append(msg)


def path(ref, kind, ext):
    ns, _, name = ref.rpartition(":")
    return os.path.join(MOD if ns == "eldmark" else VAN, kind, name + ext)


def load(ref, kind="models"):
    p = path(ref, kind, ".json")
    if not os.path.exists(p):
        error(f"missing {kind} file for {ref}")
        return {}
    with open(p) as f:
        return json.load(f)


def resolve(ref):
    """Textures and elements after following parents; nearer files win."""
    textures, elements, seen = {}, None, set()
    while ref and not ref.startswith(("builtin/", "minecraft:builtin/", "minecraft:item/generated")):
        if ref in seen:
            error(f"parent loop at {ref}")
            break
        seen.add(ref)
        m = load(ref if ":" in ref else "minecraft:" + ref)
        for k, v in m.get("textures", {}).items():
            textures.setdefault(k, v["sprite"] if isinstance(v, dict) else v)
        if elements is None:
            elements = m.get("elements")
        ref = m.get("parent")
    return textures, elements or []


def texture_of(textures, key, where):
    seen = set()
    while key.startswith("#"):
        if key in seen or key[1:] not in textures:
            error(f"{where}: unresolved texture {key}")
            return None
        seen.add(key)
        key = textures[key[1:]]
    key = key if ":" in key else "minecraft:" + key
    p = path(key, "textures", ".png")
    if not os.path.exists(p):
        error(f"{where}: missing texture {key}")
        return None
    return p


def corners(face, f, t):
    """Top-left corner and the two edges of a face, seen from outside."""
    x0, y0, z0 = f
    x1, y1, z1 = t
    return {
        "north": ((x1, y1, z0), (x0 - x1, 0, 0), (0, y0 - y1, 0)),
        "south": ((x0, y1, z1), (x1 - x0, 0, 0), (0, y0 - y1, 0)),
        "west": ((x0, y1, z0), (0, 0, z1 - z0), (0, y0 - y1, 0)),
        "east": ((x1, y1, z1), (0, 0, z0 - z1), (0, y0 - y1, 0)),
        "up": ((x0, y1, z0), (x1 - x0, 0, 0), (0, 0, z1 - z0)),
        "down": ((x0, y0, z1), (x1 - x0, 0, 0), (0, 0, z0 - z1)),
    }[face]


def auto_uv(face, f, t):
    x0, y0, z0 = f
    x1, y1, z1 = t
    return {"north": [16 - x1, 16 - y1, 16 - x0, 16 - y0], "south": [x0, 16 - y1, x1, 16 - y0],
            "west": [z0, 16 - y1, z1, 16 - y0], "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0],
            "up": [x0, z0, x1, z1], "down": [x0, 16 - z1, x1, 16 - z0]}[face]


def turn(p, axis, angle, origin, rescale):
    v = [p[i] - origin[i] for i in range(3)]
    a = math.radians(angle)
    c, s = math.cos(a), math.sin(a)
    i, j = {"x": (1, 2), "y": (2, 0), "z": (0, 1)}[axis]
    v[i], v[j] = v[i] * c - v[j] * s, v[i] * s + v[j] * c
    if rescale:
        v[i] /= abs(c)
        v[j] /= abs(c)
    return [v[k] + origin[k] for k in range(3)]


def quads(variant, where):
    """[texture, shade, tinted, origin, u edge, v edge, uv] for one blockstate variant, in block units."""
    textures, elements = resolve(variant["model"])
    if not elements:
        error(f"{where}: model {variant['model']} has no shape")
    out = []
    for e in elements:
        f, t = e["from"], e["to"]
        if any(c < -16 or c > 32 for c in f + t) or any(f[i] > t[i] for i in range(3)):
            error(f"{where}: element {f} {t} outside what the game accepts")
        for face, spec in e["faces"].items():
            tex = texture_of(textures, spec["texture"], where)
            if not tex:
                continue
            uv = spec.get("uv") or auto_uv(face, f, t)
            if any(c < 0 or c > 16 for c in uv):
                error(f"{where}: uv {uv} leaves the texture")
            o, u, v = corners(face, f, t)
            pts = [list(o), [o[i] + u[i] for i in range(3)], [o[i] + v[i] for i in range(3)]]
            r = e.get("rotation")
            if r:
                pts = [turn(p, r["axis"], r["angle"], r["origin"], r.get("rescale", False)) for p in pts]
            # the blockstate turns the whole model clockwise seen from above
            for axis, key in (("x", "x"), ("y", "y")):
                if variant.get(key):
                    pts = [turn(p, axis, -variant[key], (8, 8, 8), False) for p in pts]
            o = [c / 16 for c in pts[0]]
            u = [pts[1][i] / 16 - o[i] for i in range(3)]
            v = [pts[2][i] / 16 - o[i] for i in range(3)]
            if sum(c * c for c in u) < 1e-9 or sum(c * c for c in v) < 1e-9:
                continue
            out.append((tex, 1 if e.get("shade", True) else 0, 1 if "tintindex" in spec else 0, o, u, v, uv))
    return out


def variants_of(block, state):
    """The weighted list of looks of a block in a given state ({property: value})."""
    ns, name = block.split(":")
    data = load(block, "blockstates")

    def match(cond):
        if "OR" in cond:
            return any(match(c) for c in cond["OR"])
        if "AND" in cond:
            return all(match(c) for c in cond["AND"])
        return all(state.get(k) in str(v).split("|") for k, v in cond.items())

    if "multipart" in data:
        parts = [p["apply"] for p in data["multipart"] if "when" not in p or match(p["when"])]
        return [[p[0] if isinstance(p, list) else p for p in parts]]
    for key, value in data.get("variants", {}).items():
        wanted = dict(kv.split("=") for kv in key.split(",") if kv)
        if all(state.get(k, v) == v for k, v in wanted.items()):
            looks = value if isinstance(value, list) else [value]
            return [[look] for look in looks for _ in range(look.get("weight", 1))]
    error(f"{block}: no variant for {state}")
    return []


def supported_shape(boxes):
    """Indices of cuboids that neither reach the ground nor touch something that does."""
    held = {i for i, (f, t) in enumerate(boxes) if f[1] <= 0}
    grew = True
    while grew:
        grew = False
        for i, (f, t) in enumerate(boxes):
            if i in held:
                continue
            for j in list(held):
                g, h = boxes[j]
                overlap = [min(t[k], h[k]) - max(f[k], g[k]) for k in range(3)]
                if min(overlap) >= 0 and sum(o > 0 for o in overlap) >= 2:
                    held.add(i)
                    grew = True
                    break
    return [i for i in range(len(boxes)) if i not in held]


def check():
    java = open("src/main/java/com/eldmark/registry/ModBlocks.java").read()
    names = re.findall(r'(?:block|floating)\("(\w+)"', java)
    langs = {c: json.load(open(f"{MOD}/lang/{c}.json")) for c in ("en_us", "ru_ru")}
    used = set()
    for n in names:
        for p in (f"{MOD}/blockstates/{n}.json", f"{MOD}/items/{n}.json", f"{DATA}/loot_table/blocks/{n}.json"):
            if not os.path.exists(p):
                error(f"{n}: no {p}")
        for code, lang in langs.items():
            if f"block.eldmark.{n}" not in lang:
                error(f"{n}: no {code} name")
        state = json.load(open(f"{MOD}/blockstates/{n}.json"))
        entries = list(state.get("variants", {}).values()) + [p["apply"] for p in state.get("multipart", [])]
        for entry in entries:
            for v in entry if isinstance(entry, list) else [entry]:
                used.add(v["model"])
                quads(v, n)
                _, elements = resolve(v["model"])
                if any(k in n for k in ("boulder", "stones", "bush")):
                    loose = supported_shape([(e["from"], e["to"]) for e in elements])
                    if loose:
                        error(f"{n}: cuboids {loose} of {v['model']} float")
        item = load(f"{MOD}/items/{n}.json") if False else json.load(open(f"{MOD}/items/{n}.json"))
        ref = item["model"]["model"]
        used.add(ref)
        textures, _ = resolve(ref)
        for key in textures:
            texture_of(textures, "#" + key, n + " item")
    for root, _, files in os.walk(f"{MOD}/models"):
        for f in files:
            ref = "eldmark:" + os.path.relpath(os.path.join(root, f[:-5]), f"{MOD}/models").replace(os.sep, "/")
            if ref not in used:
                error(f"model nobody uses: {ref}")
    painted = set()
    for root, _, files in os.walk(f"{MOD}/models"):
        for f in files:
            painted |= set(re.findall(r'eldmark:block/(\w+)', open(os.path.join(root, f)).read()))
    for f in os.listdir(f"{MOD}/textures/block"):
        if f[:-4] not in painted:
            error(f"texture nobody uses: {f}")
    return names


# ------------------------------------------------------------------ export for the renderer
GRASSY = {"SHORT_GRASS", "TALL_GRASS", "FERN", "LARGE_FERN", "BUSH", "GRASS"}


def mats():
    src = open("src/main/java/com/eldmark/geo/Mat.java").read()
    body = src.split("public enum Mat {")[1].split(";")[0]
    body = re.sub(r"//.*", "", body)
    return re.findall(r"([A-Z][A-Z_]+)\(", body)


VANILLA_ID = {"GRASS": "grass_block", "MOSS": "moss_block", "COBBLE": "cobblestone", "MOSSY_COBBLE": "mossy_cobblestone",
              "SNOW": "snow_block", "SNOW_LAYER": "snow", "OXEYE": "oxeye_daisy", "AZURE": "azure_bluet",
              "PETALS": "pink_petals", "BERRY": "sweet_berry_bush"}
VANILLA_STATE = {"grass_block": {"snowy": "false"}, "podzol": {"snowy": "false"}, "snow": {"layers": "1"},
                 "pink_petals": {"facing": "north", "flower_amount": "4"}, "sweet_berry_bush": {"age": "2"}}


def state_of(mat, names):
    """(block id, state, list of extra states for the upper half)."""
    if mat.startswith("IVY_"):
        return "eldmark:wall_ivy", {"facing": mat[4:].lower()}
    lower = mat.lower()
    if lower in names:
        state = {"tip": "true", "axis": "y"}
        if mat == "REEDS":
            state["half"] = "lower"
        return "eldmark:" + lower, state
    name = VANILLA_ID.get(mat, lower)
    state = dict(VANILLA_STATE.get(name, {}))
    if "log" in name or "wood" in name:
        state["axis"] = "y"
    if mat in ("TALL_GRASS", "LARGE_FERN", "LILAC"):
        state["half"] = "lower"
    return "minecraft:" + name, state


SHOWCASE = {"stairs": {"facing": "east", "half": "bottom", "shape": "straight"}, "slab": {"type": "bottom"},
            "wall": {"up": "true", "east": "low", "west": "low", "north": "none", "south": "none"},
            "fence": {"east": "true", "west": "true", "north": "false", "south": "false"},
            "lantern": {"hanging": "false"}, "banner": {"facing": "south"}, "round_door": {"facing": "south"},
            "round_window": {"facing": "south"}, "reeds": {"half": "lower"}}


def export(out, names):
    lines, textures = [], {}

    def tex(p):
        textures.setdefault(p, len(textures))
        return textures[p]

    def emit(key, block, state):
        looks = variants_of(block, state)
        lines.append(f"KEY {key} {len(looks)}")
        for look in looks:
            qs = []
            for v in look:
                qs += quads(v, key)
            lines.append(f"LOOK {len(qs)}")
            for t, shade, tint, o, u, v, uv in qs:
                nums = " ".join(f"{c:.5f}" for c in (*o, *u, *v, *uv))
                lines.append(f"Q {tex(t)} {shade} {tint} {nums}")

    for m in mats():
        if m in ("AIR", "WATER", "WATER_FALL"):
            continue
        block, state = state_of(m, names)
        emit(m, block, state)
        if state.get("half") == "lower":
            emit(m + "^", block, dict(state, half="upper"))
    for n in names:
        kind = next((k for k in SHOWCASE if n == k or n.endswith("_" + k)), None)
        state = dict(SHOWCASE.get(kind, {"tip": "true", "axis": "y"}))
        if n == "elven_lantern":
            state = {"hanging": "false"}
        emit("@" + n, "eldmark:" + n, state)
        if n == "reeds":
            emit("@reeds^", "eldmark:reeds", {"half": "upper"})
        if n == "elven_lantern":
            emit("@elven_lantern_hanging", "eldmark:elven_lantern", {"hanging": "true"})
    head = [f"TEX {i} {p}" for p, i in sorted(textures.items(), key=lambda kv: kv[1])]
    with open(out, "w") as f:
        f.write("\n".join(head + lines) + "\n")


if __name__ == "__main__":
    names = check()
    if len(sys.argv) > 2:
        export(sys.argv[2], set(names) and names)
    seen = sorted(set(ERRORS))
    print(f"{len(names)} blocks checked, {len(seen)} problems")
    for e in seen[:40]:
        print("  " + e)
    sys.exit(1 if seen else 0)
