Beyond The Multiverse
=====================

A NeoForge 1.21.1 mod (mod id `btm`). Universes and planets are plain datapack JSON, so you can add your own
without any Java. To make your own, copy `examples/starter_pack/` (one universe, planet, power, skill tree and quest) and
follow its [README](examples/starter_pack/README.md). `examples/test_pack/` shows more features (universe 616, Frost).

Requires GeckoLib and Player Animation Library. Curios API is optional.

Portal Device
-------------

The Portal Device (`btm:portal_device`) is crafted from quartz (Q), iron ingots (I), a diamond (D) and a blaze rod (B):
`QIQ` / `IDI` / `QBQ`.

- Hold it in either hand and right-click to open it. With Curios installed it also fits the Wrist slot, and `V`
  (rebindable, under "Beyond The Multiverse") opens it from there. It cannot be opened in combat.
- The hologram shows one universe at a time as a ring of planet cubes. Drag to orbit, scroll to zoom, click a planet,
  then press Travel. The arrows by the title switch universe.
- Travel opens a portal about 3 blocks in front of you. For 10 seconds anyone who touches it travels to that planet,
  so friends can follow. Each player goes through a given portal once.
- The device cooldown starts when the portal opens.

Oxygen Mask
-----------

On a planet without air, such as Ash Moon, you need [breathing gear](#oxygen-deprivation-and-breathing-gear). The Oxygen Mask
(`btm:oxygen_mask`) is crafted from leather (L), iron ingots (I), glass (G) and copper ingots (C): `L L` / `IGI` / `C C`.
Wear it as a helmet. It gives no armour and never breaks or runs out.

Powers
------

A power is a set of up to 5 abilities (flight, an energy blast...), or several such sets you switch between. Each
power is unlocked by an advancement, a Power Core item or a quest. Unlocked powers are kept through death and relog. You can own any number of
powers and equip up to 3; one of them is selected, and its abilities fill the 5 ability slots.

- **Unlock**: earn the power's advancement, use a Power Core that holds it, or finish its quest (see
  [Finding powers](#finding-powers-cores-and-quests)); the Codex says how. Chat shows "Power unlocked" and the power goes into the first empty power
  slot (and is selected if nothing was).
  The built-in ones:
  - **Pyromancer** (set foot on Ember Prime): `R` Fireball (bursts in flame on impact, sets foes alight), `B` Flame Dash
    (dash 8 blocks, leaves a burning trail), `Z` Inferno Ring (a ring of fire rushes out 6 blocks, throwing foes),
    `N` Meteor (mark the ground under the crosshair; a meteor lands a second later), and Ember Soul, always on: immune
    to fire and lava, melee attackers catch fire, embers trail you while sprinting.
  - **Stormcaller** (kill a mob, the vanilla "Monster Hunter" advancement): `R` Lightning Bolt (a bolt from the sky onto
    what you aim at, 32 blocks), `B` Chain Lightning (an arc from your hand jumps through up to 5 mobs), `Z` Thunder Leap
    (leap up and forward, no fall damage, land in a crackling shockwave), `N` Storm Shield (6 absorption hearts for 6 s,
    orbiting sparks, melee attackers get zapped), and Static Charge, always on: +20% speed, every 6th melee hit discharges
    for +4 damage. Not vanilla lightning: no fire, no charged creepers or pig conversion, no burnt items.
  - **Voidwalker** (enter the Nether): `R` Void Step (step up to 12 blocks towards the crosshair, rift tears at both
    ends), `B` Void Lance (a dark violet beam, 24 blocks, pierces every mob along it until a block), `Z` Gravity Well (a
    singularity at the crosshair drags mobs in for 3 s, then collapses in a shockwave), `N` Shadow Cloak (5 s invisible
    and 30% faster; attacking ends it; hunting mobs lose you), and Abyssal Sight, always on: night vision, and mobs
    within 16 blocks that are hunting you get a violet outline only you can see.
  Power damage follows the server's PvP and team rules, and no power breaks blocks or starts block fires.
- **Screen effects**: the FOV kick on dashes and the camera shake from big impacts can be turned off with
  `screenEffects` (Mods > Beyond The Multiverse > Config, or `config/btm-client.toml`).
- **Powers screen**: `K` opens it. It has three tabs, **Loadout · Skill tree · Codex**: click a tab, or use Left/Right
  (or Tab/Shift+Tab). The screen remembers the last tab until the game closes.
  - **Loadout**: the 3 power slots across the top, under them the shown power's abilities laid out like the HUD (a
    padlock on an ability its skill tree has not unlocked yet), its set switcher arrow if it has several sets, and its
    mastery bar; below, every power you own. Click a power, then a slot, to equip it; click a filled slot with nothing
    picked to empty it. Equipping is refused in combat. Hover an ability for its description, upgrades included.
  - **Skill tree**: pick a power on the left (powers without a tree are dimmed and show "No skill tree"). The header
    shows what you can spend ("3 skill points", or "Levels: 12" for a tree paid in XP levels) and the power's mastery.
    Drag to pan the tree, scroll to move it up and down (Shift+scroll: sideways). Nodes are gold when owned, bright with
    a pulsing outline when you can buy them, normal when you can't afford them yet, padlocked when they need an
    advancement, and dim while the nodes they require are missing. Hover a node for its effect (e.g. "Fireball Damage
    6 → 8"), cost, mastery and advancement needs and required nodes; click it to buy it. "Reset tree" asks for a
    second click within 3 seconds, then gives back every point and XP level you paid. Buying and resetting are refused
    in combat.
  - **Codex**: every power in the game. Ones you haven't unlocked show a dark silhouette, "???" abilities and how to
    unlock them (the power's `hint`, else the unlock advancement's description, else "Hidden"), with the quest's
    progress if there is one; "Powers found X/Y" per universe.
- **Use**: `R`, `B`, `Z`, `N`, `M` use abilities 1-5 of the selected power (in the order of its file). `Y` switches to
  the next equipped power, `H` to the selected power's next ability set (each power remembers its set); both work in
  combat and name the new choice above the hotbar. Passive abilities (strength, speed, flight...) of every equipped
  power, and every set, stay on; switching only changes what the 5 keys fire. Flight works like creative: double-tap
  jump. All keys are under "Beyond The Multiverse" in Controls.
- **HUD**: next to the hotbar, the selected power's icon (pips above it for which equipped power, "2/3" in its corner
  for its set) and the 5 ability slots with icons, key letters (a green dot for always-on abilities) and cooldowns.
  A thin bar along the bottom of the power's icon is its mastery XP towards the next level; a locked ability shows a
  padlock.
- **Mastery and skill points**: powers with a skill tree level up as you use them. Each ability use, each mob hit and
  each kill with the power gives it mastery XP (the amounts depend on the tree); a level-up plays a sound and shows
  "Pyromancer mastery 3 · +1 skill point" above the hotbar. Skill points are spent in that power's tree only. Some
  nodes also need a mastery level or an advancement, such as Firestarter (defeat 25 mobs with Fireball).
- **Cooldowns** belong to each ability: switching away and back does not reset them.
- **Power slots**: 3 by default. Server owners set `powerSlots` (1-3) in `<world>/serverconfig/btm-server.toml`. Lowering
  it empties the extra slots at the next login; the powers stay unlocked.
- **Commands** (permission level 2): `/btm power grant <targets> <power>`, `/btm power revoke <targets> <power>`
  (also revokes the unlock advancement, so it can be earned again), `/btm power list [<target>]`. Quest
  commands are under [Finding powers](#finding-powers-cores-and-quests), skill and mastery commands under
  [Skill trees](#skill-trees). `/btm check [<namespace>]` lists the mistakes in packs, see [Check your pack](#check-your-pack).
- The Portal Device shows "Powers found X/Y" for each universe that lists powers.

### Known limits

- Cooldowns reset on death and relog.
- A fire resistance potion drunk while Ember Soul is on merges into it and ends when you unequip the Pyromancer.
- `R`, `B`, `Z`, `N`, `M`, `Y` and `H` may clash with other mods' keys (Z is often zoom; `G` was avoided because Curios opens its inventory with it). Rebind them in Controls.
- Revoking a power whose advancement is also a planet's lock keeps the advancement, so the planet stays visible, and
  the power comes back at the next login.

Adding a universe
-----------------

Files go in a datapack, under your own namespace (`mypack` below):

```
mypack/
  pack.mcmeta                                  {"pack": {"pack_format": 48, "description": "..."}}
  data/mypack/btm/universe/<name>.json         one universe
  data/mypack/btm/planet/<dimension>.json      optional, one per dimension
  data/mypack/dimension/<dimension>.json       a normal vanilla dimension file, if you add a new dimension
```

### Universe: `data/<namespace>/btm/universe/<name>.json`

```json
{
  "number": "616",
  "name": "universe.mypack.frost",
  "dimensions": ["mypack:frost_world"],
  "powers": []
}
```

| Field        | Required | Meaning |
|--------------|----------|---------|
| `number`     | yes      | Label shown on the device. It sorts as a string, so zero-pad it (`"002"`, not `"2"`). Duplicates are allowed. |
| `name`       | yes      | Translation key for the universe name. |
| `dimensions` | yes      | Dimension ids this universe owns, in the order the device lists them. |
| `powers`     | no       | Power ids found in this universe, default `[]`. Only used for "Powers found X/Y" on the device; powers work everywhere. An id that is not a power logs a WARN. |

### Planet: `data/<namespace>/btm/planet/<path>.json`

The file's id is the dimension it describes: `data/mypack/btm/planet/frost_world.json` describes `mypack:frost_world`,
and `data/minecraft/btm/planet/the_nether.json` describes `minecraft:the_nether`. Every field is optional, and a dimension
without a planet file gets all the defaults.

```json
{
  "name": "planet.mypack.frost_world",
  "description": "planet.mypack.frost_world.desc",
  "gravity": 0.8,
  "breathable": true,
  "landing": { "x": 0, "z": 0, "y": 80 },
  "lock": "minecraft:story/mine_diamond"
}
```

| Field         | Default | Meaning |
|---------------|---------|---------|
| `name`        | `dimension.<namespace>.<path>` | Translation key. Untranslated, the device shows the dimension id. |
| `description` | none    | Translation key. Untranslated, the device shows the raw key. |
| `gravity`     | `1.0`   | Gravity multiplier; must be greater than 0. |
| `breathable`  | `true`  | `false`: the device shows "No air", and players there get [Oxygen Deprivation](#oxygen-deprivation-and-breathing-gear) and run out of air without breathing gear. |
| `landing`     | server spawn x/z | Where travel arrives. `y` is the feet position; leave it out to search for ground. Travel always lands on safe ground, or builds a small obsidian platform. |
| `lock`        | none    | Advancement id. Until the player has it, the planet is hidden. An advancement that does not exist keeps the planet locked (and logs a WARN). |
| `hologram`    | `btm:textures/hologram/planet/default.png` | Texture id for the planet's cube on the device. The texture comes from a resource pack (see below). |

### Oxygen Deprivation and breathing gear

Whoever has the effect `btm:oxygen_deprivation` has no oxygen: they lose air as if under water, 15 seconds of bubbles, then
damage. A planet with `"breathable": false` gives it to survival and adventure players, and takes it away when they leave or put
on breathing gear. Planets do not give it to mobs.

The effect works anywhere, so you can use it in commands, potions and your own abilities, on players and on mobs that can drown
(not undead or fish). A planet never removes an effect you gave:

```
/effect give @p btm:oxygen_deprivation 30
```

Only breathing gear protects: one item from the item tag `btm:breathing_gear` worn in any armour slot or, with Curios, any Curios
slot. Water Breathing, Respiration, Conduit Power and the turtle shell are for water and do not help. The tag holds the
[Oxygen Mask](#oxygen-mask). To make your own suit or mask count too, add it in `data/btm/tags/item/breathing_gear.json` (the
`btm` namespace, not yours); with `"replace": true` only yours count:

```json
{
  "values": ["mypack:space_helmet"]
}
```

Arriving on such a planet without gear shows a warning. The gamerule `drowningDamage` also turns this damage off for
players.

### Hologram textures

A planet cube texture is a 64×64 PNG. The easiest start is to copy `default.png` from the mod jar
(`assets/btm/textures/hologram/planet/default.png`) and repaint the six faces, keeping the frame and ring areas as they are.
Put it in a resource pack, e.g. `assets/mypack/textures/hologram/frost_world.png`, and set
`"hologram": "mypack:textures/hologram/frost_world.png"`. Use blues and partial transparency so it matches the hologram.

| Area | Pixels (x1,y1)-(x2,y2) | Notes |
|------|------------------------|-------|
| up    | (16,0)-(32,16)  | bottom edge of the square is the north edge |
| down  | (32,0)-(48,16)  | |
| east  | (0,16)-(16,32)  | top row is the top of the cube (same for the other sides) |
| north | (16,16)-(32,32) | |
| west  | (32,16)-(48,32) | |
| south | (48,16)-(64,32) | |
| frame | (0,32)-(16,48)  | the glowing outer shell, used on all six faces; keep it |
| ring  | (40,40)-(64,64) | the circle under the cube; keep it |

Everything else is unused.

### Rules

- A dimension belongs to exactly one universe. If two universes list the same dimension, the one whose id sorts first
  (as a `namespace:path` string) keeps it, and the log shows an ERROR naming both universes and the dimension.
- Dimensions no universe lists join Universe-001 (`btm:base`).
- A universe that lists a dimension that does not exist logs a WARN and skips it.
- A universe with no planet the player can see is hidden.
- A malformed universe or planet file (bad JSON, a missing required field, a wrong type, gravity of 0 or less) stops
  the world loading, and the log names the file and the pack it came from.
- Unknown or misspelled fields are ignored when the world loads; [`/btm check`](#check-your-pack) lists them.
- Universes, planets and dimensions are read when the world starts. After adding or changing them, restart the world
  (`/reload` is not enough, and a new dimension only exists after a restart).

### Names

Datapacks cannot carry translations. Put them in a resource pack at `assets/<namespace>/lang/en_us.json`:

```json
{
  "universe.mypack.frost": "Frost",
  "planet.mypack.frost_world": "Frost World",
  "planet.mypack.frost_world.desc": "Cold, light gravity"
}
```

Without one, the device shows the raw universe key and description key, and the dimension id as the planet name.

### Install and share a pack

Starting the game (or a server) with BTM makes a `universes` folder next to `mods`. Put packs there, as a folder, a `.zip` or a
`.jar`. Every pack in it is on in every world, and its names and textures are on too, so nothing goes in `datapacks` or
`resourcepacks`.

- `pack.mcmeta` must sit directly inside the folder or zip. Zip what is *inside* your pack folder, not the folder itself;
  the log names every pack it ignored for this.
- Restart the game after adding a pack. After editing one, reopen the world, `/reload` or press `F3` + `T` as usual.
- On a server, put the pack in the server's `universes` folder, and in each player's too for the names and textures.
- A broken universe, planet, power or dimension stops **every** world from opening until you fix it or take the pack out.
  `logs/latest.log` names the file.

**As a mod:** a pack can also be a `.jar` in the `mods` folder. Copy `META-INF/neoforge.mods.toml` from
[`examples/starter_pack`](examples/starter_pack) into the pack, change `mypack` in it to your pack's name, zip the pack and rename
`.zip` to `.jar`. It then shows in the mod list, and players without BTM are told they need it. Without that file the pack
still loads, but NeoForge shows a warning about the `.jar` on every start.

### Check your pack

`/btm check` (permission level 2, also from the console) lists the mistakes in every pack's `btm` files, `/btm check mypack` only those
in `data/mypack`:

```
Checked 14 files: 1 error, 1 warning
✖ data/mypack/btm/power/my_power.json: missing field "name"
⚠ data/mypack/btm/power/my_power.json: unknown field "abilities[0].cooldwon", did you mean "cooldown"?
```

- It finds broken files, misspelled fields and folders, and powers, dimensions and advancements that don't exist. When a player runs
  it, it also finds names without text and missing textures in that player's resource packs.
- It reads the files as they are now, so **edit, check, then restart**: a broken universe, planet, power, quest or tree
  still stops the world loading. (A quest or tree that isn't valid JSON at all is only skipped, with an ERROR in the log.) It
  changes nothing itself.
- File names must be lowercase without spaces (`a-z`, `0-9`, `_`, `-`, `.`). The game skips any other file and only the log says so.
- Run `/reload` first if you just added the pack or a new namespace folder.
- Chat shows the first 20 problems, the log all of them.

### Trying the example pack

Copy the `examples/test_pack` folder into the `universes` folder and restart the game. Universe 616 (Frost) appears on the Portal Device with one planet, `testpack:frost_world` (snowy plains,
gravity 0.8). It also adds the power Frost Step (`testpack:frost_step`: speed and leap, unlocked by mining stone),
Frost Heart (`testpack:frost_heart`: an ice blast and damage resistance, from a two-step quest or a Power Core that 2% of
strays killed by a player drop), and Hidden Gift (`testpack:hidden_gift`), which only a command gives (it is used by the tests).
Guardian (`testpack:guardian`, `/btm power grant @s testpack:guardian`) shows heal, shield and summon, with a skill tree
that upgrades one number of each. Frost Step has a small
skill tree paid in XP levels (`data/testpack/btm/skill_tree/frost_step.json`): a leap upgrade, a speed passive, and a
node that unlocks its damage resistance, which also needs Frost Step mastery 2 (its mastery XP comes from leaps and
from every minute it is equipped). Apprentice (`testpack:apprentice`) and its tree are test fixtures: only a command
gives the power.

Adding a power
--------------

Power files go in a datapack next to universes: `data/<namespace>/btm/power/<name>.json`. The file's id is the power
id (`data/mypack/btm/power/flame_flight.json` is `mypack:flame_flight`).

```json
{
  "name": "power.mypack.flame_flight",
  "description": "power.mypack.flame_flight.desc",
  "icon": "mypack:textures/power/flame_flight.png",
  "unlock": "mypack:defeat_cinder_king",
  "abilities": [
    { "type": "btm:flight", "speed": 1.5 },
    { "type": "btm:energy_blast", "damage": 6, "cooldown": 40, "color": "#FF7A1A" }
  ]
}
```

A power with several ability sets uses `ability_sets` instead of `abilities` (see `data/btm/btm/power/flame_flight.json`):

```json
  "ability_sets": [
    { "name": "power.mypack.flame_flight.set.flight", "abilities": [ { "type": "btm:flight" } ] },
    { "name": "power.mypack.flame_flight.set.inferno", "abilities": [ { "type": "btm:energy_blast", "damage": 10, "cooldown": 100 } ] }
  ]
```

| Field         | Required | Meaning |
|---------------|----------|---------|
| `name`        | yes      | Translation key. |
| `description` | no       | Translation key. |
| `icon`        | no, default `btm:textures/power/default.png` | 16×16 texture id from a resource pack, e.g. `assets/mypack/textures/power/flame_flight.png`. |
| `unlock`      | no       | Advancement id; earning it unlocks the power. Any advancement trigger works. Without it the power comes only from [cores, quests](#finding-powers-cores-and-quests) or commands; an advancement that does not exist logs a WARN and means the same. |
| `hint`        | no       | Translation key for the Codex's "How to unlock" line. Default: the `unlock` advancement's description, else "Hidden". |
| `abilities`   | this or `ability_sets` | 1 to 5 abilities, in key order (ability 1 is on `R`). Each entry has `"type"`, that type's settings, and an optional `"icon"` texture id (default `<type namespace>:textures/ability/<type path>.png`, else the power's icon). |
| `ability_sets` | this or `abilities` | One or more sets, each `{"name": optional translation key, "abilities": [1 to 5 abilities]}`. `H` cycles them. |

To list the power in a universe, add its id to the universe's `powers`. Names and descriptions go in a resource pack's
lang file, as for universes.

### Ability types

Every setting is optional unless marked required. `cooldown` is in ticks (20 = 1 second). A value outside its range stops the world loading,
and the error names the setting.

| Type | Kind | Settings (default, range) | What it does |
|------|------|---------------------------|--------------|
| `btm:flight` | passive | `speed` 1.0 (0.1–5) | Double-tap jump to fly, as in creative. Flying speed is vanilla × `speed`. |
| `btm:strength` | passive | `amount` 4.0 (0–100) | `+amount` attack damage. |
| `btm:speed` | passive | `amount` 0.3 (0–5) | `+amount` × base movement speed (0.3 = 30% faster). |
| `btm:damage_resistance` | passive | `amount` 0.2 (0–0.8) | Incoming damage × (1 − `amount`). Several multiply together. |
| `btm:night_vision` | passive | none | Night vision while equipped. |
| `btm:leap` | active | `power` 1.2 (0.1–5), `cooldown` 40 (0–6000), `safe_fall` 10 (0–64) | Launches you along your look. While equipped, `safe_fall` more blocks of fall without damage. |
| `btm:energy_blast` | active | `damage` 6.0 (0–100), `speed` 1.5 (0.1–3.9), `range` 32 (1–128), `cooldown` 40 (0–6000), `color` `"#3FA9FF"` | A straight projectile from your eyes. Hits the first living thing for `damage`, stops at blocks without breaking them, vanishes after `range` blocks. Follows the server's PvP setting. |
| `btm:short_teleport` | active | `distance` 8 (1–64), `cooldown` 60 (0–6000) | Teleports you up to `distance` blocks along your look, stopping before blocks. Nothing happens (and no cooldown) if there is less than 1 block of room. |
| `btm:heal` | active | `amount` 6.0 (0.5–100), `duration` 0 (0–1200), `radius` 0 (0–16), `cooldown` 200 (0–6000), `color` `"#5BE07A"` | Heals `amount` health (2 = one heart): at once, or with a `duration` in equal parts, one a second. Heals you, or with a `radius` every [friend](#friends-and-summons) in sight within it. Nothing happens (and no cooldown) if none of them is hurt. Healing over time ends for someone who dies, leaves or changes dimension; casting again restarts it. |
| `btm:shield` | active | `hearts` 4 (2–40), `duration` 200 (1–6000), `radius` 0 (0–16), `cooldown` 300 (0–6000), `color` `"#7FC8FF"` | Absorption `hearts` (an odd number rounds up) for `duration` ticks, for you or every friend in sight within `radius`. Casting again refills it. A stronger absorption is left alone; if everyone has one, nothing happens. |
| `btm:summon` | active | `entity` (required, entity type id), `count` 1 (1–8), `strength` 1.0 (0.1–10), `duration` 600 (20–12000), `cooldown` 600 (0–6000), `color` `"#C79BFF"` | Calls `count` mobs that fight for you for `duration` ticks. `strength` multiplies their health and the damage they deal, arrows and blasts included. See [below](#friends-and-summons). |

An ability key fires that one ability of the selected power's selected set, if it is active and off cooldown; each
ability has its own cooldown. Passives of every set of every equipped power are on. Two equipped powers with the same
passive both apply.

### Friends and summons

A **friend** is you, any other player who is not on another team, and your own tamed pets and summons. A player without a
team counts as a friend, so without teams your heals and shields also reach rivals nearby, and your summons never attack
them. Put players on teams (`/team`) for PvP.

```json
{ "type": "btm:summon", "entity": "minecraft:wolf", "count": 2, "strength": 1.5, "duration": 900, "color": "#9FE8FF" }
```

- `entity` can be any mob, also from other mods. An unknown id or something that is not alive (a boat) stops the world
  loading. Types in the entity type tag `btm:not_summonable` (add your own in
  `data/btm/tags/entity_type/not_summonable.json`) and living things that are not mobs (armor stands) load, but the key
  does nothing and the log says why once. The tag holds the ender dragon and the wither (bosses), the bee (fills hives and
  never attacks), the villager (keeps beds and job sites claimed) and the shulker (its copies are real).
- They appear on safe, dry ground within 4 blocks that you can see. Nothing happens if there is none.
- They attack what you hit and what hits you, within 32 blocks of you, and otherwise follow you. Mobs without an attack
  only follow. Wardens and piglins sometimes don't join in, because they also need a reason of their own.
- They leave after `duration`, and when you die, log out, change dimension, or lose or unequip the power. Casting again
  replaces your earlier summons of the same power and entity type.
- They drop no items or XP, can't be used, ridden, leashed, split or converted, and don't change blocks. Their kills are
  yours: loot, XP, mastery and `btm:ability_kill`. Killing a summon counts as no kill.
- Friends take no damage, but a ravager's roar still knocks them back.
- On Peaceful, hostile monsters still vanish at once, summoned or not. Undead ones don't burn in the sun.

### Rules

- A malformed power file (unknown `type`, wrong setting type, value out of range, an empty set or one with more than 5
  abilities, both or neither of `abilities` and `ability_sets`) stops the world
  loading and the log names the file. Unknown fields are ignored.
- Power files are read when the world starts. After adding or changing one, restart the world (`/reload` is not enough).
- If a pack is removed, its powers are unequipped but stay unlocked in the player data, so they return with the pack.

### Adding an ability type (Java)

Mods can add new ability types to the `btm:ability_type` registry; packs then use them as `"type": "<modid>:<name>"`.

```java
public interface Ability {                                          // com.plaguegiver132.btm.power
    AbilityType<?> type();
    default boolean active() { return false; }                      // fires from the slot key
    default int cooldown() { return 0; }                            // ticks, active abilities only
    default boolean activate(ServerPlayer p) { return false; }      // true = fired, start cooldown
    default void apply(ServerPlayer p, ResourceLocation id) {}      // passive on; id is unique per slot+ability, use it for modifiers
    default void remove(ServerPlayer p, ResourceLocation id) {}     // passive off
    default void tick(ServerPlayer p) {}                            // every 20 ticks while equipped
    default float modifyIncomingDamage(ServerPlayer p, DamageSource s, float amount) { return amount; }
    Component describe();                                           // one line for the Powers screen
}
public record AbilityType<A extends Ability>(MapCodec<A> codec) {}
```

```java
public record JumpBoostAbility(int level) implements Ability {
    public static final MapCodec<JumpBoostAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("level", 0, 4, 1).forGetter(JumpBoostAbility::level)
    ).apply(i, JumpBoostAbility::new));

    public static final DeferredRegister<AbilityType<?>> TYPES = DeferredRegister.create(BtmAbilities.REGISTRY_KEY, "mymod");
    public static final DeferredHolder<AbilityType<?>, AbilityType<JumpBoostAbility>> TYPE =
            TYPES.register("jump_boost", () -> new AbilityType<>(CODEC));   // call TYPES.register(modEventBus) in your mod constructor

    @Override public AbilityType<?> type() { return TYPE.get(); }
    @Override public void tick(ServerPlayer p) { p.addEffect(new MobEffectInstance(MobEffects.JUMP, 40, level, true, false)); }
    @Override public Component describe() { return Component.literal("Jump boost " + (level + 1)); }
}
```

The server decides everything: `activate`, `apply`, `remove` and `tick` run only on the server.

Skill trees upgrade a setting by encoding the ability to JSON, changing the number and decoding it again, so a setting
can only be upgraded if it is always written when encoding. DFU's `optionalFieldOf(name, default)` leaves out values
equal to the default, so declare numeric settings with btm's public helpers in
`com.plaguegiver132.btm.power.ability.Settings` instead (as the example above does); they always write the value and
their range error names the setting:

```java
Settings.intSetting("cooldown", 0, 6000, 40).forGetter(LeapAbility::cooldown)  // name, min, max, default
Settings.floatSetting("power", 0.1f, 5f, 1.2f).forGetter(LeapAbility::power)
Settings.colorSetting("color", 0x3FA9FF).forGetter(EnergyBlastAbility::color)  // "#RRGGBB" in JSON
```

A tree node naming a setting your codec does not write is a load error.

Finding powers: cores and quests
--------------------------------

Besides its `unlock` advancement, a power can come from a Power Core item or from a quest. Both are datapack JSON, and a
power can use any mix of the three. The example pack's Frost Heart has no `unlock`, a quest, and a core that strays drop.

### Power Cores

`btm:power_core` holds one power, in its data component `btm:power` (a power id). Right-clicking it unlocks the power and
uses up the core. It is kept, and says why, if the player already has the power or if the power does not exist. The
tooltip shows the power's name, and "Already unlocked" once you have it. In creative:
`/give @s btm:power_core[btm:power="btm:pyromancer"]`.

A core works anywhere an item with components does. In a loot table, set the component with `minecraft:set_components`
(`data/mypack/loot_table/stray_core.json`):

```json
{
  "type": "minecraft:entity",
  "pools": [
    {
      "rolls": 1,
      "entries": [
        {
          "type": "minecraft:item",
          "name": "btm:power_core",
          "functions": [
            { "function": "minecraft:set_components", "components": { "btm:power": "mypack:frost_mage" } }
          ]
        }
      ]
    }
  ]
}
```

To drop that from an existing mob or chest without replacing its loot table, add it with NeoForge's `neoforge:add_table`
loot modifier (`data/mypack/loot_modifiers/stray_core.json`):

```json
{
  "type": "neoforge:add_table",
  "conditions": [
    { "condition": "neoforge:loot_table_id", "loot_table_id": "minecraft:entities/stray" },
    { "condition": "minecraft:killed_by_player" },
    { "condition": "minecraft:random_chance", "chance": 0.02 }
  ],
  "table": "mypack:stray_core"
}
```

and list the modifier in `data/neoforge/loot_modifiers/global_loot_modifiers.json` (a modifier not listed does nothing):

```json
{
  "replace": false,
  "entries": ["mypack:stray_core"]
}
```

As a recipe result (`data/mypack/recipe/frost_core.json`):

```json
{
  "type": "minecraft:crafting_shaped",
  "category": "misc",
  "pattern": ["III", "ISI", "III"],
  "key": { "I": { "item": "minecraft:blue_ice" }, "S": { "item": "minecraft:nether_star" } },
  "result": { "id": "btm:power_core", "count": 1, "components": { "btm:power": "mypack:frost_mage" } }
}
```

### Quest file: `data/<namespace>/btm/quest/<path>.json`

The file's id is the power it gives (like skill trees): `data/mypack/btm/quest/frost_mage.json` is the quest for
`mypack:frost_mage`. A quest whose power does not exist logs a WARN and is ignored.

```json
{
  "steps": [
    { "text": "quest.mypack.frost_mage.arrive",
      "criterion": { "trigger": "minecraft:location", "conditions": { "player": { "location": { "dimension": "mypack:frost_world" } } } } },
    { "text": "quest.mypack.frost_mage.strays", "count": 10,
      "criterion": { "trigger": "minecraft:player_killed_entity", "conditions": { "entity": { "type": "minecraft:stray" } } } }
  ]
}
```

| Field | Default | Meaning |
|---|---|---|
| `steps` | required, 1–32 | The steps, done in order. Finishing the last one unlocks the power. |
| `text` | required | Translation key for what to do. |
| `count` | `1` | 1–10000: how many times the criterion must be met. |
| `criterion` | required | Exactly an advancement criterion: `trigger` and `conditions`. Vanilla, btm (`btm:ability_used`, `btm:ability_kill`) and other mods' triggers all work. |

- Every player who doesn't have the power is on its quest, with nothing to accept. Only the current step counts: strays
  killed before arriving in the frost world don't.
- `count` counts how often the criterion fires, not items: for "collect 10 ice", put the amount in the
  `minecraft:inventory_changed` conditions and leave `count` out.
- For "travel to a place", use `minecraft:location` as above: it also counts for a player who is already there, which
  `minecraft:changed_dimension` does not.
- Each count shows "Frost Mage: Defeat strays 3/10" above the hotbar. A finished step plays a sound and shows the next one
  in chat. The Codex shows a locked power's quest: finished steps, the current one with its count, and "???" for later ones.
- Progress is kept through death and relog. It is dropped when the power is unlocked in any way, so a revoked power's
  quest starts again.
- Quests reload with `/reload`. If a quest was edited, players keep their step number and count; a count that is now
  enough finishes the step, and a step past the end finishes the quest.
- A broken quest (no steps or more than 32, a missing field, `count` out of range, an unknown trigger or bad conditions)
  stops the world loading, and the log names the file and step (the first is step 1). It makes `/reload` fail and the old
  quests stay. A file that is not valid JSON at all is skipped with an ERROR. Unknown fields are ignored.

Commands (permission level 2):

- `/btm quest reset <targets> <power>`: back to the first step.
- `/btm quest skip <targets> <power>`: finishes the current step (the last one unlocks the power).

Skill trees
-----------

Any power can have a skill tree: nodes that upgrade its abilities' settings, unlock abilities, or add passives, bought
with skill points or with XP levels and optionally gated by an advancement or a mastery level. Pyromancer, Stormcaller
and Voidwalker ship with one (`data/btm/btm/skill_tree/`); the example pack has one for Frost Step.

### Tree file: `data/<namespace>/btm/skill_tree/<path>.json`

The file's id is the power it belongs to (like planet files): `data/btm/btm/skill_tree/pyromancer.json` is the tree of
`btm:pyromancer`, and `data/mypack/btm/skill_tree/frost_mage.json` is the tree of `mypack:frost_mage`. A pack can write
a tree for another pack's or mod's power, and replaces an existing tree by using the same path. A tree whose power does
not exist logs a WARN and is ignored.

A tree for a power whose first ability is a `btm:fireball`:

```json
{
  "currency": "skill_points",
  "mastery": { "max_level": 20, "base_xp": 50, "growth": 1.25, "xp": { "use": 1, "hit": 2, "kill": 10 }, "points_per_level": 1 },
  "points_from": [ { "advancement": "minecraft:story/enter_the_end", "points": 2 } ],
  "nodes": [
    { "id": "hot_shot", "x": 0, "y": 0, "cost": 1,
      "effect": { "type": "upgrade", "ability": 0, "setting": "damage", "add": 2 } },
    { "id": "big_bang", "requires": ["hot_shot"], "x": 0, "y": 1, "cost": 2,
      "effect": { "type": "upgrade", "ability": 0, "setting": "radius", "multiply": 1.5 } },
    { "id": "ashwalker", "requires": ["hot_shot"], "x": 1, "y": 1, "cost": 0,
      "condition": "btm:powers/pyromancer/firestarter",
      "effect": { "type": "passive", "ability": { "type": "btm:speed", "amount": 0.1 } } }
  ]
}
```

| Field | Default | Meaning |
|---|---|---|
| `currency` | `"skill_points"` | `"skill_points"` or `"xp_levels"`: what node `cost` is paid in, for the whole tree. An `xp_levels` tree has no skill points: `points_per_level` and `points_from` are ignored (with a WARN if given), and mastery only gates nodes. |
| `mastery` | none | Per-power level and XP bar ([below](#mastery)). |
| `points_from` | `[]` | `{"advancement": id, "points": 1–100}` entries: while the player has that advancement, the tree gets those skill points (also for advancements earned before the tree existed). A missing advancement logs a WARN. |
| `nodes` | required, 1–64 | The nodes. |

Node fields:

| Field | Default | Meaning |
|---|---|---|
| `id` | required | Unique within the tree, `[a-z0-9_]+`. Saved in player data, so don't rename it once players have it. |
| `name` | from the effect ("Fireball Damage", "Unlock Leap", the passive's type name) | Translation key. |
| `description` | from the effect | Translation key. |
| `icon` | the affected ability's icon (upgrade, unlock), the passive's type icon (passive) | Texture id. |
| `x`, `y` | required | Grid position, integers, may be negative (`y` grows downwards). Only used for drawing. |
| `requires` | `[]` | Node ids that must all be owned first. Must exist; no cycles. |
| `cost` | `1` | 0–100, in the tree's currency. |
| `condition` | none | Advancement id the player must have before buying the node. A missing advancement logs a WARN and the node can never be bought. |
| `mastery` | `0` | Mastery level of this power needed before buying (works in both currencies). Above 0 needs a tree `mastery`, and may not exceed its `max_level`. |
| `effect` | required | One of the three effects below. |

Effects:

- `upgrade`: `{"type": "upgrade", "set": 0, "ability": 0, "setting": "damage", "add": 2}`, or `"multiply": 0.8`
  instead of `add` (exactly one of the two). `set` (default 0) and `ability` are 0-based indexes into the power file
  (a power with plain `abilities` has set 0 only). The setting must be a numeric setting of that ability type (see
  [Ability types](#ability-types)). Adds apply before multiplies, several upgrades of one setting stack in node order,
  and int settings (ticks, blocks, hops) are rounded to the nearest whole number. The result must stay in the
  setting's range.
- `unlock`: `{"type": "unlock", "set": 0, "ability": 2}`. That ability is locked until this node is owned: its key does
  nothing, its passive is off, and the HUD and Loadout show it with a padlock.
- `passive`: `{"type": "passive", "ability": {...}}`, any passive ability JSON (e.g. `{"type": "btm:speed", "amount":
  0.1}`). An extra always-on ability while the power is equipped. An active ability here is a load error.

### Mastery

`"mastery": {"max_level": 20, "base_xp": 50, "growth": 1.25, "xp": {"use": 1, "hit": 2, "kill": 10, "time": 0}, "points_per_level": 1}`

| Field | Default | Range | Meaning |
|---|---|---|---|
| `max_level` | 20 | 1–100 | Highest level. At max level XP stops. |
| `base_xp` | 50 | 1–100000 | XP from level 0 to 1. |
| `growth` | 1.25 | 1.0–3.0 | XP to go from level L to L+1 is `round(base_xp * growth^L)`; levels start at 0. With the defaults: 50, 63, 78, 98… |
| `xp.use` | 1 | 0–1000 | Each time an active ability of this power fires. |
| `xp.hit` | 2 | 0–1000 | Each living target damaged by this power's abilities, once per target per use (not per damage tick). Damage dealt by its passives themselves (Static Charge's discharge, Ember Soul burning an attacker, the Storm Shield zap) counts; ordinary melee made stronger by a passive (e.g. `btm:strength`) does not. |
| `xp.kill` | 10 | 0–1000 | Each living target that dies within 5 seconds of being damaged by this power (the power that damaged it last gets it). Players count only where PvP damage is allowed. |
| `xp.time` | 0 | 0–1000 | XP per full minute the power is equipped (any slot), for powers that are mostly passive. |
| `points_per_level` | 1 | 0–10 | Skill points each level gives this tree (ignored in `xp_levels` trees). |

Each level gained shows "Pyromancer mastery 3 · +1 skill point" above the hotbar and plays a level-up sound.

### Skill points and XP levels

Skill points are recalculated, never stored as a running total: earned = mastery level × `points_per_level` + the
`points` of every `points_from` advancement the player has now + points given by command; available = earned − the
current `cost` of every owned node. If that would go below 0 (tree edited, mastery set lower, advancement revoked),
owned nodes are refunded newest first until it doesn't, and nodes whose `requires` are no longer owned are refunded too.
This runs at login, after `/reload` and after every change.

In an `xp_levels` tree, buying a node takes `cost` levels from the player's XP bar, and a reset (or a refund) gives back
exactly the levels that were paid for each node.

Buying needs: the node not owned, all `requires` owned, the `condition` advancement, the `mastery` level, and enough
points or levels. Buying and resetting are refused in combat. The server checks all of it; the screen only asks.

### Advancement triggers

Two new criteria, for conditions like "defeat 25 mobs with Fireball" as ordinary advancement files:

- `btm:ability_used`: an ability of a power fired. Conditions: `power` (power id, optional), `ability` (ability type id
  such as `btm:fireball`, optional), `count` (int range, optional: the player's all-time total of uses matching `power`
  and `ability`).
- `btm:ability_kill`: a power's ability killed something (the same 5-second kill credit as mastery). Conditions:
  `power`, `ability`, `entity` (entity predicate on the victim, optional) and `count` (all-time total of kills matching
  `power` and `ability`). `count` counts every kill of that power/ability whatever the victim was; `entity` only checks
  the kill that triggers the check. So `"entity": {"type": "minecraft:pig"}, "count": {"min": 20}` grants on a pig kill
  once you have 20 kills of any kind.

Pyromancer's Firestarter (`data/btm/advancement/powers/pyromancer/firestarter.json`, id
`btm:powers/pyromancer/firestarter`), used by its tree's Ashwalker node:

```json
{
  "parent": "btm:powers/root",
  "display": {
    "icon": { "id": "minecraft:fire_charge" },
    "title": { "translate": "advancements.btm.powers.firestarter.title" },
    "description": { "translate": "advancements.btm.powers.firestarter.description" },
    "frame": "goal",
    "show_toast": true,
    "announce_to_chat": false
  },
  "criteria": {
    "firestarter": {
      "trigger": "btm:ability_kill",
      "conditions": { "ability": "btm:fireball", "count": { "min": 25 } }
    }
  }
}
```

The built-in condition advancements are `btm:powers/pyromancer/firestarter` (25 Fireball kills),
`btm:powers/stormcaller/chain_reaction` (25 Chain Lightning kills) and `btm:powers/voidwalker/void_runner` (100 Void
Steps), in a "Beyond The Multiverse" advancement tab.

### Commands (permission level 2)

- `/btm skill points <targets> <power> add <amount>`: adds command points (negative takes them away).
- `/btm skill points <targets> <power> set <amount>`: changes command points so the available points become exactly
  `<amount>`. Command points stay between -1,000,000 and 1,000,000. Both refuse an `xp_levels` tree.
- `/btm skill unlock <targets> <power> <node>`: gives the node for free, ignoring requires, condition, mastery and
  cost. A free node costs no points, and a reset refunds nothing for it (no XP levels either).
- `/btm skill reset <targets> <power>`: like the Reset tree button (works in combat).
- `/btm mastery add <targets> <power> <xp>` and `/btm mastery set <targets> <power> <level>` (capped at `max_level`).
- `/btm skill info <target> <power>`: mastery level and XP, available skill points, owned nodes.

### Rules

- A broken tree (a missing or wrongly typed field, a value out of range, unknown `requires`, a cycle, a duplicate id, a
  bad `set` or `ability` index, a setting the ability doesn't have or that isn't a number, a node `mastery` with no
  tree `mastery` or above `max_level`, an active ability in a `passive` node, or upgrade nodes that together push a
  setting out of its range) stops the world loading, and the log names the file and node. A file that is not
  valid JSON at all is skipped with an ERROR. Unknown fields are ignored.
- Trees, unlike powers, reload with `/reload`. A broken tree makes `/reload` fail and the old trees stay.
- Player progress is kept per power, also when the power is revoked: if a tree or its pack goes away, the saved nodes
  stay untouched and come back with it. A saved node that is no longer in its tree is dropped once and refunded.
- Progress is kept through death and relog.
- Built-in trees never lock abilities the built-in powers already have.

Building
--------

`./gradlew build` builds the jar into `build/libs/`. `./gradlew runGameTestServer` runs the GameTests; it copies the packs
in `examples` into its own world (`run/gametestworld`) first.
