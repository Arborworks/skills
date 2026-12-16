package dev.danielstephenson.arbor.skills;

/** Level and experience in one skill of one player. */
final class Progress {
    int level;
    int exp;

    Progress(int level, int exp) {
        this.level = level;
        this.exp = exp;
    }

    /**
     * Adds experience; the remainder after a level counts towards the next one. A skill at (or above) the maximum
     * does not change. Returns how many levels were gained.
     */
    int add(long amount, int maxLevel, int base, double factor) {
        if (amount <= 0 || level >= maxLevel) {
            return 0;
        }
        long total = (long) exp + amount;
        int gained = 0;
        int need = ExpCurve.required(level, base, factor);
        while (level < maxLevel && total >= need) {
            total -= need;
            level++;
            gained++;
            need = ExpCurve.required(level, base, factor);
        }
        exp = level >= maxLevel ? 0 : (int) Math.min(total, Integer.MAX_VALUE);
        return gained;
    }

    void set(int newLevel) {
        level = newLevel;
        exp = 0;
    }
}
