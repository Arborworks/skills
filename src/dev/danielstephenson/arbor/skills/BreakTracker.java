package dev.danielstephenson.arbor.skills;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Links "about to break" (which can read the block) with "broke" (which cannot). Each player has at most one
 * waiting entry, so nothing piles up; an entry is used only by a break at the same position within
 * {@link #MAX_AGE_TICKS}, so a break that another mod refused never pays out later.
 */
final class BreakTracker {
    static final long MAX_AGE_TICKS = 2;

    record Pending(String dim, int x, int y, int z, String blockId, String state, String held, boolean handEmpty,
                   boolean creative, long tick) { }

    private final Map<UUID, Pending> waiting = new HashMap<>();

    void before(UUID player, Pending p) {
        waiting.put(player, p);
    }

    /** Takes the waiting entry for this break; empty when none matches (wrong place, too old, not recorded). */
    Optional<Pending> confirm(UUID player, String dim, int x, int y, int z, long tick) {
        Pending p = waiting.remove(player);
        if (p == null || !p.dim().equals(dim) || p.x() != x || p.y() != y || p.z() != z || tick - p.tick() > MAX_AGE_TICKS) {
            return Optional.empty();
        }
        return Optional.of(p);
    }

    void forget(UUID player) {
        waiting.remove(player);
    }

    int size() {
        return waiting.size();
    }
}
