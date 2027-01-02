# Summoners

Placeable blocks that drop a chosen item at regular intervals. Written for Paper 26.3 (Java 25).

## Build

1. Install a **JDK 25** (for example Eclipse Temurin 25) and **Apache Maven 3.9** or newer.
2. Check both: `mvn -version` should show Maven 3.9+ and Java version 25.
3. Unzip the project and open a terminal in the `Summoners` folder (the one containing `pom.xml`).
4. Run `mvn clean package`. The first run downloads Paper's API, so it needs internet access.
5. When it says `BUILD SUCCESS`, the plugin is `target/Summoners-1.0.0.jar`.

### Building for 1.21.11 instead

Change these lines in `pom.xml`, then build again (JDK 21 is enough):

    <paper.dependency>1.21.11-R0.1-SNAPSHOT</paper.dependency>
    <paper.api.version>1.21.11</paper.api.version>
    <maven.compiler.release>21</maven.compiler.release>

## Install

1. Stop the server.
2. Copy `Summoners-1.0.0.jar` into the server's `plugins` folder.
3. Start the server and check the console for `Enabling Summoners` with no errors.
4. In the console, run `op <yourname>` if you are not already an operator.

Data is stored in `plugins/Summoners/data.yml`. Back it up with your world.

## Choices made where the brief did not say

- A new summoner has **no item** until you pick one in the editor.
- Amount is limited to 256, and each offset to -16 to 16.
- Dragging in an item keeps its enchantments, potion type and so on.
- Summoner items never merge with other stacks.
- Anyone who is allowed to break a block there can break a summoner and collect it. Protection plugins are respected.
- Explosions, pistons, fire and mobs cannot move or destroy summoners.
- Summoner blocks cannot be crafted with, smelted or burned as fuel.
- Deleting a type leaves its placed blocks in the world as ordinary blocks.
- Usable blocks exclude ones that fall, explode, take two spaces or store things (spawner excepted).
- Name, colour and bold also show as a label above the dropped item.

## Coins and selling

- Set **Sell price** (gold ingot, top row of the editor). Type `none` to make items unsellable.
- Items show only their name and, if priced, "Sells for N coins".
- `/sell` (all players): put items in, then click the emerald or just close the menu to sell them. Anything unsellable comes back.
- `/sell all` sells everything sellable in your inventory and off hand.
- Only items produced by a priced summoner can be sold, at the price written on them.
- A price change applies to newly summoned items; older ones keep their printed price.
- Coins are saved in `plugins/Summoners/balances.yml` and shown on the right of the screen.
- The coin panel uses the sidebar, so it may clash with other scoreboard plugins.

## Side panel and coin commands

- The panel shows your name, coins, playtime, overall, combat and mining levels, mob kills and blocks mined.
- Playtime is the server's total for you. Combat experience and blocks mined are counted from this update.
- `/coins give <player> <amount>` and `/coins set <player> <amount>` need `summoners.admin`.

## Leaderboards

- `/leaderboard` (all players): top 10 heads for coins, playtime, mob kills, combat, mining or overall level, or blocks mined. Hover a head for all stats.
- `/lead place <coins|playtime|kills|combat|blocks>` (admins): a floating top 10 where you stand, refreshed every 5 seconds.
- `/lead remove` (admins): removes the nearest one within 5 blocks.

## Mob spawners

- `/spawners create|give|delete|gui` (admins) works like `/summoner`, but spawns mobs.
- In the editor, choose the mob, then click the chest to open **Equipment**.
- Set helmet, chestplate, leggings, boots and both hands: pick up an item and click a slot, or shift-click it. Right-click removes.
- **Health** is in half hearts (20 = 10 hearts), up to 10000. Type `none` for normal.
- **Drops** (up to 18 items): click items in your inventory to add copies. Left-click sets the chance, right-click removes. Each drops its whole stack.
- Equipment only drops if you also add it to Drops. Normal mob drops are removed; XP is unchanged.
- Equipment and health changes apply to newly spawned mobs.
- **Max mobs** (zombie head, top row) sets how many each placed spawner keeps alive (1-100, default 10). Hostile mobs will not stay in Peaceful difficulty.

## Block mode

- In a summoner's editor, switch **Mode** (top row) to *place blocks* and choose a block. One is placed each interval, only into air.
- **Mined drop** (top row) picks what those blocks give when mined. Right-click it to restore normal drops.
- **Block toughness** (obsidian button, bottom row, block mode only) sets how many times longer placed blocks take to mine, from 1 (normal) to 1000. It does not affect blocks that break instantly, such as flowers, or blocks broken by drills and area abilities.
- Name, colour, bold and sell price apply to the custom drop. Amount applies only to item mode.
- The custom drop appears with any tool, and not in creative mode. Explosions, pistons and water leave placed blocks alone.

## Custom ores from summoners

- In a summoner set to *place blocks*, click **Custom ore** (top row) to choose an ore. It grows ores instead of blocks.
- **Sizes** sets how often small, medium and large grow (default 60 30 10). If a size does not fit, a smaller one grows.
- The ore grows at the summoner's offset. Large ones are centred on it and need 3x3x3 of air.
- **Interval** is how long after an ore is mined before the next grows (5 minutes when you first choose an ore). Breaking the summoner removes its ore.
- **Block toughness** multiplies how long the ore takes. **XP when mined** drops orbs if set.
- Fortune, the mining armour sets and drills work on ores. A small, medium and large ore count as 1, 4 and 12 blocks for set chances and coins.

## Placing ores

