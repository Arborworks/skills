package dev.danielstephenson.arbor.skills;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** "At most once per N ticks per key", with old keys dropped so the map stays small. */
final class Cooldowns {
    private final Map<String, Long> last = new HashMap<>();
    private final long ticks;

    Cooldowns(long ticks) {
        this.ticks = ticks;
    }

    /** True (and remembers now) when the key was not used within the window. */
    boolean tryUse(String key, long now) {
        if (last.size() > 4096) {
            for (Iterator<Map.Entry<String, Long>> it = last.entrySet().iterator(); it.hasNext(); ) {
                if (now - it.next().getValue() >= ticks) {
                    it.remove();
                }
            }
        }
        Long before = last.get(key);
        if (before != null && now - before < ticks) {
            return false;
        }
        last.put(key, now);
        return true;
    }

    int size() {
        return last.size();
    }
}
