"""Write Sorting Pipes block models, blockstates and item model definitions.
Usage: python3 -I build_models.py <assets/sorting_pipes dir>
Base orientation: flow / arm pointing NORTH (-Z). Blockstates rotate it (y for horizontal, x for up/down).
"""
import json, os, sys

A = sys.argv[1]
NS = "sorting_pipes"
for d in ("models/block", "models/item", "blockstates", "items"):
    os.makedirs(f"{A}/{d}", exist_ok=True)

WRITTEN = {}

# In an item frame, show the piece from above (its top turned to face out of the frame), so its layout reads at a glance.
TOP_DOWN = {"fixed": {"rotation": [-90, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]}}

def item_def(item, inv):
    """Item model: the inventory model, or its aged copy when the item carries sorting_pipes:oxidation (1..3)."""
    model = lambda n: {"type": "minecraft:model", "model": f"{NS}:block/{inv}" + (f"_s{n}" if n else "")}
    dump(f"items/{item}.json", {"model": {"type": "minecraft:select", "property": "minecraft:component",
         "component": f"{NS}:oxidation", "cases": [{"when": n, "model": model(n)} for n in (1, 2, 3)],
         "fallback": model(0)}})

def dump(rel, obj):
    WRITTEN[rel] = obj
    with open(f"{A}/{rel}", "w") as f:
        json.dump(obj, f, indent=2)

# Face UV + rotation so the tube texture's "up" (arrow tip, shading across columns 5..10) follows the tube.
def tube_faces(tex, z0, z1):
    uv = [5, z0, 11, z1]
    return {
        "up":   {"texture": tex, "uv": uv, "rotation": 0},
        "down": {"texture": tex, "uv": uv, "rotation": 180},
        "east": {"texture": tex, "uv": uv, "rotation": 90},
        "west": {"texture": tex, "uv": uv, "rotation": 270},
    }

def rim(z0, z1, outer):
    """Flange 8x8 across, 2 deep. `outer` = the face showing the bore (north or south)."""
    faces = {f: {"texture": "#rim"} for f in ("up", "down", "east", "west", "north", "south")}
    faces[outer] = {"texture": "#end", "uv": [4, 4, 12, 12]}
    return {"from": [4, 4, z0], "to": [12, 12, z1], "faces": faces}

def arm_elements(tex, flange=True):
    """One arm pointing north from the hub edge (z 4) to the block edge (z 0), optionally with a flange."""
    els = [{"from": [5, 5, 0], "to": [11, 11, 4], "faces": tube_faces(tex, 0, 4)}]
    return els + ([rim(0, 2, "north")] if flange else [])

TEX = {"rim": f"{NS}:block/pipe_rim", "end": f"{NS}:block/pipe_end", "particle": f"{NS}:block/pipe_rim"}

# --- Pipe: core + an IN arm + an OUT arm (straight or bend) ----------------------------------
def pipe_arm(tex, inward):
    """IN arm: plain 5 px tube + flange. OUT arm: tube over the arm *and* the core (z 0..11) carrying the arrow."""
    # No flange here: flanges are separate parts, only drawn on ends not joined to another pipe/T.
    if inward:
        return [{"from": [5, 5, 0], "to": [11, 11, 5], "faces": tube_faces(tex, 0, 5)}]
    faces = tube_faces(tex, 0, 11)
    faces["south"] = {"texture": "#side", "uv": [5, 5, 11, 11]}  # back of the core (seen on bends)
    return [{"from": [5, 5, 0], "to": [11, 11, 11], "faces": faces}]

core_faces = {f: {"texture": "#side", "uv": [5, 5, 11, 11]} for f in ("up", "down", "north", "south", "east", "west")}
CORE = {"from": [5, 5, 5], "to": [11, 11, 11], "faces": core_faces}
_unused_core = ({
    "parent": "minecraft:block/block",
    "textures": {**TEX, "side": f"{NS}:block/pipe_side"},
    "elements": [CORE],
})
for kind, inward in (("in", True), ("out", False)):
    # Only the exit (out) arm carries an arrow; the in arm is plain copper (conflict shows on the exit arrow).
    pairs = (("", "pipe_arm_arrow"), ("_jammed", "pipe_arm_jammed"), ("_conflict", "pipe_arm_conflict"), ("_closed", "pipe_arm_closed")) if kind == "out" else (("", "pipe_side"),)
    for suffix, tex in pairs:
        dump(f"models/block/copper_pipe_{kind}{suffix}.json", {
            "textures": {**TEX, "arrow": f"{NS}:block/{tex}", "side": f"{NS}:block/pipe_side"},
            "elements": pipe_arm("#arrow", inward),
        })