Set a summoner's **Custom ore** first, then get a block in one size from `/summoner gui` (click the summoner) or `/summoner give <summoner or ore> <1|2|3>`. Place it: the block turns into the ore, standing on a floor, sticking out of a wall or hanging from a ceiling. It grows back after the summoner's interval. Large needs a 3x3 surface and 2 blocks of depth, medium 2x2 and 1.

`/ore <kind> <size>` places one on the surface you look at. `/ore wand` gives a wand: right-click an ore with it to remove it (also `/ore remove` for the nearest).

## Kinds of ore

| Ore | Drops, sell price | Toughness small / medium / large |
|---|---|---|
| Pebbles | Pebbles, 2 coins | 1 / 1.2 / 1.4 |
| Flint | Flint, 4 coins | 2 / 2.2 / 2.4 |
| Coal ore | Coal, 6 coins | 1.4 / 1.5 / 1.6 |
| Clay | Clay ball, 8 coins | 1.8 / 2 / 2.2 |
| Copper ore | Raw copper, 10 coins | 2.4 / 2.6 / 2.8 |
| Tin ore | Tin, 12 coins | 2.6 / 2.8 / 3 |
| Ruby ore | Ruby, 25 coins | 1 / 1 / 1 |

Place one with `/ore <pebbles|flint|coal|clay|copper|tin|ruby> <small|medium|large>`, or pick it in a summoner's editor.

## Boss announcements

In a spawner's editor, turn on **Boss announcement** (top row). Each spawn sends everyone `BOSS SPAWNED <name>`, using the custom mob name if set.

## Combat level and blocks mined

- Killing a mob gives combat XP equal to its maximum health (up to 500). Level 1 needs 100 XP, level 2 300, level 3 600, and so on.
- Blocks mined excludes creative mode and instantly broken blocks. Blocks you placed yourself do count.

## Spawner XP

In a spawner's editor, **XP dropped** sets the green orbs when a player kills the mob, and **Combat XP** sets what it adds to their combat level. Type `none` for the default.

## Gear creator

- `/gear` (admins): choose an item, name, hex colour, bold, enchantments (levels 1-255) and a required combat level, then **Take item**.
- Players below the level cannot attack, mine, use or shoot with it, and armour or off-hand items are moved back to their inventory. This applies in every game mode and checks their level at that moment.
- Add a taken item to a spawner's drops or equipment from your inventory. Your draft is kept until restart.
- **Take item** also saves it. `/gear saved` lists every saved item: left-click takes a copy, right-click twice deletes, and shift-clicking a `/gear` item in your inventory adds it.
- Saved gear is in `plugins/Summoners/gear.yml` (previous version in `gear.yml.bak`).

## Summoner XP

In a summoner's editor (top row), set **XP when mined** (block mode) or **XP per spawn** (item mode). Type `none` for the default. In item mode the orbs vanish after 10 seconds.

## Level commands

- `/level <player> <combat|mining|overall> <level>` (admins) sets a level (0-1000).
- `/levelxp <player> <combat|mining> <amount>` (admins) adds XP.

## Mining placed blocks

Mining a block placed by a summoner puts the drop straight into your inventory; it only falls on the ground if there is no room. Without a custom drop, you get the block's normal drops for your tool.

## Ranks

- `/ranks` (admins): add ranks, then click one to set its name, hex colour, gradient and end colour, and bold. Move it up or down; the first is top of the tab list.
- `/rank <player> <rank|none>` (admins): give or remove a rank.
- The `[Rank]` tag shows in the tab list, chat and above heads. Player names stay white. Ranks are cosmetic and grant no permissions.
- Ranks are saved in `plugins/Summoners/ranks.yml`. Other chat, tab or nametag plugins may clash.

## Equipment catalogue

`/allgear` (admins) holds all the gear, with a tab for each weapon type. In the armour categories, left-click gives a full set and right-click shows the pieces.

- Mining armour: +5% mining speed per tier, per piece. Combat armour: toughness and health by tier.
- Drills mine at most 3x3x3; sneak to mine one block. Hold right-click to drill; left-click does nothing with a drill.
- Each item has a custom model data string (its id, such as `sword_mossy_shiv`) for a resource pack to select textures with.

## Mob attributes

In a spawner's editor, click **Attributes** to set attack damage (2 is one heart), size and speed (1 is normal). Damage affects melee only, not arrows or explosions. Changes apply to newly spawned mobs.

## Enchant table and shards

- `/etable` (all players): click an item in your inventory to put it in, then click an enchantment. It raises that enchantment by one level and uses one shard.
- Level 1 takes a tier 1 shard, level 2 a tier 2 shard, and so on to 5, even above the usual maximum. Single-level enchantments such as Mending take your lowest shard, and Lure stops at 3.
- Clashing enchantments, such as Sharpness and Smite, cannot be combined.
- Get shards from `/allgear` → Enchant shards. They can also be added to a spawner's drops.

## Combat armour styles

- `/allgear` has 40 combat sets: 10 tank, 10 damage, 10 balanced and 10 speed. Combat armour lists all of them; Speed, Damage and Tank sets list one style each.
- Required levels can be up to 10000, and mob health up to 10000. Above 1024 health, the mob has 1024 and takes proportionally less damage, which works the same.
- Items taken before an update keep their old stats, so take fresh ones.

## Particle bows

`/allgear` → Bows has 13 bows. Old weapons from before this version are gone from the menu, so take new ones.

- Right-click shoots at once, holding keeps shooting, and no arrows are needed. The arrow is a trail of coloured particles, flies straight for 30 blocks and homes in if your aim is very nearly on a mob. It passes through players and pets.
- Speeds: fast 0.5s, medium 1s, slow 1.5s between shots. Slower bows have bigger particles and more knockback.
- Your armour's damage boost and arrow abilities count.

