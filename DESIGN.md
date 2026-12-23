# Sorting Pipes: design

Status: **design agreed for v1** (2026-11-29, revision 7). In development; builds are versioned (0.3.0 = pipes with bends and a separate T).
Target: Fabric 26.3, for The Farm's **main world** first. It will later be published on Modrinth and CurseForge.
Mod id: `sorting_pipes`; slug `sorting-pipes` (both free on Modrinth on 2026-11-29). **Licence: MPL-2.0** for everything (code and art).

## 1. Goals

- A copper-themed item-transport and sorting system that feels like vanilla Minecraft.
- **Working out how your network behaves is part of the game.** Directional, loopable networks that can clog make routing a puzzle the player solves.
- **Compact builds.** Pipes can run past containers without connecting to them.
- **Few items, one way of interacting.** v1 has **three items** (pipe, T piece, extractor; 0.9.3 adds the switchable extractor, an extractor variant; 0.10.0 adds the 4-way and star pieces, bigger T pieces), and every section's menu follows the same pattern.

## 2. Delivery (decided)

- **Client mod**, for full visuals (models, arrows, animations).
- **Polymer companion**, so players without the mod can use and see pipes. The server sends a resource pack through Polymer AutoHost, which is already running on The Farm.
- All logic is shared and runs on the server. Only presentation differs between the two paths.

## 3. Items (decided)

| Item | Behaviour |
|---|---|
| **Pipe** (straight **or bend**) | **Two ends: one *in*, one *out*,** on any two faces. Opposite ends make a straight pipe; adjacent ends make a bend. **Placing a pipe against the free end of another pipe bends that end round to meet it**, and the new pipe continues the flow. Pipes with both ends connected never change, and parallel lines stay separate. **Right-click (empty hand) reverses** in and out. With redstone in its upgrade slot, it works as a **valve**. |
| **T piece** | One part for joins, splits and container taps. Whether it acts as a bend, T or Y depends on its orientation and the flow directions of the pipes connected to it. Its **outgoing branches can filter** (§5).<br>**Automatic orientation** (like vanilla fences and redstone): while it has **fewer than 3 connections**, it re-orients to connect to pipes or containers placed next to it. **Once it has 3, it locks.** Ties are broken by the face the player clicked when placing it. To re-route a locked T, break it and place it again. <br>**Wrench** (owner, 2026-11-30): each click on a face steps the T through **all 20 shapes** in a fixed cycle for that face's axis (sneak: backwards). Seen down the axis: the 4 **flat** Ts across it, then the 6 with an arm on the axis's **positive** end (4 **corners** going round, then 2 straight), then the 4 with the **run along the axis**, then the 6 with an arm on the **negative** end. Arms that stay keep their flow and filters; a moved arm takes its own along. A wrenched T no longer auto-orients. |
| **4-Way Piece** (`copper_cross_piece`; owner, 2026-12-03; 0.10.0) | A T piece with **four arms** on any 4 of the 6 faces: a **flat cross** (the two faces without an arm are opposite: 3 shapes) or a **3D shape** (the two missing faces are adjacent: 12 shapes), 15 in all. Everything else is the T piece's: each arm IN or OUT (right-click flips the arm nearest the click), exits take turns (**1-4 pips**), per-exit filters with filtered exits first, hub status marks, redstone slot, contents, crafter feeding and pattern tiles, oxidation and waxing. **Adapts like the T**: a new one starts as the flat cross containing the clicked face's axis and the player's look (the T's run + branch, plus the arm opposite the branch), then takes the shape that joins the most neighbouring pipes, T/4-way pieces and containers (ties keep that start); each arm takes its flow from what it joins. While fewer than 4 arms are joined it turns to meet new neighbours; **with 4 it locks**. **Wrench:** each click steps it through **all 15 shapes** in a fixed cycle for the clicked face's axis (sneak: backwards). Seen down the axis, with the ring r0..r3 as for the T: the flat cross in the ring; the 4 with an arm on the axis's positive end and one ring arm missing (going round); the 2 flat crosses containing the axis; the 4 with both axis arms and two neighbouring ring arms missing (going round); the 4 with an arm on the negative end and one ring arm missing. Arms that stay keep their flow and filters; a moved arm takes its own along; a wrenched one stays put. Slots (exit order) are the arms in the order down, up, north, south, west, east. |
| **Star Piece** (`copper_star_piece`; owner, 2026-12-03; 0.10.0) | A hub with **an arm on every face** (6). One shape, so it never turns and the wrench has nothing to do (it says so); otherwise it behaves exactly like the T and 4-way pieces (flip arms, exits take turns with **1-5 pips** (6 if every arm is OUT, which is a conflict), filters, redstone, crafters, oxidation, waxing). Exit order: down, up, north, south, west, east. |
| **Extractor** | Pulls items from an attached container into the network. It has a **filter** (it only extracts matching items, or everything if the filter is empty), **oxidises** and **slows** like the pipes, and accepts redstone in its upgrade slot. **Right-click reverses it**, but **only its links to other extractors** (owner, 2026-12-03; 0.9.3): in a connected line, an extractor fed by another extractor sends its exit back that way, and one with no feed sends its exit to the opposite side (never onto the funnel). **Links to pipes and T pieces are kept**: an extractor whose exit goes into a pipe/T, or that a pipe/T feeds, keeps its exit. That can leave one break in the line (an extractor no longer passing on to the next), which the player turns with the wrench: a smaller fix than re-joining an accidentally reversed pipe link. A lone extractor joined to a pipe doesn't change (it says so). **The wrench steps its exit** round the non-funnel sides. |
| **Switchable Extractor** (owner, 2026-12-03; 0.9.3) | An extractor with a small **on/off switch** (a lever) on its body; everything else is the extractor's (filter, upgrade slot, contents, oxidation and waxing, reversing, wrench). **Switched off, it neither pulls nor passes items on** and shows the grey closed status. It combines with redstone: items move only when it's **switched on and** the redstone rule allows (with dust in its slot: powered = open). Interaction (proposed, 0.9.3): **right-click the switch** toggles it (lever click, the lever flips, knob green = on / grey = off); right-click elsewhere does what an extractor does (reverse), sneak + right-click opens its menu. The switch sits on the first free side of the core (up, north, east, south, west, down; not the funnel, exit or feed), worked out at render time. |

