package dev.danielstephenson.arbor.skills;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * One player's skills, read from and written as plain keys: {@code version=1}, {@code name}, and
 * {@code skill.<key>=<level>:<exp>}. A value that cannot be read (or a version this mod does not know) is never
 * replaced: that skill (or all of them) is locked, gains nothing and is not written, and the stored text stays as found.
 */
final class PlayerSkills {
    static final String VERSION = "1";
    private static final int MAX_STORED_LEVEL = 1_000_000;

    private final Map<Skill, Progress> progress = new EnumMap<>(Skill.class);
    private final EnumSet<Skill> locked = EnumSet.noneOf(Skill.class);
    private final EnumSet<Skill> dirty = EnumSet.noneOf(Skill.class);
    private boolean allLocked;
    private String name = "";
    private boolean nameDirty;
    private boolean versionMissing = true;

    /** Reads a player; {@code get} returns the stored text or null, {@code warn} gets one line per unreadable value. */
    static PlayerSkills load(Function<String, String> get, Consumer<String> warn) {
        PlayerSkills p = new PlayerSkills();
        String version = get.apply("version");
        if (version != null) {
            p.versionMissing = false;
            if (!VERSION.equals(version)) {
                p.allLocked = true;
                warn.accept("stored skills have version '" + clip(version) + "' (this mod reads " + VERSION + "): left untouched");
            }
        }
        String n = get.apply("name");
        if (n != null) {
            p.name = n;
        }
        for (Skill s : Skill.values()) {
            String v = get.apply("skill." + s.key);
            if (v == null) {
                continue;
            }
            Progress parsed = parse(v);
            if (parsed == null) {
                p.locked.add(s);
                warn.accept("unreadable value for skill " + s.key + " ('" + clip(v) + "'): kept as is, this skill is not changed");
            } else {
                p.progress.put(s, parsed);
            }
        }
        return p;
    }

    /** Like {@link #load}, but a file that cannot be read at all gives a fully locked player, so it is never overwritten. */
    static PlayerSkills loadOrLock(Function<String, String> get, Consumer<String> warn) {
        try {
            return load(get, warn);
        } catch (RuntimeException e) {
            PlayerSkills p = new PlayerSkills();
            p.allLocked = true;
            warn.accept("stored skills cannot be read (" + e.getMessage() + "): left untouched, nothing is gained until the file is repaired "
                    + "and the server restarted");
            return p;
        }
    }

    private static String clip(String s) {
        String t = s.replaceAll("\\p{Cntrl}", "?");
        return t.length() > 40 ? t.substring(0, 40) + "..." : t;
    }

    static Progress parse(String v) {
        int i = v.indexOf(':');
        if (i <= 0 || i == v.length() - 1) {
            return null;
        }
        try {
            int level = Integer.parseInt(v.substring(0, i));
            int exp = Integer.parseInt(v.substring(i + 1));
            if (level < 0 || level > MAX_STORED_LEVEL || exp < 0) {
                return null;
            }
            return new Progress(level, exp);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    boolean isLocked(Skill s) {
        return allLocked || locked.contains(s);
    }

    boolean anyLocked() {
        return allLocked || !locked.isEmpty();
    }

    int level(Skill s) {
        Progress p = progress.get(s);
        return p == null ? 0 : p.level;
    }

    int exp(Skill s) {
        Progress p = progress.get(s);
        return p == null ? 0 : p.exp;
    }

    String name() {
        return name;
    }

    void setName(String newName) {
        if (!newName.equals(name)) {
            name = newName;
            nameDirty = true;
        }
    }

    /** Adds experience; returns the levels gained, or -1 when the skill is locked. */
    int add(Skill s, long amount, Settings.Rules r) {
        if (isLocked(s)) {
            return -1;
        }
        Progress p = progress.computeIfAbsent(s, k -> new Progress(0, 0));
        int gained = p.add(amount, r.maxLevel(), r.base(), r.factor());
        if (gained > 0 || amount > 0) {
            dirty.add(s);
        }
        return gained;
    }

    /** Sets a level (experience restarts at 0). False when the skill is locked. */
    boolean setLevel(Skill s, int level) {
        if (isLocked(s)) {
            return false;
        }
        progress.computeIfAbsent(s, k -> new Progress(0, 0)).set(level);
        dirty.add(s);
        return true;
    }

    boolean isDirty() {
        return !dirty.isEmpty() || nameDirty;
    }

    /** The keys to write now (never a locked skill); an unknown stored version writes nothing at all. */
    Map<String, String> pending() {
        Map<String, String> out = new HashMap<>();
        if (allLocked) {
            return out;
        }
        for (Skill s : dirty) {
            if (!locked.contains(s)) {
                Progress p = progress.get(s);
                out.put("skill." + s.key, p.level + ":" + p.exp);
            }
        }
        if (nameDirty && !name.isEmpty()) {
            out.put("name", name);
        }
        if (!out.isEmpty() && versionMissing) {
            out.put("version", VERSION);
        }
        return out;
    }

    /** Call after {@link #pending} was written successfully. */
    void written() {
        dirty.clear();
        nameDirty = false;
        versionMissing = false;
    }
}