| Bow | Damage | Speed | On hit |
|---|---|---|---|
| Twig Bow | 8 | medium | poison 2 a second, 3s |
| Sinew Shortbow | 5 | fast | burning 1 a second, 3s |
| Bat Wing Bow | 7 | fast | blindness 2s |
| Marauder's Longbow | 23 | slow | poison 4 a second, 4s |
| Widow's Sting | 11 | fast | poison 5 a second, 4s |
| Echo Bow | 24 | medium | blindness 3s |
| Stormcaller | 30 | medium | freezing 1.5s |
| Emberstring | 21 | fast | burning 6 a second, 4s |
| Wraithwood Bow | 72 | slow | withering 14 a second, 5s |
| Eclipse Arc | 60 | medium | blindness 4s |
| Astral Longbow | 113 | slow | freezing 3s |
| Riftpiercer | 53 | fast | withering 18 a second, 4s |
| Sunfall | 67 | fast | burning 25 a second for 5s, blindness 3s |

- Effects do not stack: a new hit restarts the timer. They work on undead too.
- Blind mobs lose sight of players. Freezing holds a mob still; arena mobs and mobs with 200 health or more are only slowed. A mob cannot be frozen or blinded again until 5s after it wears off.
- Vanilla enchantments cannot be added to these bows at `/etable`.

## Melee weapons

`/allgear` has a tab each for swords, axes, hammers and spears, 13 of each. Attacks are particle shapes that hit every mob inside them, never players, and not through walls. Each weapon's description lists its damage, attacks and effect.

| Weapon | Left-click | Every |
|---|---|---|
| Sword | swipe, 2.5 to 5 blocks | 0.6s |
| Axe | wide swipe, 3 blocks | 1s |
| Hammer | slam in front, 2.5 or 3.5 block radius | 2s |
| Spear | thrust, 5 blocks | 0.8s |

| Rarity | Right-click | Hold right-click |
|---|---|---|
| Sword, rare and epic | stab | |
| Sword, legendary | double slash | full circle |
| Sword, mythic | double slash | wave |
| Worldsplitter | double slash | giant rock |
| Axe, rare and above | vertical strike | legendary and above: spin; Minotaur's Labrys: throw |
| Hammer, rare and above | throw | legendary: earthquake; mythic and fabled: leap and crash |
| Spear, rare and above | throw | legendary and mythic: charge; Skyrender: spear rain |

- On weapons with a hold attack, a quick right-click happens when you let go; hold for about a second for the other.
- Sneak + right-click with a full armour set on uses the set's ability, not the weapon.
- Armour damage boosts and Strength count. Vanilla enchantments cannot be added at `/etable`.

## Tank sets

`/allgear` → Tank sets has 30 sets. All four pieces must be worn. "Sneak for 1.5s" means hold sneak; "sneak + right-click" needs something in your hand. Commons recharge in 1 minute, the rest in 1.5 minutes.

| Set | Armour | Toughness | Extra hearts | Ability |
|---|---|---|---|---|
| Mossback | 14 | 0 | 1 | Take 10% less damage |
| Shellhide | 16 | 0 | 2 | Sneak + right-click: a woodlouse rolls 10 blocks for 15 damage |
| Mudguard | 18 | 0 | 3 | Sneak for 1.5s: a 5s shield keeps mobs off and heals a heart a second, but you cannot move |
| Stonehide | 20 | 0 | 4 | Sneak + right-click: a homing stone ball for 30 damage |
| Cave Crab | 22 | 0 | 5 | Sneak for 1.5s: dash back, leap, slam and fire a wide arrow for 45 damage |
| Boulder | 24 | 0 | 6 | Sneak for 1.5s: roll into the closest mob for 30, then 5 shards for 4 each |
| Grotto Guard | 26 | 0 | 7 | Sneak + right-click: a spear at the closest mob for 55 damage |
| Thick Hide | 28 | 0 | 8 | Sneak for 1.5s: push a shield into the closest mob for 60 and stop it for 5s |
| Burrower | 30 | 0 | 9 | Sneak in mid-air: boost up, then 5 dirt shards burst up for 13 damage each |
| Troll Skin | 30 | 1 | 10 | Sneak for 1.5s: ram the closest mob up, stopped for 5s and taking 30% more damage |
| Iron Golem | 30 | 2 | 11 | Sneak + right-click: golem arms swing up for 100 damage and launch mobs |
| Rock Tortoise | 30 | 3 | 12 | Sneak + right-click: 2 discs at the closest mob for 55 damage each |
| Crypt Sentinel | 30 | 4 | 13 | Sneak for 1.5s: leap, slam and raise spikes in front for 120 damage |
| Frostshell | 30 | 5 | 14 | Sneak + right-click: 10 ice spikes for 13 each that freeze for 3s |
| Obsidian Guardian | 30 | 6 | 15 | Sneak for 1.5s: pillars burst under mobs within 10 blocks for 180 damage |
| Cyclops | 30 | 7 | 16 | Sneak for 1.5s: a beam for 10s where you look, 19 damage a second |
| Magma Carapace | 30 | 8 | 17 | Sneak for 1.5s: a fire shockwave, 8 blocks, 200 damage |
| Tomb Colossus | 30 | 9 | 18 | Sneak for 1.5s: 3 massive rocks drop on the closest mob for 70 each |
| Runebound | 30 | 10 | 19 | Sneak + right-click: 10 curving beams for 22 damage each |
| Ancient Bulwark | 30 | 11 | 20 | Sneak for 1.5s: heal half your health, then burst for 330 damage |
| Deep Warden | 30 | 12 | 21 | Sneak + right-click: a sculk beam for 230, then a sonic boom for 120 |
| Granite Titan | 30 | 13 | 22 | Sneak for 1.5s: slabs slam together on nearby mobs for 370 damage |
| Dragonscale | 30 | 14 | 23 | Sneak for 1.5s: breathe fire for 10s, 10 blocks, 39 damage a second |
| Crystal Behemoth | 30 | 15 | 24 | Hold sneak up to 5s and let go: a bigger smash the longer you charge, up to 400 damage |
| Abyssal Fortress | 30 | 16 | 25 | Sneak for 1.5s: a black hole pulls mobs in, 48 damage a second for 12.5s |
| Molten Juggernaut | 30 | 17 | 26 | Sneak for 1.5s: dash into a wall or mob for 500, leaving fire that deals 26 a second |
| Void Colossus | 30 | 18 | 27 | Sneak for 1.5s: leap 10 blocks and slam for 660 damage, blinding mobs |
| Eternal Sentinel | 30 | 19 | 28 | Sneak + right-click: a huge swipe for 69, ten swipes before it recharges |
| World Turtle | 30 | 20 | 29 | Sneak for 1.5s: a giant foot stomps the closest mob for 720 and slows mobs |
| Mountain King | 30 | 21 | 30 | Sneak for 1.5s: a storm for 10s, 10 blocks, 120 damage a second |

