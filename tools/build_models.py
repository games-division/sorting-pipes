"""Write Sorting Pipes block models, blockstates and item model definitions.
Usage: python3 -I build_models.py <assets/sorting_pipes dir>
Base orientation: flow / arm pointing NORTH (-Z). Blockstates rotate it (y for horizontal, x for up/down).
"""
import json, os, sys

A = sys.argv[1]
NS = "sorting_pipes"
for d in ("models/block", "models/item", "blockstates", "items"):
    os.makedirs(f"{A}/{d}", exist_ok=True)

def dump(rel, obj):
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

ROT = {"north": {}, "south": {"y": 180}, "east": {"y": 90}, "west": {"y": 270}, "up": {"x": 270}, "down": {"x": 90}}
dump("models/block/copper_pipe_flange.json", {"textures": TEX, "elements": [rim(0, 2, "north")]})
parts = []  # the core is part of the OUT arm model (so the arrow runs across it)
SUFFIX = {"ok": "", "jammed": "_jammed", "conflict": "_conflict", "closed": "_closed"}
for kind in ("in", "out"):
    for d, rot in ROT.items():
        if kind == "in":
            parts.append({"when": {"in": d}, "apply": {"model": f"{NS}:block/copper_pipe_in", **rot}})
        else:
            for status, suffix in SUFFIX.items():
                parts.append({"when": {"out": d, "status": status}, "apply": {"model": f"{NS}:block/copper_pipe_out{suffix}", **rot}})
        parts.append({"when": {kind: d, f"{kind}_flange": "true"}, "apply": {"model": f"{NS}:block/copper_pipe_flange", **rot}})
dump("blockstates/copper_pipe.json", {"multipart": parts})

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
for n in (1, 2, 3):
    for status in ("ok", "jammed", "conflict", "filtered", "closed"):
        dump(f"models/block/copper_t_arm_out{n}_{status}.json",
             {"textures": {**TEX, "arrow": f"{NS}:block/t_arm_pips{n}_{status}"}, "elements": t_arm("#arrow")})

# Must match dev.sortingpipes.block.TShape: (name, axis, branch); slots A = +axis, B = -axis, C = branch.
POS = {"x": "east", "y": "up", "z": "south"}
NEG = {"x": "west", "y": "down", "z": "north"}
SHAPES = [("x_up", "x", "up"), ("x_down", "x", "down"), ("x_north", "x", "north"), ("x_south", "x", "south"),
          ("y_north", "y", "north"), ("y_south", "y", "south"), ("y_east", "y", "east"), ("y_west", "y", "west"),
          ("z_up", "z", "up"), ("z_down", "z", "down"), ("z_east", "z", "east"), ("z_west", "z", "west")]
dump("models/block/copper_t_hub_conflict.json", {"parent": f"{NS}:block/copper_t_hub",
     "textures": {"hub": f"{NS}:block/pipe_hub_conflict"}})
multipart = [{"when": {"status": "ok|jammed|closed"}, "apply": {"model": f"{NS}:block/copper_t_hub"}},
             {"when": {"status": "conflict"}, "apply": {"model": f"{NS}:block/copper_t_hub_conflict"}}]
for name, axis, branch in SHAPES:
    for slot, d in (("a", POS[axis]), ("b", NEG[axis]), ("c", branch)):
        rot = ROT[d]
        multipart.append({"when": {"shape": name, slot: "in"}, "apply": {"model": f"{NS}:block/copper_t_arm_in", **rot}})
        # Order number of this OUT arm = 1 + number of earlier slots (a, b, ...) that are also OUT.
        earlier = {"a": [], "b": ["a"], "c": ["a", "b"]}[slot]
        combos = [{}]
        for e in earlier:
            combos = [dict(c, **{e: f}) for c in combos for f in ("in", "out")]
        for combo in combos:
            n = 1 + sum(1 for v in combo.values() if v == "out")
            for status in ("jammed", "conflict", "closed"):
                when = {"shape": name, slot: "out", "status": status, **combo}
                multipart.append({"when": when, "apply": {"model": f"{NS}:block/copper_t_arm_out{n}_{status}", **rot}})
            for filtered, look in (("false", "ok"), ("true", "filtered")):
                when = {"shape": name, slot: "out", "status": "ok", f"{slot}_filtered": filtered, **combo}
                multipart.append({"when": when, "apply": {"model": f"{NS}:block/copper_t_arm_out{n}_{look}", **rot}})
        multipart.append({"when": {"shape": name, f"{slot}_flange": "true"}, "apply": {"model": f"{NS}:block/copper_pipe_flange", **rot}})
dump("blockstates/copper_t_piece.json", {"multipart": multipart})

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
    "textures": {**TEX, "hub": f"{NS}:block/pipe_hub", "side": f"{NS}:block/pipe_side", "particle": f"{NS}:block/pipe_hub"},
    "elements": [{"from": [4, 4, 4], "to": [12, 12, 12], "faces": hub_faces}]
                + arms_n + [rotate_y180(e) for e in arms_n] + [rotate_y90(e) for e in arms_n],
}
dump("models/block/copper_t_piece_inventory.json", inv)
dump("items/copper_t_piece.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/copper_t_piece_inventory"}})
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
eparts = []
for d, rot in ROT.items():
    eparts.append({"when": {"in": d}, "apply": {"model": f"{NS}:block/copper_extractor_funnel", **rot}})
    for status, suffix in (("jammed", "_jammed"), ("conflict", "_conflict"), ("closed", "_closed")):
        eparts.append({"when": {"out": d, "status": status}, "apply": {"model": f"{NS}:block/copper_pipe_out{suffix}", **rot}})
    eparts.append({"when": {"out": d, "status": "ok", "filtered": "false"}, "apply": {"model": f"{NS}:block/copper_pipe_out", **rot}})
    eparts.append({"when": {"out": d, "status": "ok", "filtered": "true"}, "apply": {"model": f"{NS}:block/copper_pipe_out_filtered", **rot}})
    eparts.append({"when": {"out": d, "out_flange": "true"}, "apply": {"model": f"{NS}:block/copper_pipe_flange", **rot}})
    # inline feed: a plain inlet arm on the side an upstream pipe pushes into (always pipe-joined: no flange)
    eparts.append({"when": {"feed": d}, "apply": {"model": f"{NS}:block/copper_pipe_in", **rot}})
dump("blockstates/copper_extractor.json", {"multipart": eparts})
dump("models/block/copper_extractor_inventory.json", {
    "parent": "minecraft:block/block",
    "textures": {**TEX, "side": f"{NS}:block/pipe_side", "mouth": f"{NS}:block/funnel_mouth",
                 "arrow": f"{NS}:block/pipe_arm_arrow", "particle": f"{NS}:block/pipe_rim"},
    # funnel facing north (down into a container in the hand view), exit arm pointing south
    "elements": funnel_elements() + [rotate_y180(e) for e in pipe_arm("#arrow", False) + [rim(0, 2, "north")]],
})
dump("items/copper_extractor.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/copper_extractor_inventory"}})

pipe_inv = {
    "parent": "minecraft:block/block",
    "textures": {**TEX, "side": f"{NS}:block/pipe_side", "arrow": f"{NS}:block/pipe_arm_arrow"},
    "elements": pipe_arm("#arrow", False) + [rim(0, 2, "north")]
                + [rotate_y180(e) for e in pipe_arm("#side", True) + [rim(0, 2, "north")]],
}
dump("models/block/copper_pipe_inventory.json", pipe_inv)
dump("items/copper_pipe.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/copper_pipe_inventory"}})
print("models written")
