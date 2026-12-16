# Skills

Skills that level up as players play and unlock benefits, for [Arbor](https://github.com/Arborworks/arbor) (Minecraft 26.3).
A port of the [SimpleSkills](https://github.com/Dans-Plugins/SimpleSkills) plugin by Dan's Plugins, written from its documentation.
Players need no client mod. Requires Arbor 0.8.0. This version has **no importer** for the plugin's saved data.

## Install

Put `skills.jar` into the server's `mods/` folder and restart. Config (optional): `config/skills.properties`.

## Skills

| Skill | Experience from | Benefit (chance grows with level) |
| --- | --- | --- |
| Mining | ores with a pickaxe good enough for the ore to drop | an extra raw drop of the ore |
| Quarrying | stone-like blocks with a pickaxe | an extra drop of the block (stone: cobblestone) |
| Digging | dirt-like blocks, clay, mud with a shovel or a bare hand | an extra drop |
| Woodcutting | logs, wood, stems with an axe or a bare hand | an extra log |
| Farming | grown wheat, carrots, potatoes, beetroots, nether wart; melons, pumpkins | an extra drop, and the crop is replanted |
| Floriculture | breaking flowers | a bone meal |
| Monster Hunting | killing monsters (bosses excluded) | none (needs status effects) |
| Dueling | killing a player (same victim counts once per 10 minutes) | none (needs status effects) |
| Strength | melee hits (one per half second) | none (needs status effects) |

Left out: Athlete, Boating, Breeding, Cardio, Crafting, Enchanting, Fishing, Gliding, Hardiness, Pyromaniac, Riding. See `docs/arbor-api-gaps.md`.
Experience per action is fixed (1 to 8 by block). Nothing is gained in creative mode.

## Commands

| Command | What it does |
| --- | --- |
| `/skills` or `/skills info [player]` | Levels and progress (own, or another known player, also offline). |
| `/skills skill <name>` | Settings of one skill. |
| `/skills top [skill]` | Top 10 in a skill, or overall by sum of levels. |
| `/skills help` | List the commands. |
| `/skills set <player> <skill> <level>` | Operators (`skills.admin`, level 2): set a level. |
| `/skills reload` | Operators: reread the config. |

No wipe command. Skill names: mining, quarrying, digging, woodcutting, farming, floriculture, hunting, dueling, strength.

## Config (`config/skills.properties`)

`maxLevel=100`, `baseExperience=10`, `increaseFactor=1.2` (experience to leave a level: `floor(base * level ^ factor)`, as in the plugin),
`levelUpAlert=true`, `benefitAlert=true`, `chancePerLevel=0.5` and `chanceMax=50` (percent), `saveSeconds=300`, `placedLimit=100000`.
Per skill (`mining.` and so on): `enabled`, `benefit`, and optional `maxLevel`, `baseExperience`, `increaseFactor`. A bad value uses the default.

## How it behaves

- **Breaks:** the block is read before the break, and experience is paid only when the break really happens at that spot (a break another mod refused pays nothing, and nothing is kept for it).
- **Placed blocks:** a rewarding block that a player places is remembered (by position, stored in `arbor-data/skills/placed/`) and gives nothing and no bonus when broken. The list holds `placedLimit` positions; at the limit the oldest is forgotten and counts as natural again. Pistons move the marker with the block; a crash can forget markers made since the last save. Placing is noticed one tick later. Crops are judged by maturity instead. Sand and gravel are not rewarded at all (they fall).
- **Bonus drops:** a fixed extra item given to the player, only for the right tool, outside creative mode, and only for plain blocks (no chests, signs or other blocks with data). Silk Touch and Fortune cannot be seen, so the bonus is the same either way; a silk-touched ore placed again gives nothing. Stone made by lava and water still pays (generators).
- **Saving:** experience is kept in memory and written when a world saves, a player leaves, the server stops, an operator uses `/skills set`, and every `saveSeconds`. A crash loses at most what was gained since the last of these (at most `saveSeconds`, default 5 minutes).
- **Stored data:** an unreadable value is kept as found, logged, and that skill (or the player, for an unknown version) is not changed.
- `/skills top` reads known players at startup; a player's name is stored from their last join.
- There is no dialog or sidebar; everything works by command.

## Differences from the plugin

Fewer skills, one command root (`/skills`), no auto-smelt, no wipe or force commands, no usage reporting, no message file, experience also not given for placed flowers.

## Removal

Delete `skills.jar`. The world is untouched; `arbor-data/skills/` and `config/skills.properties` can be deleted.

MIT licence. Credit: SimpleSkills by Dan's Plugins.