## Spawner mobs

- Mobs appear up to 5 blocks from the spawner's spawn spot, on solid ground.
- **Attributes** → **View distance** sets how close a player gets before the mob notices them (1 to 128 blocks, or `none`). A mob that is hit still fights back. It applies to newly spawned mobs.

## Moss Golem (test boss)

A custom boss made from green block displays, so no resource pack is needed. The `mossgolem` spawner
is created automatically with 1000 health:

    /spawners give mossgolem

Place the block and a golem appears within 30 seconds. One at a time.

| Attack | Frames | Warning | Damage | Dodge |
|---|---|---|---|---|
| Smash (close) | 2 | green ring, 5 blocks | 12 | jump or leave the ring |
| Rock throw (6-30 blocks) | 3 | brown circle | about 10 | leave the circle |

A damage setting on the spawner changes the smash damage, and the rock does 80% of it. Any spawner
named `mossgolem` spawns the golem, including one picked for a boss arena.

## Weapon enchants

Put a sword, axe, hammer, spear or bow in `/etable`, and click an enchant. Each level takes the shard of that tier, so
level 5 takes one shard of every tier. This applies to the game's own enchantments too. An item can have several, and they work while it is in your main hand.

| Enchant | Weapons | Level 1 | Level 5 |
|---|---|---|---|
| Keen | all | +8% damage | +40% |
| Swiftness | all | 5% faster attacks | 25% |
| Overcharge | all | +8% ability damage | +40% |
| Quickcast | all | 5% shorter cooldowns | 25% |
| Lifesteal | all | half a heart on hit, every 3s | every 1s |
| Prosperity | all | +2 coins per kill (then 5, 10, 18) | +30 |
| Wide Arc | swords, axes | +12 degrees | +60 |
| Reach | swords, spears | +0.3 blocks | +1.5 |
| Execute | swords | +10% below 30% health | +50% |
| Rend | axes | bleeding, 4 a second for 3s | 20 a second |
| Giant Slayer | axes | +8% against bosses | +40% |
| Shockwave | hammers | +0.3 slam radius | +1.5 |
| Concussion | hammers | 4% stun | 20% |
| Heavy Throw | hammers | +10% throw damage | +50% |
| Momentum | spears | +8% while sprinting | +40% |
| Javelin | spears | +10% throw damage | +50% |
| Multishot | bows | 6% second arrow | 30% |
| Ricochet | bows | 10% bounce for half damage | 50% |
| Lingering | bows | effects last 10% longer | 50% |

## Summoner blocks and drops

Blocks placed by a summoner mine as quickly as stone with whatever you hold, and any pickaxe collects
them. **Block toughness** makes them take that many times longer.

**Drops** in `/summoner gui` is a list of items, each with its own chance. Click items in your
inventory to add them, left-click one to set its chance and right-click to remove it. In block mode the
list is what a mined block gives; in item mode it is what appears each interval. With an empty list the
summoner behaves as normal.

## Spawner leash and finding spawners

A mob that no player has hit stays within 15 blocks of its spawner block: it ignores players further
out and walks back if it strays. Hitting it lets it chase for as long as you keep fighting, and for 20
seconds after the last hit.

`/visible` (admins) shows spawner blocks near you as redstone blocks, to you only. Type it again to
stop.

## Crafting

`/craft` opens the crafting menu: pick a section, left-click an item to craft it or right-click to see
what it needs.

`/craft edit` (admins) changes it. **New section** adds a section. Inside one, click an item in your
inventory to make it craftable, then click the ingredients to add; the stack size is the amount needed.
Each recipe has its own crafting XP (10 to start) and how many it makes. Ingredients have to be exactly
the same item, taken from the main inventory. Saved in `crafting.yml`.

## Levels

Combat, mining and crafting each have a level, and the overall level is their average. `/levels` shows
them and the XP needed for the next. The panel on the right shows only the overall level.
`/lead place crafting` adds a crafting leaderboard.

## Reforging

Hold a sword, axe, hammer, spear or bow and use `/reforge`. It costs coins by rarity (100, 250, 600,
1,500, 4,000, 10,000, 25,000) and gives a random title, listed with its stats and odds in the menu.
Titles and costs are set in `Reforge.java`.

