package dev.danielstephenson.arbor.skills;

/** Text for the chat replies (no game types, so it can be tested). */
final class Format {
    private Format() { }

    /** Strips control characters and caps the length of text that came from a player. */
    static String clean(String text, int max) {
        String t = text == null ? "" : text.replaceAll("[\\p{Cntrl}\\u00a7]", "").strip();
        return t.length() > max ? t.substring(0, max) : t;
    }

    static String line(Skill s, int level, int exp, Settings.Rules r) {
        if (level >= r.maxLevel()) {
            return s.display + " - level " + level + " (maximum)";
        }
        return s.display + " - level " + level + " - " + exp + "/" + ExpCurve.required(level, r.base(), r.factor()) + " exp";
    }

    static String details(Skill s, Settings.Rules r) {
        return s.display + ": " + (r.enabled() ? "active" : "switched off") + ", max level " + r.maxLevel()
                + ", base experience " + r.base() + ", increase factor " + r.factor()
                + ", benefit " + (!s.hasBenefit ? "none in this version" : r.benefit() ? "on" : "off");
    }
}