dump("models/block/copper_pipe_flange.json", {"textures": TEX, "elements": [rim(0, 2, "north")]})

# --- Hopper ends (0.9.4): drawn instead of the flange on an end facing a vanilla hopper --------------------------
# A hopper's spout is a 4x4 nozzle 4 px long: pointing down it sits at x/z 6..10 under the hopper; pointing sideways it
# sticks out of the side at y 4..8 (centre y 6, 2 px below a pipe's centre). Authored facing north like every part:
# the nozzle comes in through the north face at z -4..0. Pieces poke a little past the block face (z < 0) so the
# nozzle visibly sits in them. Copper textures only (the mod's own pipe_rim / pipe_end / pipe_side).
def box(f, t, tex, end=None, end_uv=None):
    faces = {s: {"texture": tex} for s in ("up", "down", "east", "west", "north", "south")}
    if end:
        faces["north"] = {"texture": end, "uv": end_uv}
    return {"from": f, "to": t, "faces": faces}

# Socket: a hopper above, pointing down at the pipe's end (rotated to face up). A sleeve the nozzle plugs into
# (1.5 px wall round it, 2 px up over the nozzle) on a collar band, like a reducer.
dump("models/block/copper_pipe_hopper_socket.json", {"textures": TEX, "elements": [
    box([4.5, 4.5, -2], [11.5, 11.5, 1], "#rim", "#end", [4.5, 4.5, 11.5, 11.5]),
    box([4, 4, 1], [12, 12, 3], "#rim"),
]})
# Offset socket: a hopper beside the pipe, pointing at it (horizontal facings only, so "down" stays down). The sleeve
# is centred on the nozzle (y 6); a tall collar spans the pipe (y 5..11) and the sleeve, and a short taper eases it
# back into the pipe: an eccentric reducer, so the pipe and the spout visibly line up.
dump("models/block/copper_pipe_hopper_offset.json", {"textures": TEX, "elements": [
    box([4.5, 2.5, -2], [11.5, 9.5, 0], "#rim", "#end", [4.5, 4.5, 11.5, 11.5]),
    box([4, 2, 0], [12, 12, 2], "#rim"),
    box([4.5, 3.5, 2], [11.5, 11.5, 3.5], "#rim"),
]})
# Spout: a pipe's exit into a hopper (its bowl from above, its side or its underside; not where its own nozzle is).
# A collar and a 3.5 px nozzle reaching 4 px into the hopper block: into the bowl from above, up to the hopper's
# body from the side (below the bowl's rim, which starts at y 10) or from underneath.
dump("models/block/copper_pipe_hopper_spout.json", {"textures": {**TEX, "side": f"{NS}:block/pipe_side"}, "elements": [
    box([4, 4, 0], [12, 12, 2], "#rim"),
    {"from": [6.25, 6.25, -4], "to": [9.75, 9.75, 0], "faces": {
        **{s: {"texture": "#side", "uv": [6, 0, 10, 4]} for s in ("up", "down", "east", "west")},
        "north": {"texture": "#end", "uv": [6, 6, 10, 10]}}},
]})
dump("blockstates/copper_pipe.json", {"variants": {"": {"fabric:type": f"{NS}:pipe_node"}}})