## Critical hits and damage numbers

Weapons have a 1% critical hit chance (hammers 5%), dealing 1.5x damage. The **Critical** enchant adds 3%
a level. Damage numbers float up from mobs you hit, seen only by you: white for a hit, yellow for a
critical hit, grey for damage over time.

## NPCs, pouch, quests, parties, trading, settings and the starter kit

- NPCs can wear armour and hold items: sneak and right-click one, then "Items and armour".
- `/npc create <name>` (admins) makes a player-shaped NPC where you stand. Sneak and right-click it to set
  its command, skin (any Minecraft username), name or position.
- `/pouch` holds stackable items. Summoner drops go straight into it (see `/settings`), as do kinds already in it, and `/craft` uses what is in it.
  `/sell` does not.
- `/quests` shows quests; `/quests edit` (admins) writes them: kill, mine or craft, with coin and shard rewards.
- `/party invite|accept|leave|kick|chat`: up to 5. Members within 30 blocks get half a kill's combat XP.
- `/trade <player>` when within 15 blocks; the other types the same back. Both confirm.
- `/settings`: damage numbers, night vision, pouch pickup, party invites, trade requests.
- New players choose speed, damage or tank armour and two weapons, and get the Chipped Pick.
  `/starterkit reset <player>` (admins) lets someone choose again.
- Anyone without a rank is given **Member**.

## Tutorial and Old Digby

New players get the tutorial after choosing their starter kit, and anyone can take it again with `/tutorial`
(`/tutorial skip` leaves it). It ends with a Moss Golem fight, in the first ready arena that has the `golem`
boss. Admins: look at a wall and use `/tutorial mole` to set the giant mole against it (`/tutorial mole remove`
takes him away). Right-clicking him opens the quests. He needs a space about 7 wide and 5 tall, and is saved in
`mole.yml`.

## Quillby the Enchanter

A tiny pillager with a book on his head, floating over the enchanting table in his stall. Admins: look at the
floor or a wall and use `/enchanter` (`/enchanter remove` takes him away). Right-clicking him opens the enchant
table. The stall is about 8 wide, 6 tall and 3 deep, and is saved in `enchanter.yml`.

## Grubbin Goldtooth

A goblin trader behind a yellow-roofed stall of cave goods. Admins: look at the floor or a wall and use
`/goblin` (`/goblin remove` takes him away). Right-clicking him opens the shop. The stall is about 6 wide, 4 tall
and 2.5 deep, and is saved in `goblin.yml`.

## Brannoc Ironhand

A deep slate golem blacksmith hammering at his anvil. Admins: look at the floor or a wall and use `/blacksmith`
(`/blacksmith remove` takes him away). Right-clicking him opens the reforge menu. The forge is about 7 wide, 5
tall and 3 deep, and is saved in `blacksmith.yml`.

## Building

Only the Owner and Mod ranks, and whichever rank is second in `/ranks` (unless that is Member), can break and
place blocks.

## Pickaxe and drill enchants

Bought in `/etable` with shards, levels 1 to 5, on top of whatever the tool already has:

| Enchant | Per level | At level 5 |
|---|---|---|
| Fortune | +20% chance of double drops | always double |
| Efficiency | 20% faster mining | twice as fast |
| Prospecting | 1% chance of a find when mining | 5% |

A Prospecting find is 50 coins, or one time in 25 a tier 1 shard. Fortune and Prospecting work on blocks
that summoners made.

## Custom ores

`/ore ruby small`, `medium` or `large` (admins) places a ruby crystal ore on the floor block you look at: 1, 2 or
3 blocks each way. `/ore remove` takes away the nearest. Saved in `ores.yml`.

To add another ore, add a line to `OreKind.java`. A new kind of shape also needs a method in `OreModels.java`.

| Size | Rubies | Mining XP | Grows back after |
|---|---|---|---|
| Small | 2 | 10 | 1 minute |
| Medium | 8 | 35 | 2 minutes |
| Large | 24 | 100 | 3 minutes |

Mine with a pickaxe (hold left click) or a drill (hold right click). A ruby sells for 25 coins. Fortune,
Efficiency and Prospecting apply. Mining set abilities that break blocks round about do not.

## Bosses and parties

A boss fought by a party has 75% more health for each player after the first, counted as the fight starts:
175% for two, 250% for three, 325% for four and 400% for five. Its damage does not change.

## Menu

Every player carries a **Menu** nether star, fixed in the ninth hotbar slot. Right-click it, or type `/menu`, for
buttons to quests, daily rewards, pouch, levels, crafting, reforging, enchanting, shop, sell, warps, spawn,
bosses, leaderboards, settings, parties and trading. It cannot be moved, dropped or lost on death.

## Daily rewards

`/daily` is a 30 day track with one claim a day. Missing a day keeps your place, and it starts again after
day 30. `/daily edit` (admins) sets each day to coins, an item stack or a rank; days not set give 100 coins.
A rank reward never moves a player down the rank list. Saved in `daily.yml`.

## Magic items

Get them from `/allgear` → Magic items, and right-click to use. They stack, can also be added to spawner drops, and are not used up at full health or in creative.

| Item | Heals | Cooldown |
|---|---|---|
| Bandage (white dye) | 3 hearts | 3s |
| Healing Shield (heart pottery sherd) | 5 hearts | 5s |
| Health Token (copper golem spawn egg) | all | 30s |

Using one puts its cooldown on all three.

The **Booster** (slimeball) launches you about 4 blocks up and slightly forwards, for mace and spear attacks. It is used up and has its own 3 second cooldown.

