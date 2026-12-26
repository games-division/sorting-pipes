# Changelog

Sorting Pipes for Minecraft 26.4 and 26.3 (Fabric). Requires Fabric Loader 0.20.1+, Fabric API and Java 25.

## 0.10.15 (2026-12-26)
- **Page buttons work on every row again (Minecraft 26.4)**: in the T, 4-way and star menus, only the top row's page buttons responded, so the other exits were stuck on the first of their 10 pages. Filters already saved on later pages were kept. Minecraft 26.3 wasn't affected; its version has the same change to stay in step.

## 0.10.14 (2026-12-24)
Performance:
- **No more amber flicker**: a section now turns amber when it has been full and stuck for two steps in a row, and stays amber until it has been flowing for a couple of seconds. Before, full lines flashed amber on almost every step even when they were moving normally, and each flash made every nearby player's game redraw that area. A line that is slow but still moving steadily now keeps its copper colour.
- **Less work per item**: item frames on a container are looked up once per step instead of for every item, filters are checked faster, and extractors collect a whole step's items in one go. In a busy test build, pipes took about a fifth less server time, and sorting into framed containers about 40% less. Items go to the same places as before.

## 0.10.13 (2026-12-23)
Stability fixes:
- **Item frames are respected straight after loading**: a pipe feeding a framed container across a chunk border now waits until that chunk's item frames have loaded. Before, it could briefly see no frames and let the wrong items in.
- **Filter marks follow the wrench**: turning a T or 4-way piece moved its filters correctly but could leave the blue and purple marks on the wrong exits until the area reloaded.
- **A pipe that can't be drawn no longer crashes the game**: it is left undrawn and the problem is logged.

## 0.10.12 (2026-12-12)
- **New icon.**
- Built for Minecraft 26.4 as well as 26.3.
- **Every recipe shows in the recipe book**: the T, 4-way and star pieces, both extractors, the wrench and pipe waxing are now unlocked in the recipe book once you have copper ingots (or a hopper, lever or honeycomb for the recipes that use them). Before, a recipe only appeared after you had crafted it once by hand.

## 0.10.11 (2026-12-09)
- **An exit's filter now overrides item frames**: when a T, 4-way or star exit (or an extractor) has a filter set, item frames on the container it feeds are only a label and no longer limit what goes in. Before, an item had to match both, so a metals chest with an Allow filter of every ingot and one ingot in a frame only took that one ingot. An exit with no filter still uses the frames as its filter, as before. A Block exit into a framed container now also takes overflow like any other Block exit.
- **Fixed a pipe block occasionally showing no model** (a purple-and-black block) after the game loads its resources. Pipe models were cached in a way the game doesn't allow during loading, and it sometimes failed, mostly with other model mods such as Continuity installed.

## 0.10.10 (2026-12-08)
- **Aged copper holds fewer items**: a section now holds as many items as it moves per step, so fresh copper holds 4, exposed 3, weathered 2 and oxidised 1. The contents column in its menu shows that many slots, and the rest of the column is drawn as solid pipe. Junctions share the smaller space between their inputs, and an inline extractor fills up to half of it (at least 1). A section that ages while full keeps what it holds and lets it drain.

## 0.10.9 (2026-12-08)
- **Every copper stage in creative**: the Sorting Pipes creative tab lists each piece fresh, exposed, weathered and oxidised, plus the waxed version of each.
- **Fixed a crash placing a T, 4-way or star piece**: placing one where it turned its arms away from the block you clicked (for example with containers all round it) could crash the game. A new piece now always keeps one in arm: if every arm meets a container, the arm towards the face you clicked (or another arm) comes in and the rest fill the containers. A piece that turns to join new pipes also no longer loses its last in arm.

## 0.10.8 (2026-12-06)
- **Idle pieces sleep**: a pipe, T or extractor that can't move anything (the container ahead is full, the chest an extractor pulls from is empty, the pipe ahead is jammed) stops retrying and waits until that container or pipe changes, then carries on straight away. Large storage builds (a barrel kept topped up from a stack of chests by extractors) cost about a third less server time when idle. A sleeping piece still looks again every 5 to 7.5 seconds, in case a change wasn't reported. The small hook that reports container changes is optional: if a future Minecraft version breaks it, the mod logs a warning and sleeping pieces look again every second instead. Jam smoke from a sleeping piece is only sent when a player is within 32 blocks.

