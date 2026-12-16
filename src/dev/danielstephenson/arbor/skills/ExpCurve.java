package dev.danielstephenson.arbor.skills;

/** The experience curve: {@code floor(base * level ^ factor)} to leave {@code level}. */
final class ExpCurve {
    private ExpCurve() { }

    /** Experience needed to leave {@code level}. Level 0 needs none (the first experience gained makes level 1); otherwise at least 1. */
    static int required(int level, int base, double factor) {
        if (level <= 0) {
            return 0;
        }
        double v = Math.floor(Math.max(1, base) * Math.pow(level, Math.max(0.0, factor)));
        if (Double.isNaN(v) || v < 1) {
            return 1;
        }
        return v >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) v;
    }
}