The **Travel Staff** (breeze rod) dashes you 10 blocks where you look, with a 2 second cooldown. It is not used up, and walls stop you.

Players never lose hunger.

## Armour set abilities

All four pieces of a set must be worn. Each piece's description says what its set does, and pieces taken earlier work too (their description is just older).

- Movement moves are used by tapping sneak twice.
- Coin, XP and bonus-item abilities ignore blocks that players or summoners placed (blocks placed before this update are not remembered).
- Vein mining stops at 40 extra blocks.

## Warps

- `/warp` opens the list, and `/warp <name>` travels straight there (all players).
- `/warp gui` (admins) edits warps. **New warp here** uses where you are standing; type its name in chat.
- In a warp's editor, click an item in your inventory to use it as the icon, and set the name, hex colour and bold. You can also move it or delete it.

## Shop

- `/shop` (all players): click an item to buy it.
- `/shop edit` (admins): click an item in your inventory and type its price; the whole stack is sold together. Left-click a listing to change the price, right-click to remove it.
- The shop starts empty. Items from `/allgear`, summoner and spawner blocks can all be added. It is saved in `shop.yml`.

## Paying and spawn

- `/pay <player> <amount>` sends coins to an online player.
- `/setspawn` (admins) sets the spawn point. `/spawn` goes there, and players joining for the first time start there. Until it is set, `/spawn` uses the world spawn.

## Progress and cooldowns

- The line above the hotbar shows XP progress when you mine or kill, and counts down your set ability (dash, air jump, shockwave, blink, soul save).
- A level up shows a title and plays a sound.

## Duplicating

In any summoner or spawner editor, the book button (bottom left) copies all its settings to a new name and gives you the block.

## Damage sets

Sneak + right-click abilities need an item in your main hand. If an ability cannot fire when you try it, chat says why.

`/allgear` → Damage sets holds 30 sets, from Cave Rat (common) to Ragnarok (fabled). All four pieces must be worn.

- **Sneak + right-click** abilities need something in your hand, such as a sword. An empty hand does not work.
- **Sneak for 2 seconds:** Minotaur, Lich King, Void Devourer, Infernal Overlord and Ragnarok. The last two stop when you stop sneaking.
- **Sneak in the air:** Ogre Slayer, Behemoth and Titanbane. **Sneak while falling:** Cinder Brute.
- **Ancient Wyrm:** sneak and hold right-click with a weapon in hand.
- Abilities only hurt mobs and never change blocks. Mob armour still reduces the damage.
- The new sets replace the old damage style in `/allgear`. Old pieces already handed out still work.

## Mining sets, pickaxes and drills

`/allgear` has the new Mining armour (30 sets), Pickaxes (19) and Drills (8). They work on blocks placed by block summoners.

- **Fortune** from the set and the tool adds together: each point is a 5% chance of double drops.
- When several drop bonuses apply to one block, the biggest is used. They do not multiply.
- Drills mine a cube of summoner blocks. Sneak to mine one.
- Coin, XP and drop bonuses count every block broken, including by drills and abilities. Area abilities never set off further ones.
- Magma Vein, Starmetal and Heart of the Mountain: right-click with a pickaxe or drill.
- Drills are iron pickaxes until you choose their item.
- Old items already handed out still work.

## Areas

- `/area wand` (admins) gives a Blaze Rod. Left-click one corner and right-click the opposite one.
- `/area create <name> [level]` saves the selection. `/area` lists every area to edit or delete.
- The required level is the **overall** level. It applies to everyone, including Owner and Mod. 0 means anyone.
- Areas cover all heights unless you turn **All heights** off.
- Areas with a level show a particle wall near you. Set its colour with red, green and blue buttons or a hex code.

## Server protection

- Nobody can PvP, break or place, except players whose rank is named **Owner** or **Mod**. Being an operator is not enough.
- From the server console: create the rank in `/ranks` in game first, then `/rank YourName Owner`.
- Anyone can mine blocks that a summoner placed. The summoner and spawner blocks themselves can only be broken by Owner and Mod.
- Mobs and bosses can be fought as normal.

## Levels

- **Combat** XP comes from killing mobs. Gear and boss requirements use this level.
- **Mining** XP is 1 per block and 5 per ore, outside creative.
- **Overall** is the average of the two, rounded down, and is shown in the tab list.
- `/level <player> <combat|mining|overall> <level>` (overall sets both)
- `/levelxp <player> <combat|mining> <amount>`

## Aggressive mobs

In a spawner's editor, click **Aggressive** to toggle it. The mob goes after the nearest survival or adventure player within 24 blocks, including harmless mobs such as cows. It hits for the attack damage set in Attributes, or 1 heart if the mob has none.

The tab list shows each player's combat level before their ping.

## Boss bar

In a spawner's editor, click **Boss bar** to toggle it. Players within 64 blocks see the mob's name and health, including in arenas. The name uses your exact colour; the bar itself only comes in pink, blue, red, green, yellow, purple and white, so the closest is used.

## Boss arenas

1. `/spawners create firegolem`, then set the mob, health, attributes, gear and drops in `/spawners gui`. No block needs placing.
2. Build the arena in your normal world.
3. Look at the lowest floor corner and run `/arena pos1`. Fly above the opposite corner and run `/arena pos2`.
4. `/arena create firegolem` (or `/arena create <name> <spawner>` if the names differ).
5. Stand where the player should appear and run `/arena player firegolem`; stand where the boss should appear and run `/arena bossspawn firegolem`.
6. Set limits with `/arena level firegolem 5` and `/arena cooldown firegolem 300` (seconds), or use `/arena gui`.

