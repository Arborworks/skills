package dev.danielstephenson.arbor.skills;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiFunction;

/** Config values, read through a lookup {@code (key, default) -> text} so tests need no game. Bad numbers fall back to the default. */
final class Settings {
    record Rules(boolean enabled, boolean benefit, int maxLevel, int base, double factor) { }

    final boolean levelUpAlert;
    final boolean benefitAlert;
    final double chancePerLevel;   // percent
    final double chanceMax;        // percent
    final int placedLimit;
    final int saveSeconds;
    private final Map<Skill, Rules> rules = new EnumMap<>(Skill.class);

    Settings(BiFunction<String, String, String> get) {
        levelUpAlert = bool(get, "levelUpAlert", true);
        benefitAlert = bool(get, "benefitAlert", true);
        chancePerLevel = dbl(get, "chancePerLevel", 0.5, 0, 100);
        chanceMax = dbl(get, "chanceMax", 50, 0, 100);
        placedLimit = (int) lng(get, "placedLimit", 100_000, 100, 5_000_000);
        saveSeconds = (int) lng(get, "saveSeconds", 300, 10, 86_400);
        int gMax = (int) lng(get, "maxLevel", 100, 1, 100_000);
        int gBase = (int) lng(get, "baseExperience", 10, 1, 1_000_000);
        double gFactor = dbl(get, "increaseFactor", 1.2, 0, 10);
        for (Skill s : Skill.values()) {
            String k = s.key;
            rules.put(s, new Rules(bool(get, k + ".enabled", true),
                    s.hasBenefit && bool(get, k + ".benefit", true),
                    (int) lng(get, k + ".maxLevel", gMax, 1, 100_000),
                    (int) lng(get, k + ".baseExperience", gBase, 1, 1_000_000),
                    dbl(get, k + ".increaseFactor", gFactor, 0, 10)));
        }
    }

    Rules of(Skill s) {
        return rules.get(s);
    }

    private static boolean bool(BiFunction<String, String, String> get, String key, boolean def) {
        String v = get.apply(key, Boolean.toString(def));
        if (v == null) {
            return def;
        }
        String t = v.strip().toLowerCase(java.util.Locale.ROOT);
        if (t.equals("true")) {
            return true;
        }
        return t.equals("false") ? false : def;
    }

    private static long lng(BiFunction<String, String, String> get, String key, long def, long min, long max) {
        try {
            long v = Long.parseLong(get.apply(key, Long.toString(def)).strip());
            return Math.max(min, Math.min(max, v));
        } catch (RuntimeException e) {
            return def;
        }
    }

    private static double dbl(BiFunction<String, String, String> get, String key, double def, double min, double max) {
        try {
            double v = Double.parseDouble(get.apply(key, Double.toString(def)).strip());
            return Double.isNaN(v) ? def : Math.max(min, Math.min(max, v));
        } catch (RuntimeException e) {
            return def;
        }
    }

    /** Chance (0..1) that a benefit triggers at this level. */
    double chance(int level) {
        return Math.min(chanceMax, Math.max(0, level) * chancePerLevel) / 100.0;
    }
}
