# Sorting Pipes

Copper pipes that move and sort items, and still feel like Minecraft. Pull items out of chests with extractors, send them along one-way pipes, and split them with T, 4-way and star pieces whose exits each have their own filter. Pipes age like any copper and slow down as they do, unless you wax them. Working out how your network behaves, and unjamming it when it clogs, is part of the game.

Minecraft 26.4 and 26.3 · Fabric · requires Fabric API · install on the server **and** every client.

---

## The blocks

| Block | What it does |
|---|---|
| **Copper Pipe** | Carries items one way. It has two ends, an *in* and an *out*, on any two faces: opposite ends make a straight pipe, neighbouring ends make a bend. |
| **Copper T Piece** | A junction with three arms. Each arm is an *in* or an *out*, so it splits one flow into two or merges two into one. Each exit has its own filter. |
| **4-Way Piece** | The same with four arms: a flat cross, or a 3D shape with two neighbouring sides left open. |
| **Star Piece** | The same with an arm on every side (six). |
| **Copper Extractor** | Sits on a chest, barrel, hopper or other container and pulls items out of it into the pipes. It has a filter, so it can pull only certain items. |
| **Switchable Extractor** | An extractor with a little lever on it: right-click the lever to switch it on and off. |
| **Plumber's Wrench** | A copper tool for turning pipes and junctions into the shape you want, and moving an extractor's exit. |

Every block's item tooltip has a reminder of its controls: **hold Shift** while hovering over it.

---

## Pipes

- **Items go in at the plain end and out at the end with the dot.** A green dot near the out end shows which way it flows.
- **Placing a pipe**: one end always faces the block you clicked. Click a container and the pipe flows into it; click a pipe end or a junction arm and the new pipe joins on and carries the flow onwards. The other end looks for something to join (straight ahead first, then left, right, up, down) and otherwise points straight ahead.
- **Placing against a free pipe end bends that end round** to meet the new pipe. Pipes that are joined at both ends never change, so parallel lines stay separate and a pipe can run right past a chest without connecting to it.
- **Right-click a pipe** (empty hand, or a tool with nothing else to do there such as a pickaxe) to **reverse** it.
- **Sneak + right-click** opens its menu: its status, what it's holding, and the redstone slot.
- An **open end** (pointing at air) spills items out on the ground.
- Pipes plug into hoppers: a hopper pointing into a pipe's in end feeds it, and a pipe pointing into a hopper fills it.
- Pipes connect to chests, barrels, hoppers, furnaces, composters, crafters and other mods' storage.

## T, 4-way and star pieces

- **Each arm is an in or an out.** Right-click an arm to flip it. A piece needs at least one in and one out.
- **New pieces turn to meet their neighbours** until every arm is joined, then they stay put. Placed against a container, the arm into it is an exit, so the piece fills it.
- **Exits take turns.** Items leave through the out arms in order; small pips on each exit show its place in the order (1, 2, 3...).
- **Several inputs share fairly.** A busy input can't keep a junction full and starve the others.
- **Sneak + right-click** opens the menu: the piece in the middle, a filter panel for every arm, what it's holding and the redstone slot.

## Extractors

- **Place one on a container** to pull from it. The funnel side goes on the container; the exit is on another side.
- **Pipes feeding an extractor's side pass straight through it**, so a row of extractors along a row of chests can share one line.
- **Right-click** reverses links to other extractors in a line. Links to pipes and junctions are kept; use the wrench to move the exit.
- **Cauldrons and beehives**: an extractor on a full cauldron or hive fills buckets, bottles and shears that a pipe pushes into it (water, lava, powder snow, honey bottles, honeycomb), and sends the result on.
- **Switchable Extractor**: right-click the lever to switch it on (green knob) or off (grey). Switched off it holds its items and pulls nothing. With redstone dust in its slot as well, it moves items only while switched on **and** powered.

---

## Filters

Every exit of a T, 4-way or star piece, and every extractor, has a filter. Open the menu (**sneak + right-click**) and place items in the exit's filter row: they only mark the item, they aren't used up. Each exit holds up to 60 items across its pages.