Mobs in an arena cannot target or hurt each other.

An arena can have up to 10 bosses, which spawn together; the fight is won when all are dead. Choose them with `/arena gui` → the arena → Bosses (left click adds, right click removes), or list them when creating: `/arena create lair firegolem minion minion`.

Players use `/boss firegolem`, `/boss leave` and `/boss` (list). Each fight pastes its own copy of the arena in a separate empty world, 1000 blocks from any other. Online party members are brought into the fight with you if they meet the level and cooldown, and each gets the drops and XP. Inventory is kept on death, drops go straight to the winner, and the cooldown starts when the fight starts. After changing the build, run `/arena resave firegolem`. The largest area is 128 x 64 x 128.

## Tab list

Holding Tab shows a header with the player count, each player's ping in ms (green, yellow or red) and your own ping below.

## Test checklist

Run these as an operator in survival unless noted.

**Commands**
- [ ] `/summoner create test` gives a glowing spawner named "Summoner: test".
- [ ] Creating `TEST` again is refused.
- [ ] `/summoner give test` and `/summoner give test <player>` give copies.
- [ ] A non-op player is refused every `/summoner` command.

**Spawning**
- [ ] Place the block, choose Diamond in `/summoner gui`: one diamond appears above it every 5 s.
- [ ] Stand well away: each diamond disappears after about 10 s.
- [ ] Throw a dirt block next to it: the dirt stays (vanilla time is 5 minutes).
- [ ] Throw a diamond beside a summoned one: they do not merge.

**Editor**
- [ ] Item: choose from the list, then by clicking the slot holding an item, then by shift-clicking one.
- [ ] Menu items cannot be taken out, and your own items are not consumed.
- [ ] Amount 10 drops 10 each time.
- [ ] Interval 1 works; 0, -3 and `abc` are rejected.
- [ ] Offset `2 1 0` moves the drop two blocks along X; `1 2` is rejected.
- [ ] Block `STONE` changes summoners already placed. Sand is rejected.
- [ ] Name, `#FF8800` and bold show on the dropped item and after pickup. `FF8800` is rejected.
- [ ] `none` resets name and colour; `cancel` returns to the editor with no change.
- [ ] With more than 45 types, page arrows appear in the main menu.

**Breaking and protection**
- [ ] Breaking a summoner returns the summoner block, gives no XP and stops the drops.
- [ ] Re-placing that block works.
- [ ] TNT and pistons leave a summoner where it is.

**Persistence and chunks**
- [ ] Restart the server: types, settings and placed summoners still work.
- [ ] Travel far away for a minute and return: there is no pile of backlogged items.

**Delete**
- [ ] `/summoner delete test` stops every placed copy.
- [ ] Placing a leftover `test` block is refused.

**Coins and selling**
- [ ] The coin panel appears on joining.
- [ ] A priced summoned item shows only its price line; an unpriced one shows none.
- [ ] `/sell` pays price x amount and updates the panel.
- [ ] Ordinary and unpriced items jump back to your inventory.
- [ ] Closing `/sell` without selling returns everything.
- [ ] Coins survive a restart.

**Panel and coin commands**
- [ ] The panel shows icons, your name, coins, playtime, overall, combat and mining levels, mob kills and blocks mined.
- [ ] Killing mobs raises combat XP and announces level-ups.
- [ ] Mining stone raises Blocks mined; breaking grass or mining in creative does not.
- [ ] `/coins give <name> 100` adds 100; `/coins set <name> 5` sets 5.
- [ ] A non-op cannot use `/coins`.

**Leaderboards**
- [ ] `/leaderboard` shows heads; the three buttons switch category; heads cannot be taken.
- [ ] A non-op can use `/leaderboard` but not `/lead`.
- [ ] `/lead place coins` shows a floating list that updates after `/coins set`.
- [ ] It survives a restart, and `/lead remove` deletes it.

**Mob spawners**
- [ ] `/spawners create test`, choose Zombie, equip a sword and a helmet and set health 60: zombies appear wearing them with 30 hearts.
- [ ] Add the sword to Drops at 50%: about half the kills drop it, and no rotten flesh ever drops.
- [ ] No more than 10 are alive from one spawner.
- [ ] Killing a mob raises the mob kill count on the panel.

**Block mode**
- [ ] A cobblestone summoner places one block, then another after you mine it.
- [ ] With Mined drop set to a diamond, mining it gives a diamond and no cobblestone.
- [ ] Cobblestone you placed yourself still drops cobblestone.
- [ ] Restart the server, then mine a placed block: it still gives the custom drop.

**Tab list and max mobs**
- [ ] Holding Tab shows the header and each player's ping.
- [ ] Set Max mobs to 3: no more than 3 are alive from one spawner block.
- [ ] With Boss announcement on, one message appears per spawn; with it off, none.

**XP and gear**
- [ ] Set XP dropped to 50 and Combat XP to 100 on a spawner, then kill its mob.
- [ ] Make a sword with Sharpness 50 and required level 5; below level 5 it cannot damage anything.
- [ ] Armour with a level requirement jumps back out of its slot.
- [ ] A block summoner with XP 10 gives XP when its placed block is mined in survival.
- [ ] A taken item appears in `/gear saved` and is still there after a restart.

**Levels and mining**
- [ ] `/level <name> combat 5` shows level 5 on the panel; `/levelxp <name> combat 100` adds XP.
- [ ] Mining a summoner's block puts it in your inventory; with a full inventory it drops.

