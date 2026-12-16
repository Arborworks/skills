package dev.danielstephenson.arbor.skills;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Leaderboards from the in-memory player table. */
final class Top {
    private Top() { }

    record Entry(UUID id, String name, int level, int exp) { }

    /** Players with level 1 or more in the skill, best first (level, then experience, then name). */
    static List<Entry> of(Map<UUID, PlayerSkills> all, Skill s, int limit) {
        List<Entry> out = new ArrayList<>();
        for (Map.Entry<UUID, PlayerSkills> e : all.entrySet()) {
            PlayerSkills p = e.getValue();
            if (p.level(s) >= 1) {
                out.add(new Entry(e.getKey(), p.name().isEmpty() ? e.getKey().toString().substring(0, 8) : p.name(), p.level(s), p.exp(s)));
            }
        }
        out.sort(Comparator.comparingInt(Entry::level).reversed().thenComparing(Comparator.comparingInt(Entry::exp).reversed())
                .thenComparing(x -> x.name().toLowerCase(Locale.ROOT)).thenComparing(Entry::id));
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }

    /** Players ranked by the sum of their levels. */
    static List<Entry> overall(Map<UUID, PlayerSkills> all, int limit) {
        List<Entry> out = new ArrayList<>();
        for (Map.Entry<UUID, PlayerSkills> e : all.entrySet()) {
            PlayerSkills p = e.getValue();
            int sum = 0;
            for (Skill s : Skill.values()) {
                sum += p.level(s);
            }
            if (sum > 0) {
                out.add(new Entry(e.getKey(), p.name().isEmpty() ? e.getKey().toString().substring(0, 8) : p.name(), sum, 0));
            }
        }
        out.sort(Comparator.comparingInt(Entry::level).reversed().thenComparing(x -> x.name().toLowerCase(Locale.ROOT)).thenComparing(Entry::id));
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }
}
