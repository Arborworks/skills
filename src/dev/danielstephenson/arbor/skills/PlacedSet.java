package dev.danielstephenson.arbor.skills;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Positions where a player placed a block that could give experience. Bounded: when {@code limit} is reached the
 * oldest entry is forgotten (that block then counts as natural again). Text form: {@code dim1,dim2;x,y,z,d;...}.
 */
final class PlacedSet {
    record Pos(String dim, int x, int y, int z) { }
    record Move(Pos from, Pos to) { }

    private final int limit;
    private final LinkedHashMap<Pos, Boolean> set = new LinkedHashMap<>();
    private long evicted;
    private boolean dirty;

    PlacedSet(int limit) {
        this.limit = Math.max(1, limit);
    }

    boolean add(Pos p) {
        boolean had = set.remove(p) != null;
        set.put(p, Boolean.TRUE);
        while (set.size() > limit) {
            Iterator<Pos> it = set.keySet().iterator();
            it.next();
            it.remove();
            evicted++;
        }
        dirty = true;
        return !had;
    }

    boolean contains(Pos p) {
        return set.containsKey(p);
    }

    boolean remove(Pos p) {
        boolean had = set.remove(p) != null;
        dirty |= had;
        return had;
    }

    /** Moves markers all at once (a piston chain: a destination may be another move's source). Returns how many moved. */
    int moveAll(List<Move> moves) {
        List<Pos> targets = new ArrayList<>();
        for (Move m : moves) {
            if (set.remove(m.from()) != null) {
                targets.add(m.to());
            }
        }
        targets.forEach(this::add);
        return targets.size();
    }

    int size() {
        return set.size();
    }

    long evicted() {
        return evicted;
    }

    boolean isDirty() {
        return dirty;
    }

    void clean() {
        dirty = false;
    }

    String encode() {
        List<String> dims = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        for (Pos p : set.keySet()) {
            int d = dims.indexOf(p.dim());
            if (d < 0) {
                dims.add(p.dim());
                d = dims.size() - 1;
            }
            body.append(';').append(p.x()).append(',').append(p.y()).append(',').append(p.z()).append(',').append(d);
        }
        return String.join(",", dims) + body;
    }

    /** Reads the text form; throws IllegalArgumentException on anything that does not parse (nothing is half-read). */
    static List<Pos> decode(String text) {
        String[] parts = text.split(";", -1);
        String[] dims = parts[0].isEmpty() ? new String[0] : parts[0].split(",", -1);
        List<Pos> out = new ArrayList<>(Math.max(0, parts.length - 1));
        try {
            for (int i = 1; i < parts.length; i++) {
                String[] f = parts[i].split(",", -1);
                if (f.length != 4) {
                    throw new IllegalArgumentException("entry " + i + " has " + f.length + " fields");
                }
                int d = Integer.parseInt(f[3]);
                if (d < 0 || d >= dims.length) {
                    throw new IllegalArgumentException("entry " + i + " names dimension " + d);
                }
                out.add(new Pos(dims[d], Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2])));
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("not a number: " + e.getMessage());
        }
        return out;
    }

    /** Loads decoded positions in order (oldest first). */
    void load(List<Pos> positions) {
        for (Pos p : positions) {
            add(p);
        }
        dirty = false;
    }

    Map<Pos, Boolean> view() {
        return java.util.Collections.unmodifiableMap(set);
    }
}
