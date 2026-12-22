Better MCA

**Your MCA villages now live, work, talk and grow over generations.** Real jobs, aging, graves, family trees and villages that grow from hamlet to metropolis.

An addon for **MCA Reborn** (1.20.1 Fabric/Forge, 1.21.1 and 26.2 Fabric/NeoForge). Singleplayer and multiplayer.

This branch holds the 1.20.1 sources.

## Features

### ⚒️ Real jobs

Hire a jobless adult from the **Job** tab of their menu. Each job has its own workstation and outfit:

*   **Farmer**, **Lumberjack**, **Fisher**, **Breeder**, **Baker**, **Blacksmith**, **Doctor**, **Teacher**
*   **Miner** and **Cook** _(new)_
*   **Guard** and **Archer** (MCA's defenders)

10 workstations with unique models: Seed Shed, Chopping Block, Fish Stall, Feeding Trough, Bread Oven, Forge, Apothecary Table, School Desk, Miner's Cart, Cooking Pot. Villagers work in their zone, store their output in their workstation right away, rise from **Apprentice** to **Master** (new trades at each level) and **retire** in old age.

*   The **Lumberjack** needs an axe, clears leaves, picks up saplings and sticks, and replants.
*   The **Blacksmith** repairs tools, weapons and armor; villagers bring their worn gear.
*   The **Baker** fetches wheat from the farmer, the **Teacher** produces XP bottles during class.
*   Animated work poses, and jobs keep working at any time speed.

### 💬 Villagers talk

*   Villagers chat with each other in your chat, with their head next to their name.
*   Real topics (weather, work, taxes, family, you) and ~280 job-specific lines.
*   Witnesses react to fights, thefts, deaths and births.
*   Marriages respect each villager's orientation.

### 🏛️ Living villages

*   Five ranks, from **Hamlet** to **Metropolis**, with a redesigned village screen.
*   Building quality, new buildings (Town Hall, Market, Chapel, School, Theater).
*   Edit the **Blueprint**: add or remove buildings, rescan the village, restrict access to titled players.
*   Treasury with a full log of deposits and withdrawals, weekly taxes, decrees and justice.
*   **Market day**: sell your goods through barrels, check the price list, enjoy 20% off trades and a rare offer from each villager, and meet wandering merchants.
*   Happiness and illness for every villager.

### ⏳ Generations & graves

*   Villagers age visibly (white hair, bent back, cane), retire and pass away.
*   Choose the time speed: one Minecraft day = a day, week, month, season or year.
*   Graves with portrait, name, job and dates: wooden cross, stele or marble tomb (all craftable).
*   Resurrected villagers keep a record of their past lives.

### 🌳 Family tree

*   Portraits, unlimited distance, no crossing lines, search by first name.
*   Deceased villagers stay in the tree. Surnames passed down to children.

### 📱 Phone

*   Your own number, photos, gallery, sharing, printed photos (placeable on any surface).

### 🎒 Also

*   Multi-floor houses count as one home.
*   An illustrated **book about happiness** given at the start, with its own advancement.
*   A **Better MCA** creative tab.

**Languages:** English, French, German, Spanish, Italian, Polish, Brazilian Portuguese, Russian.

## Commands

*   `/surname [name]`: see or set your surname. `/surname fill` (op) for existing worlds.
*   `/villagetitle` (op): force a title on the nearest village.
*   `/villagerank <hamlet|village|town|city|metropolis>` (op): set the rank of the village you're in (it can drop back if prestige is too low).
*   `/villagemarket` (op): sell the Market stalls right now (normally done on Saturday at 6 PM).
*   `/time add <ticks>` (op): skip time, villagers live through it (max 100 years).
*   `/gamerule betterMcaTimeSpeed <day|week|month|season|year>` (op): change the time speed.
*   `/age set [targets] <years>` (op): set a villager's age (no target = the villager you're looking at).
*   `/age get [targets]` (op): see a villager's age.
*   `/generation on|off` (op): turn generation mode on or off (players age and live on through a descendant).
*   `/myage [years]`: see your age, or set it once in generation mode (op: any time, and for other players with `/myage <years> <targets>`).
*   `/treemerge list <name>` (op): list the family tree entries with that name.
*   `/treemerge <remove> <keep>` (op): merge a duplicate family tree entry into the one to keep.

## Requirements

*   MCA Reborn 7.7.3 or newer 7.7.x (1.20.1), or MCA Reborn 7.8.4 or newer 7.8.x (1.21.1)
*   Fabric API 0.92.6 (if you playing on fabric)
*   Architectury API 9.2.14

## Credits

Better MCA is an addon for [MCA Reborn](https://github.com/Luke100000/minecraft-comes-alive) by Luke100000 and its contributors. Some parts of Better MCA reuse or adapt code from MCA Reborn (for example around tombstones and the family tree). MCA Reborn is licensed under the GNU General Public License v3.0, and so is Better MCA (see LICENSE).

Bug reports and ideas are very welcome!