Each filter has a switch on its panel:

| Mode | Shown as | Junction exit | Extractor |
|---|---|---|---|
| **Allow** | Blue tick, blue pips | Only the listed items go this way, and they try it first | Pulls only the listed items |
| **Block** | Purple no-entry sign, purple pips | Everything **except** the listed items may go this way | Pulls everything except the listed items |
| (nothing listed) | | Any item may go this way | Pulls everything |

### Where an item goes

At a junction, each item tries:

1. **Allow exits that list it** (taking turns if there are several);
2. otherwise **unfiltered exits, and Block exits that don't list it** (taking turns).

If none of those has room, it waits. An item never takes an Allow exit that doesn't list it, so an unfiltered exit works as **overflow**.

## Item frames on containers

Hang an **item frame showing an item** on a chest, barrel or other container (any side, either half of a double chest) and pipes only put that item into it. Several frames allow several items; an empty frame does nothing.

| The exit feeding the container | What the frames do |
|---|---|
| **Has no filter** (a plain pipe, an unfiltered arm or extractor) | The frames are its filter: only those items go in. On a junction it works like an Allow exit: matching items go there first, and it never takes overflow. |
| **Has a filter** (Allow or Block) | The exit's filter wins and the frames are only a label. A metals chest with an Allow list of every ingot can wear one ingot in a frame. |

---

## Jams and colours

Each section holds a few items (see copper below). When the next section is full, items wait, and a jam backs up the line until the extractors stop pulling. **Smoke puffs** show where a jam starts.

| Colour | Means |
|---|---|
| Green | Flowing |
| Blue | Allow-filtered exit |
| Purple | Block-filtered exit |
| Amber | Jammed: full, and nothing is moving on |
| Red | Direction clash with a joined pipe: items stop here |
| Grey | Closed (no redstone power, or a switchable extractor switched off) |

On junctions, amber and grey show on the hub so the exit pips keep their colours.

**To clear a jam**, open the section's menu: the column of slots beside your inventory shows what it's holding, oldest at the bottom. You can take items out, but not put them in.

---

## Redstone

Every section (pipe, junction or extractor) has a **redstone slot** in the middle of its menu. Put a real **redstone dust** in it and the section moves items **only while powered**: powered is open, unpowered is closed and items wait. Take the dust out to turn redstone control off. If the section is broken, the dust drops with it.

Without dust in the slot, a section ignores redstone.

---

## Copper ageing and waxing

Pipes, junctions and extractors age through the four copper stages, like copper blocks. Older copper moves and holds fewer items:

| Stage | Items per step (and held) | About |
|---|---|---|
| Fresh | 4 | 10 items a second |
| Exposed | 3 | 7.5 items a second |
| Weathered | 2 | 5 items a second |
| Oxidised | 1 | 2.5 items a second (hopper speed) |

- **Honeycomb** on a placed piece waxes it so it stops ageing. You can also craft any piece with honeycomb (in a crafting table or a crafter) to get the waxed version.
- **An axe** takes the wax off, or scrapes an unwaxed piece back a stage.
- **Pieces remember their stage** when broken ("Waxed Exposed Copper Pipe") and place back the same.
- The creative tab has every piece at every stage, waxed and unwaxed.

---

## The Plumber's Wrench

| Right-click | What happens |
|---|---|
| A pipe | Steps it through its shapes around the face you clicked (sneak: backwards) |
| A T piece | Steps it through all 20 shapes (flat, corners, upright) for the face you clicked |
| A 4-way piece | Steps it through all 15 shapes |
| A star piece | Nothing to turn: it already has an arm on every side |
| An extractor | Moves its exit round (sneak: the other way); the funnel stays on its container |

Arms keep their flow and filters as they move. A wrenched junction stops turning to meet new neighbours, so it stays as you set it.

---

## Crafters

Pipes can feed a **crafter**:

