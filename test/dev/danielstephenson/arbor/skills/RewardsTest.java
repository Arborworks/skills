package dev.danielstephenson.arbor.skills;

import java.util.List;

/** Plain checks: the reward table (tools, maturity, no blocks that hold data) and the monster list. */
public final class RewardsTest {
    static int failures;

    static void check(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            failures++;
        }
    }

    public static void main(String[] args) {
        List<String> data = List.of("chest", "barrel", "shulker", "furnace", "hopper", "dispenser", "dropper", "spawner", "sign",
                "head", "skull", "banner", "bed", "beacon", "lectern", "jukebox", "brewing", "command", "bookshelf", "campfire",
                "concrete_powder", "anvil", "dragon_egg", "scaffolding");
        boolean clean = true;
        for (String id : Rewards.blockIds()) {
            for (String bad : data) {
                if (id.contains(bad)) {
                    clean = false;
                    System.out.println("  table holds " + id);
                }
            }
        }
        for (String falling : List.of("minecraft:sand", "minecraft:red_sand", "minecraft:gravel")) {
            clean &= Rewards.forBlock(falling).isEmpty();
        }
        check(clean, "no block that holds data and no falling block has a reward");
        clean = true;
        for (String id : Rewards.blockIds()) {
            Rewards.Reward r = Rewards.forBlock(id).get();
            if (r.bonusItem() != null) {
                for (String bad : data) {
                    if (r.bonusItem().contains(bad)) {
                        clean = false;
                    }
                }
                clean &= r.bonusItem().startsWith("minecraft:") && r.bonusCount() >= 1 && r.bonusCount() <= 4;
            }
            clean &= r.exp() >= 1 && id.startsWith("minecraft:");
        }
        check(clean, "every bonus item is a plain item, 1 to 4 of it");
        check(Rewards.arrivedByPiston("minecraft:moving_piston"), "a block still in the piston animation has arrived");
        check(Rewards.arrivedByPiston("minecraft:iron_ore"), "a pushed ore has arrived");
        check(!Rewards.arrivedByPiston("minecraft:air"), "nothing arrived when the move was refused");
        check(Rewards.forBlock("minecraft:diamond_ore").get().skill() == Skill.MINING, "diamond ore is mining");
        check(Rewards.forBlock("minecraft:deepslate_iron_ore").isPresent(), "deepslate variant listed");
        check(Rewards.forBlock("minecraft:stone").get().skill() == Skill.QUARRYING, "stone is quarrying");
        check(Rewards.forBlock("minecraft:cobblestone").isEmpty(), "cobblestone gives nothing (generators)");
        check(Rewards.forBlock("minecraft:oak_log").get().skill() == Skill.WOODCUTTING, "logs are woodcutting");
        check(Rewards.forBlock("minecraft:oak_leaves").isEmpty() && Rewards.forBlock("minecraft:chest").isEmpty() && Rewards.forBlock(null).isEmpty(), "unlisted blocks give nothing");

        Rewards.Reward pick = Rewards.forBlock("minecraft:iron_ore").get();
        check(!Rewards.tierOk("minecraft:diamond_ore", "minecraft:wooden_pickaxe") && !Rewards.tierOk("minecraft:deepslate_diamond_ore",
                "minecraft:golden_pickaxe") && Rewards.tierOk("minecraft:diamond_ore", "minecraft:iron_pickaxe"), "diamond ore needs iron");
        check(Rewards.tierOk("minecraft:iron_ore", "minecraft:copper_pickaxe") && !Rewards.tierOk("minecraft:ancient_debris",
                "minecraft:iron_pickaxe") && Rewards.tierOk("minecraft:coal_ore", "minecraft:wooden_pickaxe"), "other tiers");
        PlayerSkills broken = PlayerSkills.loadOrLock(k -> { throw new IllegalStateException("disk"); }, m -> { });
        check(broken.isLocked(Skill.MINING) && !broken.setLevel(Skill.MINING, 5) && broken.pending().isEmpty(),
                "a file that cannot be read locks the player and writes nothing");
        check(Rewards.toolOk(pick.tool(), "minecraft:iron_pickaxe", false) && !Rewards.toolOk(pick.tool(), "minecraft:iron_axe", false)
                && !Rewards.toolOk(pick.tool(), "", true), "ores need a pickaxe, a bare hand does not do");
        Rewards.Reward log = Rewards.forBlock("minecraft:birch_log").get();
        check(Rewards.toolOk(log.tool(), "minecraft:stone_axe", false) && Rewards.toolOk(log.tool(), "", true)
                && !Rewards.toolOk(log.tool(), "minecraft:stone_pickaxe", false), "logs: axe or bare hand");
        Rewards.Reward dirt = Rewards.forBlock("minecraft:dirt").get();
        check(Rewards.toolOk(dirt.tool(), "minecraft:wooden_shovel", false) && Rewards.toolOk(dirt.tool(), "minecraft:air", true)
                && !Rewards.toolOk(dirt.tool(), "minecraft:iron_pickaxe", false), "dirt: shovel or bare hand");

        Rewards.Reward wheat = Rewards.forBlock("minecraft:wheat").get();
        check(Rewards.mature(wheat, "minecraft:wheat[age=7]") && !Rewards.mature(wheat, "minecraft:wheat[age=6]")
                && !Rewards.mature(wheat, "minecraft:wheat") && !Rewards.mature(wheat, null), "wheat counts only at age 7");
        check(Rewards.mature(Rewards.forBlock("minecraft:beetroots").get(), "minecraft:beetroots[age=3]"), "beetroots mature at 3");
        check(Rewards.mature(Rewards.forBlock("minecraft:melon").get(), "minecraft:melon"), "melon has no growth stage");
        check(!wheat.trackPlaced() && Rewards.forBlock("minecraft:iron_ore").get().trackPlaced() && Rewards.forBlock("minecraft:poppy").get().trackPlaced(),
                "crops are judged by maturity, other blocks by the placed list");
        check(Rewards.replantState("minecraft:wheat").equals("minecraft:wheat[age=0]"), "replant state");
        check(Rewards.forBlock("minecraft:ancient_debris").get().bonusItem() == null, "ancient debris has no bonus drop");

        check(Monsters.is("minecraft:zombie") && Monsters.is("minecraft:creeper") && !Monsters.is("minecraft:pig")
                && !Monsters.is("minecraft:ender_dragon") && !Monsters.is("minecraft:player") && !Monsters.is(null) && !Monsters.is("x:zombie"),
                "monster list");
        check(Skills.direction("up")[1] == 1 && Skills.direction("north")[2] == -1 && Skills.direction("sideways") == null, "directions");
        if (failures > 0) {
            System.out.println(failures + " FAILED");
            System.exit(1);
        }
        System.out.println("RewardsTest: all ok");
    }
}