**Ranks**
- [ ] Create two ranks and give one to each of two players: the tab list follows the menu order.
- [ ] The tag shows in chat and above the other player's head.
- [ ] A gradient fades between the two colours; ranks survive a restart.

## Speed sets

`/allgear` → Speed armour holds 29 sets, from Scurrier (common) to Phoenix (fabled). All four pieces must be worn, and each set's controls are listed on the armour.

- **Sneak + right-click** abilities need something in your hand.
- **Sneak and hold** abilities fire after 1.5 or 2 seconds of sneaking.
- Speed is applied as walking speed, so it does not change the field of view. The game limits it to +400%.
- Faster attack speed also shortens the wait between shots on catalogue bows, not on ordinary bows.

## Armour enchants

`/etable` offers armour none of the game's enchantments. It offers Protection (2% less damage a level, per piece; old Protection is converted when worn), Vitality, Recovery, Thorned, Evasion (one level),
Anchored, Fleet, Focus, Last Stand and Prospector. Levels on each worn piece add together.

## Flintjaw

The second boss, spawned by the `flintjaw` spawner (2000 health). It walks on all fours, marks each attack on the ground first, swipes with each paw, claps a widening
shockwave 10 blocks, and rams. Built on `BlockBoss.java`, which later bosses can use.

## The Claymother

The third boss, spawned by the `claymother` spawner (3000 health). Warning rings show where attacks land. She throws five mud balls and raises a mud
pillar from under a player.

## Tin Tinker

The fourth boss, spawned by the `tintinker` spawner (4000 health): a mace smash with a 6 block shockwave that
can be jumped, a grabber punch, and three angry copper golems with 50 health each. Warnings show first.

The BOSS SPAWNED message has a **[TELEPORT]** button that takes you near the boss while it is alive.

## Gritmaw

The fifth boss, spawned by the `gritmaw` spawner (5000 health): a granite mouth on two stubby legs. It spits a
large fireball, leaps and lands with a shockwave that can be jumped, and bites up close. Warnings show first.

## The Iron Foreman

The sixth boss, spawned by the `ironforeman` spawner (6000 health): a hammer smash with a small shockwave, a
hammer swipe, and a leaping smash with a big shockwave that calls two wither skeletons. Warnings show first.

## The Pale Spire

The seventh boss, spawned by the `palespire` spawner (7000 health): a floating quartz crystal that shoots
splinters, lifts players and drags them in, and slams down with a shockwave. Now and then it raises a shield
for 10 seconds that arrows cannot get through.

## Dripfang

The eighth boss, spawned by the `dripfang` spawner (7500 health): a cave spider with dripstone legs that hangs
from the nearest wall, or in the air under the ceiling if there is no wall. It drops small stalactites, drives
dripstone up out of the ground and drops one huge stalactite that sends out a shockwave.

## The Redcore Engine

The ninth boss, spawned by the `redcore` spawner (8750 health): a 10 block tall mining machine with drill arms
and a redstone heart. It fires a 2 block wide beam from its chest, sends out a dome of redstone and charges
with its drills. It needs a tall, wide cave.

## Nightglass Knight

The tenth boss, spawned by the `nightglass` spawner (10000 health): a tall black glass knight that slashes with
a jagged blade, throws shards, dash slashes and stabs the ground to make purple shards rain from above.

## The Emerald Hoarder

The eleventh boss, spawned by the `hoarder` spawner (11250 health): a bloated treasure keeper with emeralds
growing from its back. It throws great emeralds, leaps and lands with a shockwave, and curls up to roll.

## The Crimson Duelist

The twelfth boss, spawned by the `duelist` spawner (12500 health): a floating swordsman cut from red gemstone.
It slashes four times with its twin blades, stomps a line of crystals out of the ground and dashes about.

## Boss menu

`/boss` (or Bosses in the menu) opens a list of bosses. Those above your combat level show as barriers.

## Armour balance

The set tables above show the base figures. In game, damage, tank and speed armour gives 1.25 times the
armour points (30 at most), 1.5 times the toughness (20 at most) and 1.5 times the extra hearts. Armour set
abilities deal twice the listed damage, and damage sets give twice the listed damage boost. Pieces players
already have are updated when they join or close their inventory.

## Health, hunger and the XP bar

Health is shown as a number above the hotbar. Health does not come back
on its own or from a full hunger bar; use healing items, potions or abilities. The XP bar shows the level and
progress of whichever of combat, mining or crafting you trained last.

## The Cinder Brute

The thirteenth boss, spawned by the `brute` spawner (13750 health): a hulking ape of charred rock with molten
seams. It hurls fireballs, pounds the ground into a shockwave and charges.

## The Ashen Warlord

The fourteenth boss, spawned by the `warlord` spawner (15000 health): a towering crowned suit of dark armour
hung with chains. It whips with its chains, hooks players in and throws them, and stomps a shockwave.

## Queen of the Hollow

The fifteenth boss, spawned by the `queen` spawner (16250 health): a floating crystal queen in a gown of
shards. She calls down shards, slices anyone who comes close and summons three orbs that spin around her for
10 seconds, damaging anyone they hit.

## Heart of the Mountain

The final boss, spawned by the `heart` spawner (20000 health): a colossus of stone, about 11 blocks tall, with a
teal core. Its core fires a beam that bursts into a sphere, and it leaps, hurls boulders and raises spikes.
Give its arena at least 16 blocks of headroom.

## Health display

Players are offered a small resource pack on joining (`pack/depthfall-hud.zip`, downloaded from this
repository) which hides the hearts and hunger icons and draws a health bar and number, such as `HP ████░░ 75/100`, where the hearts were.
Anyone who declines it sees one row of hearts and the number above the hotbar.