# --- T piece ---------------------------------------------------------------------------------
hub_faces = {f: {"texture": "#hub"} for f in ("up", "down", "north", "south", "east", "west")}
dump("models/block/copper_t_hub.json", {
    "parent": "minecraft:block/block",
    "textures": {**TEX, "hub": f"{NS}:block/pipe_hub", "particle": f"{NS}:block/pipe_hub"},
    "elements": [{"from": [4, 4, 4], "to": [12, 12, 12], "faces": hub_faces}],
})
def t_arm(tex):
    """T arm tube from the block edge (z 0) to the hub (z 4); the triangle (rows 3..5) maps to z 1..3."""
    return [{"from": [5, 5, 0], "to": [11, 11, 4], "faces": tube_faces(tex, 2, 6)}]

dump("models/block/copper_t_arm_in.json", {"textures": {**TEX, "side": f"{NS}:block/pipe_side"}, "elements": t_arm("#side")})
for n in range(1, 7):  # exit number 1..6 (T piece up to 3, 4-way up to 4, star up to 6)
    for status in ("ok", "conflict", "filtered", "blocked"):  # jams and closed show on the hub, not the pips
        dump(f"models/block/copper_t_arm_out{n}_{status}.json",
             {"textures": {**TEX, "arrow": f"{NS}:block/t_arm_pips{n}_{status}"}, "elements": t_arm("#arrow")})

dump("models/block/copper_t_hub_conflict.json", {"parent": f"{NS}:block/copper_t_hub",
     "textures": {"hub": f"{NS}:block/pipe_hub_conflict"}})
dump("models/block/copper_t_hub_jammed.json", {"parent": f"{NS}:block/copper_t_hub",
     "textures": {"hub": f"{NS}:block/pipe_hub_jammed"}})
dump("models/block/copper_t_hub_closed.json", {"parent": f"{NS}:block/copper_t_hub",
     "textures": {"hub": f"{NS}:block/pipe_hub_closed"}})
dump("blockstates/copper_t_piece.json", {"variants": {"": {"fabric:type": f"{NS}:pipe_node"}}})

# Inventory model: hub + arms north, south, east (a "T" lying flat).
def rotate_y90(el):
    """Rotate an element 90° clockwise seen from above (north -> east): (x, z) -> (16 - z, x)."""
    (x0, y0, z0), (x1, y1, z1) = el["from"], el["to"]
    xs = sorted([16 - z0, 16 - z1]); zs = sorted([x0, x1])
    faces = {}
    remap = {"north": "east", "east": "south", "south": "west", "west": "north", "up": "up", "down": "down"}
    for f, v in el["faces"].items():
        v = dict(v)
        if f in ("up", "down"):
            v["rotation"] = (v.get("rotation", 0) + 90) % 360
        faces[remap[f]] = v
    return {"from": [xs[0], y0, zs[0]], "to": [xs[1], y1, zs[1]], "faces": faces}

def rotate_y180(el):
    return rotate_y90(rotate_y90(el))

arms_n = arm_elements("#side")
inv = {
    "parent": "minecraft:block/block",
    "display": TOP_DOWN,
    "textures": {**TEX, "hub": f"{NS}:block/pipe_hub", "side": f"{NS}:block/pipe_side", "particle": f"{NS}:block/pipe_hub"},
    "elements": [{"from": [4, 4, 4], "to": [12, 12, 12], "faces": hub_faces}]
                + arms_n + [rotate_y180(e) for e in arms_n] + [rotate_y90(e) for e in arms_n],
}
dump("models/block/copper_t_piece_inventory.json", inv)
item_def("copper_t_piece", "copper_t_piece_inventory")

# --- 4-way and star pieces (0.10.0): the T's parts (hub, arms with pips 1..6), drawn per arm at render time ----------
dump("blockstates/copper_cross_piece.json", {"variants": {"": {"fabric:type": f"{NS}:pipe_node"}}})
dump("blockstates/copper_star_piece.json", {"variants": {"": {"fabric:type": f"{NS}:pipe_node"}}})

def vertical_arm(up):
    """An inventory arm pointing up (or down) with its flange: the tube's shading runs across, like the others."""
    y0, y1 = (12, 16) if up else (0, 4)
    side = {"texture": "#side", "uv": [5, 0, 11, 4]}
    tube = {"from": [5, y0, 5], "to": [11, y1, 11], "faces": {f: dict(side) for f in ("north", "south", "east", "west")}}
    r0, r1 = (14, 16) if up else (0, 2)
    rim_faces = {f: {"texture": "#rim"} for f in ("north", "south", "east", "west", "up", "down")}
    rim_faces["up" if up else "down"] = {"texture": "#end", "uv": [4, 4, 12, 12]}
    return [tube, {"from": [4, r0, 4], "to": [12, r1, 12], "faces": rim_faces}]