## 0.10.7 (2026-12-06)
- **T, 4-way and star pieces placed on a container fill it**: placing a piece against a chest, barrel or other container makes the arm into it an out arm (the arm opposite comes in), and any arm that meets a container starts as an out arm.
- **Pieces in item frames are shown from above**, so a pipe, T, 4-way or star piece in a frame shows its layout at a glance.

## 0.10.6 (2026-12-06)
- **Item frames filter containers**: hang an item frame showing an item on a chest (or any container, on any side, either half of a double chest) and pipes only put that item into it. Several frames allow several items; an empty frame does nothing. On a T, 4-way or star piece, an exit into a framed container works like an Allow filter: matching items go there first, and it never gets overflow.
- **Junctions blend their inputs**: a T, 4-way or star piece with several incoming pipes now shares its space between them (round robin by item), so a busy input can no longer keep the piece full and starve the others. Two busy inputs come out 1:1 at full speed.

## 0.10.5 (2026-12-03)
- Every filter can be switched between **Allow** (only the listed items go this way) and **Block** (everything except them). A blue tick or a purple no-entry sign on each filter panel shows which.

## 0.10.0 to 0.10.4 (2026-12-03)
- New **4-way piece** (5 copper ingots in a plus) and **star piece** (4 copper ingots around a pipe). Like the T piece, each arm can be an in or an out, with filters, redstone and crafter support. The 4-way piece adapts its shape and can be rotated with the wrench.
- New menu layout: the piece is drawn in the middle with a filter panel for each arm, and every arm is shown at once.
- A section's contents are shown as a short column of pipe beside the inventory.

## 0.9.3 to 0.9.5 (2026-12-03)
- New **switchable extractor** (lever, pipe and hopper): a lever on its side turns it on and off.
- Tools with nothing to do on a pipe (pickaxe, sword, shears...) act like an empty hand.
- Reversing an extractor keeps its links to pipes and T pieces; only extractor-to-extractor links turn round.
- Pipe ends plug into a hopper's spout, and a hopper pointing into a pipe end feeds it.
- Menus show the pattern of a crafter each exit feeds (what it will make).

## 0.9.0 to 0.9.2 (2026-12-01)
- Wax pipes, T pieces and extractors by crafting them with honeycomb (in a crafter too); the copper stage is kept.
- T piece recipe: 4 copper ingots (3 across, 1 under the middle) makes 2.
- Menus show what a section is holding (up to 4 items); take them out to clear a jam.
- T piece hubs show amber when jammed and grey when closed by redstone.

## 0.8.0 to 0.8.9 (2026-11-30)
- **Copper oxidation**: sections age through the four copper stages and move fewer items per step (4 down to 1). Wax with honeycomb; scrape with an axe. Items remember their copper stage.
- Pipes push into cauldrons and beehives like a dispenser: buckets, bottles and shears are filled, and an extractor on the far side catches the result.
- Crafter support: pipes fill a crafter's remembered pattern slot by slot, and extractors facing a crafter take a whole craft at once.
- The wrench steps a T piece through all 20 shapes (corners included) and moves an extractor's exit.
- Right-click reverses a whole connected line of extractors.
- In-game control hints (hold Shift on an item's tooltip).

## 0.7.0 to 0.7.8 (2026-11-29 to 2026-11-30)
- **Redstone upgrade slot**: with redstone dust in it, a section moves items only while powered.
- **Copper wrench**: rotates pipes and T pieces round the clicked face.
- Smarter placement: a new pipe faces the clicked block and joins the best neighbouring connection.
- Pipes connect to composters and to other mods' item storage.
- Inline extractors: fed from the side, they pass items through a line.

## 0.4.0 to 0.6.7 (2026-11-29)
- Items move through pipes and T pieces; T exits take turns (shown as pips).
- **Copper extractor**: pulls items out of an attached container.
- Filters on T piece exits and extractors, with paged filter panels.

## 0.3.0 to 0.3.6 (2026-11-29)
- Two-ended pipes with bends, auto-orienting T pieces, flow arrows, and right-click to reverse.
