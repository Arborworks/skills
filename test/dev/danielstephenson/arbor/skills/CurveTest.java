package dev.danielstephenson.arbor.skills;

/** Plain checks: the experience curve, levelling, settings and skill names. */
public final class CurveTest {
    static int failures;

    static void check(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            failures++;
        }
    }

    public static void main(String[] args) {
        // the documented table for base 10, factor 1.2
        int[][] table = {{0, 0}, {1, 10}, {2, 22}, {3, 37}, {5, 68}, {10, 158}, {20, 364}, {50, 1093}};
        for (int[] row : table) {
            check(ExpCurve.required(row[0], 10, 1.2) == row[1], "required(level " + row[0] + ") = " + row[1]);
        }
        check(ExpCurve.required(4, 10, 0.0) == 10, "factor 0: every level costs the base");
        check(ExpCurve.required(3, 10, 1.0) == 30, "factor 1: straight line");
        check(ExpCurve.required(1_000_000, 1_000_000, 10) == Integer.MAX_VALUE, "huge values cap instead of overflowing");

        Progress p = new Progress(0, 0);
        check(p.add(1, 100, 10, 1.2) == 1 && p.level == 1 && p.exp == 1, "first experience leaves level 0 and keeps the remainder");
        check(p.add(8, 100, 10, 1.2) == 0 && p.level == 1 && p.exp == 9, "9 of 10 stays level 1");
        check(p.add(1, 100, 10, 1.2) == 1 && p.level == 2 && p.exp == 0, "10 reaches level 2");
        p = new Progress(1, 0);
        check(p.add(35, 100, 10, 1.2) == 2 && p.level == 3 && p.exp == 3, "35 exp from level 1: 10 + 22 spent, 3 left");
        p = new Progress(4, 0);
        check(p.add(1_000_000, 5, 10, 1.2) == 1 && p.level == 5 && p.exp == 0, "stops at the maximum level and drops the rest");
        check(p.add(5, 5, 10, 1.2) == 0 && p.level == 5, "nothing at the maximum");
        p = new Progress(50, 3);
        check(p.add(10, 20, 10, 1.2) == 0 && p.level == 50 && p.exp == 3, "a level above a lowered maximum is kept, not reduced");
        check(new Progress(2, 2).add(0, 10, 10, 1.2) == 0, "zero experience changes nothing");

        // settings
        java.util.Map<String, String> cfg = new java.util.HashMap<>();
        cfg.put("maxLevel", "50");
        cfg.put("mining.maxLevel", "20");
        cfg.put("farming.enabled", "false");
        cfg.put("digging.benefit", "false");
        cfg.put("baseExperience", "banana");
        cfg.put("increaseFactor", "2.5");
        cfg.put("strength.benefit", "true");
        Settings s = new Settings((k, d) -> cfg.getOrDefault(k, d));
        check(s.of(Skill.MINING).maxLevel() == 20, "per-skill max level overrides the global one");
        check(s.of(Skill.QUARRYING).maxLevel() == 50, "global max level applies");
        check(!s.of(Skill.FARMING).enabled() && s.of(Skill.MINING).enabled(), "per-skill on/off");
        check(!s.of(Skill.DIGGING).benefit() && s.of(Skill.MINING).benefit(), "per-skill benefit on/off");
        check(s.of(Skill.MINING).base() == 10, "a bad number falls back to the default");
        check(s.of(Skill.MINING).factor() == 2.5, "factor is read");
        check(!s.of(Skill.STRENGTH).benefit(), "a skill without a possible benefit never has one");
        check(Math.abs(s.chance(10) - 0.05) < 1e-9 && Math.abs(s.chance(1000) - 0.5) < 1e-9, "chance grows per level and is capped");

        // names
        check(Skill.parse("Monster Hunting").orElse(null) == Skill.HUNTING, "display name with a space");
        check(Skill.parse("monster-hunting").orElse(null) == Skill.HUNTING, "monster-hunting");
        check(Skill.parse("MINING").orElse(null) == Skill.MINING, "case is ignored");
        check(Skill.parse("fishing").isEmpty() && Skill.parse(null).isEmpty(), "unknown skill is empty");

        // text
        check(Format.clean("a\u0007b§cx\n", 10).equals("abcx"), "control characters and section signs are stripped");
        check(Format.clean("x".repeat(100), 5).length() == 5, "length is capped");
        check(Format.line(Skill.MINING, 2, 5, s.of(Skill.MINING)).contains("5/56"), "line shows progress and the next requirement");
        if (failures > 0) {
            System.out.println(failures + " FAILED");
            System.exit(1);
        }
        System.out.println("CurveTest: all ok");
    }
}