flat_arms = arms_n + [rotate_y180(e) for e in arms_n] + [rotate_y90(e) for e in arms_n] + [rotate_y90(rotate_y180(e)) for e in arms_n]
inv_cross = {**inv, "elements": [{"from": [4, 4, 4], "to": [12, 12, 12], "faces": hub_faces}] + flat_arms}
dump("models/block/copper_cross_piece_inventory.json", inv_cross)
item_def("copper_cross_piece", "copper_cross_piece_inventory")
inv_star = {**inv, "elements": inv_cross["elements"] + vertical_arm(True) + vertical_arm(False)}
dump("models/block/copper_star_piece_inventory.json", inv_star)
item_def("copper_star_piece", "copper_star_piece_inventory")
# --- Extractor: funnel on the IN side (towards the container) + a pipe OUT arm ---------------------
def funnel_elements():
    rimf = {f: {"texture": "#rim"} for f in ("up", "down", "east", "west", "south")}
    return [
        # Twice as long as 0.5.0: 3 px per step, the 8x8 step runs into the pipe core.
        {"from": [2, 2, 0], "to": [14, 14, 3], "faces": {**rimf, "north": {"texture": "#mouth", "uv": [2, 2, 14, 14]}}},
        {"from": [3, 3, 3], "to": [13, 13, 6], "faces": {f: {"texture": "#rim"} for f in ("up", "down", "east", "west", "south")}},
        {"from": [4, 4, 6], "to": [12, 12, 9], "faces": {f: {"texture": "#rim"} for f in ("up", "down", "east", "west", "south")}},
    ]

dump("models/block/copper_extractor_funnel.json", {
    "textures": {**TEX, "side": f"{NS}:block/pipe_side", "mouth": f"{NS}:block/funnel_mouth"},
    "elements": funnel_elements(),
})
dump("models/block/copper_pipe_out_filtered.json", {
    "textures": {**TEX, "arrow": f"{NS}:block/pipe_arm_filtered", "side": f"{NS}:block/pipe_side"},
    "elements": pipe_arm("#arrow", False),
})
dump("models/block/copper_pipe_out_blocked.json", {
    "textures": {**TEX, "arrow": f"{NS}:block/pipe_arm_blocked", "side": f"{NS}:block/pipe_side"},
    "elements": pipe_arm("#arrow", False),
})
dump("blockstates/copper_extractor.json", {"variants": {"": {"fabric:type": f"{NS}:pipe_node"}}})
dump("models/block/copper_extractor_inventory.json", {
    "parent": "minecraft:block/block",
    "display": TOP_DOWN,
    "textures": {**TEX, "side": f"{NS}:block/pipe_side", "mouth": f"{NS}:block/funnel_mouth",
                 "arrow": f"{NS}:block/pipe_arm_arrow", "particle": f"{NS}:block/pipe_rim"},
    # funnel facing north (down into a container in the hand view), exit arm pointing south
    "elements": funnel_elements() + [rotate_y180(e) for e in pipe_arm("#arrow", False) + [rim(0, 2, "north")]],
})
item_def("copper_extractor", "copper_extractor_inventory")

