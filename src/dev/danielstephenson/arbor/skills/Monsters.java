package dev.danielstephenson.arbor.skills;

import java.util.Set;

/** Entity types that count as monsters for Monster Hunting (bosses are left out). */
final class Monsters {
    private Monsters() { }

    private static final Set<String> TYPES = Set.of(
            "zombie", "husk", "drowned", "zombie_villager", "zombified_piglin", "skeleton", "stray", "bogged", "wither_skeleton",
            "creeper", "spider", "cave_spider", "enderman", "endermite", "silverfish", "witch", "slime", "magma_cube",
            "phantom", "blaze", "ghast", "piglin_brute", "hoglin", "zoglin", "pillager", "vindicator", "evoker", "ravager",
            "vex", "guardian", "elder_guardian", "shulker", "warden", "breeze", "creaking");

    static boolean is(String typeId) {
        return typeId != null && typeId.startsWith("minecraft:") && TYPES.contains(typeId.substring("minecraft:".length()));
    }
}
