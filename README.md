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