# --- Switchable extractor: the extractor's parts + a small lever switch on a free side of the core ----------------
# Authored on the north face of the core (z 5): a 4x4 housing 2 px deep, and a lever pivoting in it, tilted up (on)
# or down (off) by 45 degrees. The knob is green when on, grey when off (DESIGN.md section 6 colours).
def switch_elements(on):
    rot = {"origin": [8, 8, 4], "axis": "x", "angle": 45 if on else -45}
    housing = {"from": [6, 6, 3], "to": [10, 10, 5], "faces": {
        "north": {"texture": "#base", "uv": [6, 6, 10, 10]},
        "up": {"texture": "#base", "uv": [6, 0, 10, 2]}, "down": {"texture": "#base", "uv": [6, 14, 10, 16]},
        "east": {"texture": "#base", "uv": [0, 6, 2, 10]}, "west": {"texture": "#base", "uv": [14, 6, 16, 10]}}}
    rod = {"from": [7.25, 7.25, 1.5], "to": [8.75, 8.75, 4], "rotation": rot, "faces": {
        f: {"texture": "#lever", "uv": [6, 5, 8, 15]} for f in ("up", "down", "east", "west")}}
    knob = {"from": [6.75, 6.75, 0.5], "to": [9.25, 9.25, 2], "rotation": rot, "faces": {
        f: {"texture": "#lever", "uv": [5, 0, 10, 3]} for f in ("north", "up", "down", "east", "west", "south")}}
    return [housing, rod, knob]

for on, look in ((True, "ok"), (False, "closed")):
    dump(f"models/block/copper_extractor_switch_{'on' if on else 'off'}.json", {
        "textures": {**TEX, "base": f"{NS}:block/switch_base", "lever": f"{NS}:block/switch_lever_{look}"},
        "elements": switch_elements(on)})
dump("blockstates/copper_switchable_extractor.json", {"variants": {"": {"fabric:type": f"{NS}:pipe_node"}}})

def rotate_y90_full(el):
    """rotate_y90, also turning an element rotation (x axis -> z axis, origin moved with the element)."""
    out = rotate_y90(el)
    if "rotation" in el:
        r = dict(el["rotation"]); ox, oy, oz = r["origin"]
        r["origin"] = [16 - oz, oy, ox]
        r["axis"] = {"x": "z", "z": "x", "y": "y"}[r["axis"]]
        out["rotation"] = r
    return out

# In the hand: the extractor (funnel north, exit south) with the switch (on) on its east side.
dump("models/block/copper_switchable_extractor_inventory.json", {
    "parent": "minecraft:block/block",
    "display": TOP_DOWN,
    "textures": {**TEX, "side": f"{NS}:block/pipe_side", "mouth": f"{NS}:block/funnel_mouth",
                 "arrow": f"{NS}:block/pipe_arm_arrow", "particle": f"{NS}:block/pipe_rim",
                 "base": f"{NS}:block/switch_base", "lever": f"{NS}:block/switch_lever_ok"},
    "elements": funnel_elements() + [rotate_y180(e) for e in pipe_arm("#arrow", False) + [rim(0, 2, "north")]]
                + [rotate_y90_full(e) for e in switch_elements(True)],
})
item_def("copper_switchable_extractor", "copper_switchable_extractor_inventory")

pipe_inv = {
    "parent": "minecraft:block/block",
    "display": TOP_DOWN,
    "textures": {**TEX, "side": f"{NS}:block/pipe_side", "arrow": f"{NS}:block/pipe_arm_arrow"},
    "elements": pipe_arm("#arrow", False) + [rim(0, 2, "north")]
                + [rotate_y180(e) for e in pipe_arm("#side", True) + [rim(0, 2, "north")]],
}
dump("models/block/copper_pipe_inventory.json", pipe_inv)
item_def("copper_pipe", "copper_pipe_inventory")
# Oxidation copies of every part model: same shape, textures swapped for <texture>_s1/_s2/_s3 (tools/build_oxidation.py).
def textures_of(rel):
    m = WRITTEN.get(rel, {})
    t = {}
    parent = m.get("parent", "")
    if parent.startswith(f"{NS}:block/"):
        t.update(textures_of("models/block/" + parent.split("/", 1)[1] + ".json"))
    t.update(m.get("textures", {}))
    return t

for rel in [r for r in WRITTEN if r.startswith("models/block/") and not r.endswith(tuple(f"_s{n}.json" for n in (1, 2, 3)))]:
    name = rel[len("models/block/"):-len(".json")]
    tex = textures_of(rel)
    for n in (1, 2, 3):
        dump(f"models/block/{name}_s{n}.json", {"parent": f"{NS}:block/{name}",
             "textures": {k: v + f"_s{n}" for k, v in tex.items() if v.startswith(f"{NS}:")}})
print("models written")
