# Arbor API gaps found while porting SimpleSkills

Features of the plugin that are left out because Arbor 0.8.0 has no public API for them.

1. **Status effects on players** (speed, strength, absorption, dolphin's grace, fire resistance, glowing). Cardio, Athlete,
   Pyromaniac, Riding and the benefits of Strength, Dueling and Monster Hunting need them. Strength, Dueling and Monster Hunting
   level without a benefit; the others are not in this version.
2. **A sprint, swim, glide, boat or ride state** on `Player` (and events for them): needed for Cardio, Athlete, Gliding, Boating, Riding.
3. **Drops of a broken block** (an event that can read and change them, with the tool's enchantments). Auto-smelt, "double the real
   drop" and Silk Touch / Fortune awareness need it. Instead a fixed extra item is given with `Player.give`.
4. **Tool enchantments** in `ItemView`: Silk Touch and Fortune cannot be seen.
5. **Events for crafting, enchanting, fishing, breeding, damage taken** (Crafting, Enchanting, Fishing, Breeding, Hardiness).
6. **A "block was placed" event** (after the fact, with the block id). Placing is watched with `onBeforeBlockPlace` and a look one tick later.
7. **Fractional config values** (`ModConfig.getDouble`): numbers are read as text and parsed by the mod.
