package dev.danielstephenson.arbor.skills;

import java.util.Locale;
import java.util.Optional;

/** The skills of this version. {@code key} is the word used in commands, data and config keys. */
enum Skill {
    MINING("mining", "Mining", true),
    QUARRYING("quarrying", "Quarrying", true),
    DIGGING("digging", "Digging", true),
    WOODCUTTING("woodcutting", "Woodcutting", true),
    FARMING("farming", "Farming", true),
    FLORICULTURE("floriculture", "Floriculture", true),
    HUNTING("hunting", "Monster Hunting", false),
    DUELING("dueling", "Dueling", false),
    STRENGTH("strength", "Strength", false);

    final String key;
    final String display;
    /** False when the benefit of the original plugin cannot be done with Arbor's API: the skill only levels. */
    final boolean hasBenefit;

    Skill(String key, String display, boolean hasBenefit) {
        this.key = key;
        this.display = display;
        this.hasBenefit = hasBenefit;
    }

    /** Finds a skill by key or display name, ignoring case, spaces, '-' and '_'. */
    static Optional<Skill> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String t = squash(text);
        for (Skill s : values()) {
            if (squash(s.key).equals(t) || squash(s.display).equals(t)) {
                return Optional.of(s);
            }
        }
        if (t.equals("monsterhunting")) {
            return Optional.of(HUNTING);
        }
        return Optional.empty();
    }

    private static String squash(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[\\s_-]", "");
    }
}