- **No spanner in v1.** Direction flips with a right-click, the menu opens with sneak + right-click, and orientation is set automatically. If cramped builds show unwanted auto-connections, a spanner could come back as an override tool in v1.x.
- **No separate filter pipe or valve.** Filtering is built into the T-branch and extractor menus. Redstone control is an upgrade on any section.
- **Item frames on containers filter** (0.10.6): a container with item frames showing items (any face, either half of a double chest; empty frames don't count) only takes those items. **The exit's own filter wins** (owner, 2026-12-09; 0.10.11: "once the pipe has a filter the frame is ignored and just for display purposes"): an exit (T / 4-way / star arm, or an extractor's exit) with an Allow or Block filter set ignores the frames, which are then only a label (a metals chest with an Allow list of every ingot can wear one ingot in a frame). Only an exit with no filter (a plain pipe, an unfiltered arm or extractor) uses the frames; a junction treats such an arm like an Allow arm (first pass, never overflow). Before 0.10.11 both had to agree, which shrank the filter to the frame's items.
  - Earlier idea, not taken: a frame as a "remote control" that writes the connected exit's filter.

## 4. Flow and routing rules (decided)

- **Placing a pipe** (owner, 2026-11-30):
  1. One end **always faces the clicked block**, with the flow that block decides (pipe end / T arm: the opposite flow; container: into it).
  2. The other end checks the remaining 5 faces, keeps only **live connection points** (container, extractor, pipe or T it can join without clashing), and takes the first of **straight forward, left, right, up, down**.
  3. With no live connection point, it goes **straight forward**, flowing away from where it came from.
- **Existing pieces keep their flow; new pieces adapt** (owner, 2026-11-29). A newly placed pipe or T takes its direction from the pieces it joins. If it can't satisfy all of them, it picks one and shows red, and the player decides what to fix. Placing something never reverses an existing, connected piece.
- Items travel **in the direction of the pipes**. Networks may **loop**: an item keeps moving until it reaches the **first container that accepts it and has room**, and is deposited there.
- **A pipe section offers items to every container it's connected to.** "Connected" is explicit: a T branch or a pipe pointing *into* a container. Passing by isn't enough.
- **T with one input and two outputs (split):** items alternate between the outputs **round-robin**. A branch filter only lets matching items take that branch; items that don't match go to the other branch.
- **T with two inputs and one output (join):** merges flows. **Joins can't filter.** The flow direction decides whether a T is a split or a join.
- **4-way and star pieces** (0.10.0) follow the same rules with more arms: any mix of IN and OUT arms; items leave through the OUT arms **round-robin** in arm order (exit 1, 2, 3...), arms whose filter matches first, then unfiltered arms; a filtered arm never takes a non-matching item. They need at least one IN and one OUT arm (otherwise red).
- **Allow and Block filters** (owner, 2026-12-03; 0.10.5: "each filter reversible... only letting specific items through, or blocking the filtered items and letting anything else through"). Every filter (each OUT arm of a T, 4-way or star; the extractor's and switchable extractor's) has a mode, switched with a toggle on its menu panel and saved per arm in the block entity (`filter_block` bit mask; missing = all Allow, so older saves behave as before):
  - **Allow** (default; the rule above): only the listed items may take that exit, and they try Allow exits first.
  - **Block:** the listed items never take that exit; **anything else treats it as an unfiltered exit** (round-robin with the other unfiltered exits). A Block filter with nothing listed is the same as no filter.
  - Routing order for one item: 1) Allow exits listing it; 2) unfiltered exits and Block exits not listing it. If neither has room it waits (jams) as before.
  - **Extractor:** Allow pulls only the listed items, Block pulls everything except them; empty = everything.
  - Look: Allow-filtered exits show **blue** pips, Block-filtered ones **purple** (0.10.5; purple rather than red-orange so they can't be mistaken for a conflict (red) or a jam (amber)).
- **Container acceptance:** a container behind a **filtered** branch only gets matching items. A container with **no filter accepts anything**, so it works as natural overflow. An unfiltered branch into a container with item frames only gets what the frames show (§3); a filtered branch ignores the frames.
- **Hoppers** (0.9.4). A hopper is a container, so pipes, T pieces and extractors work with it as with a chest:
  - **A hopper whose spout points at a piece pushes into it**, at hopper pace, but only through an **IN end** (pipe IN end, T IN arm, extractor funnel): a pipe only takes items in through its IN end. Pointing at an OUT end, the hopper keeps its items. Worked before 0.9.4 (tested: hopper down and sideways into a pipe, down into a T's IN arm, sideways into a T's IN arm).
  - **An exit into a hopper** (its bowl from above, its sides or its underside) fills it; **an extractor on a hopper** pulls from it. Both worked already.
  - **Placement** (0.9.4 fix): an end placed against a hopper's spout (the hopper pointing at the new piece) is an **IN** end, so the hopper feeds it; before, clicking any container made that end flow into it, which left the hopper pushing at an OUT end. A new T's arm there is IN too, a pipe's loose exit no longer swings round into a hopper that points at it, and a new pipe's exit isn't aimed at one.
  - **Look** (0.9.4, owner: "a model version that plugs into the hopper"): an end facing a hopper's spout gets a **hopper socket** instead of the flange. Above the pipe (spout pointing down) it's a centred collar with a sleeve the 4x4 nozzle sits in (`copper_pipe_hopper_socket`); beside the pipe it's an **offset reducer** (`copper_pipe_hopper_offset`) whose sleeve is centred on the nozzle, 2 px below the pipe's centre, so the two line up. An **exit into any other face of a hopper** gets a short **spout** (`copper_pipe_hopper_spout`): a collar and a 3.5 px nozzle reaching 4 px into the hopper block (into the bowl from above; up to the body, under the bowl's rim, from the side or underneath). Pipes, T arms and extractor exits all use them; an extractor's funnel stays a funnel. Original models using the mod's own copper textures, derived at render time (section 12), no new block states.
- **Capacity and clogging:** each section holds **at most 4 items**; since 0.10.10 (owner, 2026-12-08) aged copper holds as many as it moves per step: exposed 3, weathered 2, oxidised 1 (real capacity, not just the menu). A full section blocks the one before it, so jams back up until the extractors can't push any more. This keeps performance bounded and **lets players clog their own systems**.
- **Red-arrow conflict:** items **stop** at the conflict point.
- **Open pipe end:** items **spill out** as dropped items. If that section has a filter, **only matching items spill**.

## 5. Section menu and upgrades (decided in principle)

Every pipe, T piece and extractor has a small menu, with the same pattern everywhere:
- **Ghost filter slots** (T outgoing branches and extractors): placed items mark what's allowed and aren't used up. Several items per filter.
- **Upgrade slot:** unlike the ghost slots, this takes a **real redstone dust** from your inventory. While it's there, the section reacts to redstone: **powered = open (items move), unpowered = closed (items stop and wait)**. Take the dust out to switch redstone control off and get the dust back. If the section is broken, the dust **drops with it**, so it's never lost. (It works like putting an item in a furnace, not like marking a filter.)
- Later upgrades could use the same slot (ideas only: speed, a counter or comparator output).
- **Contents** (owner, 2026-12-01; 0.9.2; a column since 0.10.3): every menu (pipe, T piece, extractor) shows the items in that section (one slot per item it can hold at its copper stage, the rest drawn as solid pipe), oldest first. You can **take them out** (click, or shift-click into your inventory) to clear a jam, but **not put items in**: the pipe decides what enters, so filters and capacity always hold. The "glass window" on the pipe model is a possible later visual.

- **Hub and panels: every menu** (owner, 2026-12-03; 4-way and star in 0.10.1, replacing 0.10.0's hub diagram with a tab per arm; the T piece, extractors and pipe in 0.10.2: "can probably be retrospectively applied to the other pipe types"). Every end of the piece is shown at once, and menus grow wider rather than taller. A copper **hub** holding the **redstone slot** sits in a narrow middle column; each end gets a **panel** in a left or right column beside it, joined to the hub by a short copper pipe (straight out of the hub's side for a panel level with it, else up / down out of its top or bottom, then across). **Each panel:** a label line (direction and role: "North · exit 2", "Down · in" dimmed; hover for a tooltip: filtered, feeds a crafter, or why there's no filter) with the page buttons side by side at its right end; under it **one row of 6 filter tiles** (the old 3x2 grid turned: same 6 per page, 10 pages, 60 per exit), or a grey strip for an end without a filter; and the **crafter pattern tile** on the panel's outer side, level with the row (only while that exit feeds a crafter). A **blue cap** where the pipe meets the row marks a filtered exit. Inventory below. **Contents column** (owner, 2026-12-03; 0.10.3: "move the contents slots to be vertical and beside the inventory... replace the 'Contents' label with an icon... regain a line of height"): the 4 contents slots stand in a column 6 px right of the player inventory, inventory and column centred together. No text label. **Drawn as a short length of pipe** (owner, 2026-12-03; 0.10.4: "a small pipe end visual and pipe start visual at the top/bottom of the pipe flow stack"): the slots touch, in copper casing along both sides, with a **pipe start** above (a flange with a dark opening, on the "Inventory" label's line; items come in) and an **outlet** below (in the bottom margin, so no extra height; items leave), each with a small chevron pointing down. Items flow down: the **oldest** (next to leave) is at the **bottom**, the newest at the top (only positions changed; slot ids and order are as before). Hovering the start, outlet or casing says "Contents" / "Take items out to clear a jam". All drawn by the mod (0.10.3's end-on pipe icon is gone). Take-only as before. By piece:
  - **T piece** (320 x 184; 206 in 0.10.2): the run goes straight through the hub: arm b (run -) left, arm a (run +) right, level with the hub; the branch (arm c) is the panel under the right one, its pipe going down out of the hub and across. The IN arm shows "Items come in here".
  - **4-way** (320 x 184, 2 panels each side, hub between the rows) and **star** (320 x 206, 3 each side; 0.10.2: 206 / 228): arms placed where they point, seen like an axis gizmo from the front (west and east left / right, north up-right, south down-left, up and down in the middle); the left half go in the left column, each column top to bottom (star: up, west, south on the left; north, east, down on the right).
  - **Extractor and switchable extractor** (320 x 144): the exit panel right (filter row, crafter tile; "No filter" in the empty row), the funnel panel left ("West · funnel", strip "From the container"), and a copper **funnel** on the hub's source side, widening towards it.
  - **Pipe** (224 x 144, no filter): the in end left and the out end right as short strips with a copper arrow along the flow, and the out end's crafter tile when it feeds one.
  **Allow / Block toggle** (0.10.5): every filter panel's label line has a small toggle just left of the page buttons, drawn by the mod: a blue tick (Allow) or a purple no-entry sign (Block); hovering explains the mode ("Allow: only these items go this way" / "Block: everything except these items goes this way"; the extractor's says what it pulls), notes when nothing is listed (the filter is then off) and that clicking switches it. Clicking sends a menu button (id 50 + arm) to the server, which flips the mode and syncs it back. The filtered cap where the pipe meets the row is blue for Allow, purple for Block.
  Sizes: at auto GUI scale a 1920 x 1080 screen is 480 x 270 GUI px and 3440 x 1440 is 573 x 240, so the tallest (star, 206) fits both with room to spare. **Slot ids unchanged** (ghosts arms x 6, upgrade, 36 inventory, contents, pattern tiles); only positions moved. Filters are saved per arm in the block entity (stride 64), never by slot id or position, so saved T, 4-way and star filters keep their places.
- **Crafter pattern tile** (owner, 2026-12-03; 0.9.5): every exit that feeds a crafter (each OUT arm of a T piece on its own, a pipe's exit, an extractor's exit) shows a **copper-framed display tile** with what that crafter's remembered pattern makes (3 glass in a V: a glass bottle x3; planks + sticks: a wooden axe), so the player can see the pipe has picked up the pattern. Hovering shows the item's tooltip, "Crafter pattern" and the pattern (each item with a letter and count, then the 3x3 grid in those letters). **No pattern yet:** the tile shows a grey question mark and explains "fill every unlocked slot of the crafter by hand once" (changing the recipe needs the grid completely refilled). **A pattern that makes nothing:** a red ring-and-slash mark (drawn by the mod) and "doesn't make anything". The result is worked out on the server (recipe manager, as the crafter does) and synced, so it updates while the menu is open. Display only: it can't be taken from, placed into or shift-clicked into, and it's hidden on exits that don't feed a crafter. Placement (0.10.2): on the exit's panel, on its outer side, level with its row (see hub and panels). Its slots come after the contents slots, so no earlier slot id moves. No "forget pattern" action yet (not wanted).

**Opening it:** **sneak + right-click**. A plain **right-click flips direction**.

- **Tools act as an empty hand** (owner, 2026-12-03; 0.9.3): holding an item with nothing of its own to do on a pipe piece (pickaxe, shovel, sword, hoe, shears, sticks, food...), right-click and sneak + right-click work as with an empty hand (flip / toggle the switch / open the menu). Items with their own use keep it: block items (placing, including click-first pipe placement), the wrench, honeycomb, axes, and items that put something against the clicked face (buckets, flint and steel, fire charges, spawn eggs, item frames / paintings, armour stands, boats). The main hand decides; an off-hand item doesn't block it.
- **Considered and dropped (2026-12-03): a vanilla-hopper lock on extractors** (redstone power, e.g. a lever on the furnace, stopping an extractor without the upgrade). The owner decided the redstone dust upgrade covers it, so extractors without the upgrade still ignore redstone.

## 6. Indicators (decided)

| Arrow colour | Meaning |
|---|---|
| Green | Flowing normally (pipes: one dot near the exit; T / 4-way / star out-arms: **pips = round-robin order**, arm 1 gets the first item; 1-3 are small bars, 4-6 (0.10.0) single dots in a zigzag) |
| **Blue** | **Filtered** exit (owner, 2026-11-29); arrives with filters in 0.5.0. Since 0.10.5: an **Allow** filter |
| **Purple** | **Block-filtered** exit (0.10.5): everything except the listed items |
| **Amber/orange** | **Section full and stuck (jammed)** for two steps in a row (0.10.14). Every jammed section turns amber. |
| **Red** | **Direction conflict** with a connected pipe |
| Grey | **Closed** (redstone-gated piece without power, or a switchable extractor switched off) |

- **T, 4-way and star pieces show amber (jammed) and grey (closed) as a mark on the hub**, not on the exit pips, so the exits keep their green / blue (filtered) pips and the filter marks stay visible (owner, 2026-12-01; 0.8.8 / 0.8.9). Red conflict marks both the hub and the pips. Plain pipes and extractors show every status on their exit dot.

- **Smoke puffs** appear **only at the front of a jam**: on a jammed section whose next section downstream *isn't* jammed. That points the player to where the blockage starts.
- All indicators are texture or model swaps, so the Polymer companion can show them too.

## 7. Copper oxidation: throughput (decided)

Pipes and extractors **oxidise over time** through vanilla copper's 4 stages. Each stage lowers the **number of items a section passes per move step** (one step every **8 ticks**, hopper pace):

| Stage | Items per step | About |
|---|---|---|
| Fresh copper | 4 | 10 items/s |
| Exposed | 3 | 7.5 items/s |
| Weathered | 2 | 5 items/s |
| Oxidised | 1 | 2.5 items/s (the same as a hopper) |

- **Honeycomb waxes** a section so it stops ageing. **An axe scrapes** it back a stage, as vanilla copper does.
- **Items remember their copper state** (owner, 2026-11-30), as vanilla copper does: a broken section drops as e.g. "Waxed Exposed Copper Pipe" and places back at that stage. Fresh pieces carry nothing extra, so they stack with crafted ones.
- **Waxing by crafting** (owner, 2026-12-01; 0.9.0): pipe, T piece, 4-way, star or extractor + honeycomb in a crafting grid or **crafter** gives the waxed version, keeping its copper stage, as vanilla waxed copper is crafted. One `minecraft:crafting_transmute` recipe (keeps the input item and its components, adds `sorting_pipes:waxed`); an already-waxed piece doesn't match.

## 8. Recipes (decided)

| Item | Recipe | Makes |
|---|---|---|
| Pipe | 3 copper ingots in a horizontal row | **4** (decided) |
| T piece | 4 copper ingots in a T shape (`###` over a stem under the middle) (owner, 2026-12-01; 0.9.1) | **2** (decided) |
| 4-Way Piece | 5 copper ingots in a cross (` # ` / `###` / ` # `) (owner, 2026-12-03; "copper" read as ingots, as for the T) | 1 (proposed, 0.10.0) |
| Star Piece | the same cross with a pipe in the centre (` # ` / `#P#` / ` # `) (owner, 2026-12-03) | 1 (proposed, 0.10.0) |
| Extractor | pipe on top of a hopper | 1 (decided) |
| Switchable Extractor | lever on top of a pipe on top of a hopper (one column, shaped) (proposed, 0.9.3) | 1 |
| Waxed piece | any piece + honeycomb (crafting_transmute, also in a crafter; the switchable extractor too) | 1 |

## 9. Deferred to v2

- **Automatic junctions** (owner, 2026-11-29: "probably where we want to get to"): pipes join into T and cross shapes when placed next to each other, replacing the separate T piece. Open problems: how filters and the menu work on auto-junctions, and how to **run a pipe past a chest or barrel without connecting**. That's probably the **plumber's spanner**, to toggle a connection. v1 keeps the separate T piece and no automatic joining.

- ~~**Multi-branch pieces**~~: done in 0.10.0 (4-way and star pieces, section 3).
- More upgrade-slot upgrades (§5).

## 10. Open questions

None blocking v1. To settle while building:
- whether "copper pieces" in the T recipe means copper **ingots** (assumed);
- the exact shapes of the menu, models and textures.

## 11. Technical notes (for building)

- **Platform:** Fabric 26.3, Java 25 (the build Mac currently has Java 17; install a JDK 25 toolchain), Fabric API, Polymer 0.18.x for the companion.
- **Single filter check:** an exit is governed by one filter: its own (T-branch / extractor) if set, else the item frames on the container it feeds (§3). Never both.
- **Item movement:** in discrete steps (hopper style), not physics. The 4-item limit per section bounds the work done in each step.
- **Development and testing (owner's rule):** early development happens on the isolated Modrinth instance **"Farm Dev"** (26.3, Fabric loader 0.20.1, Fabric API), in a local single-player world.
  - Builds go only into `~/Library/Application Support/ModrinthApp/profiles/Farm Dev/mods/`.
  - **Don't** use "Farm Upgrade": it's the owner's live-server client, and a test build would stop it joining The Farm.
  - Nothing goes near The Farm until it's ready.
- **Rollout to The Farm** uses the standard flow: clone production → install and test on the clone → promote.

## 12. Block states and appearance (decided 2026-11-30, for 0.8.0)

Measured in-game: the T piece had **24,576** block states, the extractor 8,064 and the pipe 576 (~33k, close to all of
vanilla's 35,723). Cause: every visual detail (flanges, filter pips, status, feed arm) was a block state property, and
properties multiply. Owner's decision: **greatly reduce the use of states**, and design this way from now on.

- **Block states = identity only.** Pipe and extractor: IN + OUT. T piece: orientation (20) + the three arm flows
  (160 states). 4-way (0.10.0): shape (15) + four arm flows (a..d) = **240**; star: six arm flows named after their
  faces, no shape = **64**. Target: well under ~100–200 states per block; count the total before adding any property.
  The 4-way is a little over: shape + one flow per arm is the minimum identity (flows decide neighbours' placement and
  conflicts, so they stay in the state like the T's); 240 is still small (vanilla redstone wire has 1,296).
- **Junction code is shared** (0.10.0): `JunctionBlock` holds the placement, adaptation, conflict, wrench, menu and
  status logic for N arms; `TPieceBlock` / `CrossPieceBlock` / `StarPieceBlock` only list their shapes (`ArmShape`:
  `TShape`, `CrossShape`, the star's one). The T's states, slots, filter storage (stride 64 per arm, now 6 arms) and
  menu slot ids are unchanged, so worlds saved by 0.9.x load as they were (tested with a 0.9.5 world).
- **Block entity = data and fast-changing status** (synced to clients): items, filters, upgrade, wrenched flag,
  status (ok / jammed / closed), oxidation stage, waxed, the switchable extractor's on/off.
- **Appearance is derived, not stored:** flanges, feed arm, conflict (from neighbours) and filter pips / status colour /
  oxidation (from block entity data) come from **one shared server-side function**. The Fabric client draws its result
  at render time; a later Polymer (vanilla-client) version reuses the same function.
- **End caps** (0.9.4): flange, hopper socket, offset socket or hopper spout, chosen per end from the neighbour in `Appearance.endCap`.
- **Research first:** new mechanics get a short pass on established Fabric/Minecraft practice before building.

## 13. Recommended layouts (decided 2026-11-30)

- **Feeding a crafter (the suggested design):** put an **overflow T** just before the crafter. The exit into the
  crafter gets a **filter listing the recipe's ingredients**; the other exit has **no filter** and runs back to
  storage. The T tries the filtered exit first, so anything the crafter has no slot for (that ingredient's slots are
  full) takes the overflow instead of blocking the line, and the other ingredients behind it keep flowing.
  - Lock the crafter's unused slots and fill the grid by hand once (two of each if it's on a clock); pipes then keep
    that pattern (0.8.5). The menu of the piece feeding it shows the pattern's result (0.9.5, section 5). Collect the result with an extractor or a pipe's in end on the crafter's **front** face.
  - Tested 2026-11-30: stick slots full, 20 sticks ahead of 9 planks -> sticks overflowed, all planks reached the crafter.
- **Alternative:** one line per ingredient (no T needed).


## Sleeping pieces (owner, 2026-12-06; 0.10.8)

Storage builds with many extractors kept every blocked extractor retrying every step. A piece now **sleeps** when a step
achieves nothing: blocked (its next item can't move), or an extractor that moved nothing, pulled nothing and is blocked or
empty. It registers the block entities it waits on (pipe: the OUT side; extractor: OUT and its source; T/4-way/star: every
OUT arm; both halves of a double chest) and skips its steps until one of them calls `setChanged` (a mixin on
`BlockEntity.setChanged`), a block beside it changes (`updateShape`), its own contents or state change, or 100-150 ticks
pass (a backstop for changes that aren't reported, such as an item frame). Measured on the dev server (1000 idle
extractors between full barrels): 3.0 ms per tick before, 1.7-2.0 ms after (barrels alone 0.45 ms; 1000 vanilla hoppers
doing the same job 3.6 ms). What's left is Minecraft ticking each block entity at all.

**Decision (owner, 2026-12-06):** the `BlockEntity.setChanged` mixin is **optional** (`required: false`,
`defaultRequire: 0`). If a Minecraft update breaks it, the game still starts and sleeping pieces fall back to looking
again every second (20-30 ticks), with one warning in the log. Because a mixin that fails to attach still adds its
handler method, the check is live: the hook sets a flag when it runs, and the first time a pipe piece calls
`setChanged` (which passes through the hooked method) the mod logs which mode it is in. Tested both ways on the dev
server (hook pointed at a missing method: warning, refills still work on the timer).


## Performance work in 0.10.14 (owner, 2026-12-23: after the 0.10.13 stability release, on its own)

Timed with 1,520 busy pieces (160 lanes) on a test server, before and after; every item ended up in the same place.
1. **Item frame checks:** each side's frames are looked up once per step (`stepFrames`), not per item. Sorting into framed
   containers: about 40% less time.
2. **Jam colour:** the plan was only to hold amber before clearing it, but the trace showed healthy full-speed lines also
   wait every other step (the next piece moves first), so holding would have left them amber. Now a piece is jammed after
   2 stuck steps in a row (`JAM_STEPS`) and amber goes 5 steps after the last jam (`AMBER_HOLD_STEPS`). 40 slow lines sent
   about 45 colour updates per tick before, none after. A piece doesn't sleep until its colour is final.
3. **Filter checks:** `hasFilter` reads `filterMask`, which is compared with the filters once after loading (a pasted piece
   can carry the marks without the filters).
4. **Extractors:** one pass over the source and one transaction per step.
- Overall about 22% less server time in pipes, before counting the updates and redraws saved for players.
- Left alone: spreading steps over different ticks (items would travel more slowly), and taking sleeping pieces out of
  Minecraft's block entity ticking (a big rewrite for a small gain).
