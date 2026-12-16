package dev.danielstephenson.arbor.skills;

import dev.danielstephenson.arbor.skills.PlacedSet.Move;
import dev.danielstephenson.arbor.skills.PlacedSet.Pos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Plain checks: stored player data, the placed-block set, the break tracker, cooldowns, leaderboards. */
public final class StateTest {
    static int failures;

    static void check(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            failures++;
        }
    }

    static Settings.Rules rules() {
        return new Settings((k, d) -> d).of(Skill.MINING);
    }

    public static void main(String[] args) {
        // ---- player data
        List<String> warnings = new ArrayList<>();
        Map<String, String> stored = new HashMap<>();
        stored.put("version", "1");
        stored.put("skill.mining", "7:12");
        stored.put("skill.farming", "garbage");
        stored.put("skill.digging", "-3:1");
        stored.put("name", "Steve");
        PlayerSkills ps = PlayerSkills.load(stored::get, warnings::add);
        check(ps.level(Skill.MINING) == 7 && ps.exp(Skill.MINING) == 12, "readable value loads");
        check(ps.isLocked(Skill.FARMING) && ps.isLocked(Skill.DIGGING) && warnings.size() == 2, "unreadable values lock their skill and warn");
        check(ps.add(Skill.FARMING, 5, rules()) == -1 && !ps.setLevel(Skill.FARMING, 3), "a locked skill gains nothing and cannot be set");
        ps.add(Skill.MINING, 1, rules());
        ps.add(Skill.QUARRYING, 1, rules());
        Map<String, String> out = ps.pending();
        check(out.keySet().equals(java.util.Set.of("skill.mining", "skill.quarrying")), "only changed, readable skills are written: " + out.keySet());
        check(!out.containsKey("version") && !out.containsKey("name"), "version and name unchanged, not rewritten");
        ps.written();
        check(!ps.isDirty() && ps.pending().isEmpty(), "nothing pending after a write");

        PlayerSkills fresh = PlayerSkills.load(k -> null, warnings::add);
        fresh.setName("Alex");
        fresh.add(Skill.DIGGING, 3, rules());
        check(fresh.pending().get("version").equals("1") && fresh.pending().get("name").equals("Alex"), "a new player gets version and name");

        Map<String, String> future = new HashMap<>(Map.of("version", "2", "skill.mining", "3:3"));
        PlayerSkills fut = PlayerSkills.load(future::get, warnings::add);
        check(fut.isLocked(Skill.MINING) && fut.add(Skill.MINING, 1, rules()) == -1 && fut.pending().isEmpty(), "unknown version: everything locked, nothing written");
        check(PlayerSkills.parse("5:") == null && PlayerSkills.parse(":5") == null && PlayerSkills.parse("a:b") == null
                && PlayerSkills.parse("2000000:0") == null && PlayerSkills.parse("3:9").exp == 9, "value parser");

        // ---- placed set
        PlacedSet set = new PlacedSet(3);
        Pos a = new Pos("minecraft:overworld", 1, 2, 3);
        Pos b = new Pos("minecraft:overworld", 4, 5, 6);
        Pos c = new Pos("minecraft:the_nether", -1, 70, -9);
        Pos d = new Pos("minecraft:overworld", 7, 8, 9);
        set.add(a);
        set.add(b);
        set.add(c);
        check(set.size() == 3 && set.contains(a), "three entries fit");
        set.add(d);
        check(set.size() == 3 && !set.contains(a) && set.contains(d) && set.evicted() == 1, "at the bound the oldest is forgotten");
        set.add(b);
        set.add(a);
        check(!set.contains(c) && set.contains(b), "re-adding refreshes an entry, so it outlives older ones");
        PlacedSet round = new PlacedSet(10);
        round.load(PlacedSet.decode(set.encode()));
        check(round.view().keySet().equals(set.view().keySet()) && !round.isDirty(), "encode and decode round trip, a loaded set is clean");
        check(PlacedSet.decode(new PlacedSet(5).encode()).isEmpty(), "empty set round trips");
        String[] bad = {"a;1,2,3", "a;1,2,3,x", "a;1,2,3,4", "a;1,2;", "a;q,2,3,0"};
        int refused = 0;
        for (String t : bad) {
            try {
                PlacedSet.decode(t);
            } catch (IllegalArgumentException e) {
                refused++;
            }
        }
        check(refused == bad.length, "malformed text is refused as a whole");
        PlacedSet pist = new PlacedSet(10);
        Pos p0 = new Pos("w", 0, 0, 0);
        Pos p1 = new Pos("w", 0, 0, 1);
        Pos p2 = new Pos("w", 0, 0, 2);
        pist.add(p0);
        pist.add(p1);
        check(pist.moveAll(List.of(new Move(p1, p2), new Move(p0, p1))) == 2 && pist.contains(p1) && pist.contains(p2) && !pist.contains(p0),
                "a piston chain moves markers together (a destination may be another source)");
        check(pist.moveAll(List.of(new Move(p0, p2))) == 0, "a move of an unmarked block adds nothing");

        // ---- break tracker
        BreakTracker t = new BreakTracker();
        UUID u = UUID.randomUUID();
        BreakTracker.Pending pd = new BreakTracker.Pending("d", 1, 2, 3, "minecraft:stone", "minecraft:stone", "x", false, false, 100);
        t.before(u, pd);
        check(t.confirm(u, "d", 1, 2, 3, 100).isPresent(), "a break at the same place pays");
        check(t.confirm(u, "d", 1, 2, 3, 100).isEmpty(), "an entry pays only once");
        t.before(u, pd);
        check(t.confirm(u, "d", 1, 2, 4, 100).isEmpty() && t.size() == 0, "a different position gives nothing and clears the entry");
        t.before(u, pd);
        check(t.confirm(u, "other", 1, 2, 3, 100).isEmpty(), "a different dimension gives nothing");
        t.before(u, pd);
        check(t.confirm(u, "d", 1, 2, 3, 103).isEmpty(), "a refused break that is old by the next break gives nothing");
        for (int i = 0; i < 1000; i++) {
            t.before(u, pd);
        }
        check(t.size() == 1, "refused breaks never pile up: one entry per player");
        t.forget(u);
        check(t.size() == 0, "leaving clears the entry");

        // ---- cooldowns
        Cooldowns cd = new Cooldowns(10);
        check(cd.tryUse("k", 0) && !cd.tryUse("k", 9) && cd.tryUse("k", 10) && cd.tryUse("other", 10), "cooldown window");

        // ---- leaderboard
        Map<UUID, PlayerSkills> all = new HashMap<>();
        for (int i = 0; i < 4; i++) {
            PlayerSkills x = PlayerSkills.load(k -> null, warnings::add);
            x.setName("P" + i);
            x.setLevel(Skill.MINING, i == 3 ? 0 : 10 + i % 2);
            x.add(Skill.MINING, i == 2 ? 0 : 0, rules());
            all.put(new UUID(0, i), x);
        }
        List<Top.Entry> top = Top.of(all, Skill.MINING, 10);
        check(top.size() == 3 && top.get(0).name().equals("P1") && top.get(1).name().equals("P0") && top.get(2).name().equals("P2"), "top: level 1+ only, best first, ties by name");
        check(Top.of(all, Skill.MINING, 1).size() == 1, "top respects the limit");
        check(Top.of(all, Skill.FARMING, 5).isEmpty(), "no players: empty list");

        if (failures > 0) {
            System.out.println(failures + " FAILED");
            System.exit(1);
        }
        System.out.println("StateTest: all ok");
    }
}