1. Lock the crafter slots you don't need and **fill the grid by hand once**. The pipes remember that pattern and fill it slot by slot. To change the recipe, refill every unlocked slot by hand.
2. The menu of the piece feeding it shows a tile with what the crafter makes.
3. Power the crafter (a button, or a clock) and catch the result with a pipe's **in** end on the crafter's **front**.

**Tip:** put an **overflow T** just before the crafter. Give the exit into the crafter an Allow filter of the ingredients, and leave the other exit unfiltered, running back to storage. Anything the crafter has no room for takes the overflow instead of blocking the line.

---

## Putting it together

A simple sorting system:

1. An **input chest** with an **extractor** on it.
2. A **pipe** from the extractor along a row of storage chests.
3. A **T piece** above each storage chest, with its exit into the chest set to **Allow** the items that chest keeps (or leave the exit unfiltered and hang item frames on the chest). The other arm carries on down the line.
4. A last **overflow chest** at the end, with no filter, for everything else.

Drop anything in the input chest and it finds its way home. When a chest fills up, its items carry on to the overflow.

---

## Recipes

Every recipe shows in the recipe book once you have copper ingots (or a hopper, lever or honeycomb for the recipes that use them).

| Result | Recipe | Picture |
|---|---|---|
| **Copper Pipe** ×4 | 3 copper ingots in a row. | ![Copper Pipe recipe](https://raw.githubusercontent.com/games-division/sorting-pipes/main/docs/recipes/copper_pipe-4dacee56.png) |
| **Copper T Piece** ×2 | 3 copper ingots in a row with 1 under the middle. | ![Copper T Piece recipe](https://raw.githubusercontent.com/games-division/sorting-pipes/main/docs/recipes/copper_t_piece-42275ae5.png) |
| **4-Way Piece** | 5 copper ingots in a plus. | ![4-Way Piece recipe](https://raw.githubusercontent.com/games-division/sorting-pipes/main/docs/recipes/copper_cross_piece-67ccdac9.png) |
| **Star Piece** | 4 copper ingots in a plus round a Copper Pipe. | ![Star Piece recipe](https://raw.githubusercontent.com/games-division/sorting-pipes/main/docs/recipes/copper_star_piece-96778e95.png) |
| **Copper Extractor** | A Copper Pipe on top of a hopper. | ![Copper Extractor recipe](https://raw.githubusercontent.com/games-division/sorting-pipes/main/docs/recipes/copper_extractor-943e95e7.png) |
| **Switchable Extractor** | A lever on top of a Copper Pipe on top of a hopper. | ![Switchable Extractor recipe](https://raw.githubusercontent.com/games-division/sorting-pipes/main/docs/recipes/copper_switchable_extractor-d00aba91.png) |
| **Plumber's Wrench** | 4 copper ingots: two at the top corners with a gap between, then two down the middle. | ![Plumber's Wrench recipe](https://raw.githubusercontent.com/games-division/sorting-pipes/main/docs/recipes/copper_wrench-a432f4bc.png) |
| **Waxed piece** | Any pipe, junction or extractor with a honeycomb (keeps its copper stage). | ![Waxed piece recipe](https://raw.githubusercontent.com/games-division/sorting-pipes/main/docs/recipes/waxing-84a23883.png) |

---

## Better together

**Sorting Pipes**, **Mob Breeder** and **Lures** are made to work as one farm. Each stands on its own; together they run the whole job, from the field to the storage chest.

- **Lures + Mob Breeder**: lures call animals in from up to 64 blocks away and walk them through Mob Breeder's one-way gates to the troughs, so grown animals come back from the fields to the breeding pen by themselves. Both read the same key items from their frames.
- **Sorting Pipes + Mob Breeder**: troughs are containers, so pipes keep them fed. Run a line from your farm's storage and give the exit into each trough an Allow filter of that animal's food.
- **Lures + Sorting Pipes**: put a monster's drop in a lure's frame to pull that monster into your trap, catch the loot with a hopper, and pipe it off to sorted chests.

**A farm that runs itself**: lures bring the animals in, pipes fill the troughs, the troughs breed them, and the gates sort the young from the grown.

Licence: MPL-2.0.
