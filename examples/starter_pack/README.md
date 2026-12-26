Starter pack
============

A small pack to copy and make your own: one universe with one planet, and one power with a skill tree and a quest. The
same folder is both a datapack (the `data` folder: what exists) and a resource pack (the `assets` folder: its names).

1\. Try it as it is
-------------------

1. Start Minecraft once with BTM. It makes a `universes` folder next to your `mods` folder.
2. Copy the whole `starter_pack` folder into `universes`. `pack.mcmeta` must sit directly inside `starter_pack`.
3. Restart the game and open a world (on a server: restart it).

You should then see:

- **My Universe** on the Portal Device (`/give @s btm:portal_device`), with one planet, **My Planet**: a cherry grove world.
- **My Power** in the Codex (press `K`), locked, with its hint and quest.

To test quickly, in a world with cheats on:

| Command | What it does |
|---------|--------------|
| `/btm quest skip @s mypack:my_power` | Finishes the current quest step. Run it twice to unlock the power. |
| `/btm power grant @s mypack:my_power` | Gives the power at once, without the quest. |
| `/btm power revoke @s mypack:my_power` | Takes it away again, so the quest starts over. |
| `/btm skill points @s mypack:my_power add 5` | Gives 5 skill points for the tree. |
| `/btm mastery set @s mypack:my_power 5` | Sets the power's mastery level, which the last node needs. |

`R` fires the blast and `B` leaps. The third ability has a padlock until you buy Tough Skin in the skill tree.

2\. The files
-------------

| File | What it is | What to change |
|------|------------|----------------|
| `pack.mcmeta` | Tells the game this folder is a pack. | `description`. Leave the numbers alone. |
| `data/mypack/btm/universe/my_universe.json` | The universe. | `number` (its label, also the sort order), and the lists of planets (`dimensions`) and `powers`. |
| `data/mypack/btm/planet/my_planet.json` | How the planet behaves. | `gravity` (1.0 is normal), `breathable`, or add a `lock` or a landing place. |
| `data/mypack/dimension/my_planet.json` | The world itself, a vanilla dimension file. | `biome`, for example `minecraft:desert`. Chunks you already visited keep the old biome. |
| `data/mypack/btm/power/my_power.json` | The power. | `abilities`: 1 to 5, in key order, with their numbers. |
| `data/mypack/btm/skill_tree/my_power.json` | The power's skill tree. | `nodes` (what they do, cost and position) and `mastery` (XP per use, hit and kill). |
| `data/mypack/btm/quest/my_power.json` | The quest that unlocks the power. | `steps`: the mob in `type`, and `count`. |
| `assets/mypack/lang/en_us.json` | Every name and text. | The text on the right of each `:`. Start here. |
| `META-INF/neoforge.mods.toml` | Only for a `.jar` in the `mods` folder (part 5). | `displayName`, `description` and `version`. |

In the skill tree, `"ability": 0` is the first ability in the power file, `1` the second, and so on. If you reorder or
remove abilities, fix those numbers.

Every field and ability type is explained in the [main README](../../README.md).

3\. Rename it
-------------

Do this before you play seriously: worlds save planets and powers under their ids, so after a rename the old planet's
builds and the players' old unlocks are not carried over. Use only `a-z`, `0-9` and `_` in ids and file names.

**Your pack's name (`mypack`)**: rename the folders `data/mypack` and `assets/mypack`, then find and replace `mypack` in all the
`.json` files. Pick a name no other pack uses.

**The planet (`my_planet`)**: these must all match:

- the file names `dimension/my_planet.json` and `btm/planet/my_planet.json`
- `mypack:my_planet` in the universe's `dimensions` and in the quest's first step

**The power (`my_power`)**: these must all match:

- the file names `btm/power/my_power.json`, `btm/skill_tree/my_power.json` and `btm/quest/my_power.json`
- `mypack:my_power` in the universe's `powers`

**The universe (`my_universe`)**: only its file name; nothing else refers to it.

**Text keys** such as `power.mypack.my_power`: each key in a `data` file must be written exactly the same in `en_us.json`.
Replacing the same word in every `.json` file keeps them matching.

**`META-INF/neoforge.mods.toml`**: change `mypack` there too, in both places.

You can also rename the `starter_pack` folder itself.

4\. See your changes
--------------------

Edit the files in `universes/starter_pack`.

Right after editing, before you reload or restart, run `/btm check mypack` in the game. It lists the mistakes in your files, such as a
misspelled field, a missing name or a power that doesn't exist.

| You changed | Do this |
|-------------|---------|
| Skill tree or quest | `/reload` |
| Universe, planet, dimension or power | Leave the world and open it again (server: restart) |
| Names in `en_us.json` | `F3` + `T` |

If no world opens after a change, a file has a mistake: `logs/latest.log` names the file. A misspelled field
name doesn't stop the world, it is just ignored: when a change does nothing, run `/btm check mypack`.

5\. Share it
------------

Open the `starter_pack` folder, select everything **inside** it and zip that. Others then put the zip in their `universes` folder.

To make it a mod instead, rename the `.zip` to `.jar` (turn on File name extensions in Windows Explorer to see the ending). Others
put it in their `mods` folder next to BTM. Put a pack in one of the two folders, not both.
