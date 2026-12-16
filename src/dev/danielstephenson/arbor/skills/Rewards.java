package dev.danielstephenson.arbor.skills;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Which blocks give experience, what extra drop a benefit adds, the right tool and (for crops) maturity.
 * Only plain blocks that hold no data are listed: no containers, no spawners, no signs, no heads.
 * Sand, gravel and other falling blocks are left out on purpose: a placed one moves, so its marker would be wrong.
 */
final class Rewards {
    private Rewards() { }

    enum Tool { PICKAXE, SHOVEL_OR_HAND, AXE_OR_HAND, ANY }

    /**
     * @param bonusItem item given as the extra drop, or null for none
     * @param matureAge for crops: the {@code age} that counts as grown; -1 for blocks without growth
     * @param replant crops that can be replanted (age 0) by the benefit
     */
    record Reward(Skill skill, int exp, String bonusItem, int bonusCount, Tool tool, int matureAge, boolean replant) {
        /** Blocks a player can place and break again over and over are remembered; crops are checked by maturity instead. */
        boolean trackPlaced() {
            return matureAge < 0;
        }
    }

    private static final Map<String, Reward> TABLE = new HashMap<>();

    private static void ore(String id, int exp, String bonus, int count) {
        TABLE.put("minecraft:" + id, new Reward(Skill.MINING, exp, bonus, count, Tool.PICKAXE, -1, false));
    }

    private static void both(String id, int exp, String bonus, int count) {
        ore(id, exp, bonus, count);
        ore("deepslate_" + id, exp + 1, bonus, count);
    }

    private static void stone(String id, String bonus) {
        TABLE.put("minecraft:" + id, new Reward(Skill.QUARRYING, 1, bonus, 1, Tool.PICKAXE, -1, false));
    }

    private static void dirt(String id, String bonus, int count) {
        TABLE.put("minecraft:" + id, new Reward(Skill.DIGGING, 1, bonus, count, Tool.SHOVEL_OR_HAND, -1, false));
    }

    private static void crop(String id, int exp, String bonus, int count, int age, boolean replant) {
        TABLE.put("minecraft:" + id, new Reward(Skill.FARMING, exp, bonus, count, Tool.ANY, age, replant));
    }

    static {
        both("coal_ore", 1, "minecraft:coal", 1);
        both("iron_ore", 2, "minecraft:raw_iron", 1);
        both("copper_ore", 2, "minecraft:raw_copper", 2);
        both("gold_ore", 3, "minecraft:raw_gold", 1);
        both("redstone_ore", 2, "minecraft:redstone", 2);
        both("lapis_ore", 3, "minecraft:lapis_lazuli", 4);
        both("diamond_ore", 5, "minecraft:diamond", 1);
        both("emerald_ore", 5, "minecraft:emerald", 1);
        ore("nether_gold_ore", 2, "minecraft:gold_nugget", 3);
        ore("nether_quartz_ore", 2, "minecraft:quartz", 1);
        ore("ancient_debris", 8, null, 0);

        stone("stone", "minecraft:cobblestone");
        stone("deepslate", "minecraft:cobbled_deepslate");
        for (String s : List.of("granite", "diorite", "andesite", "tuff", "calcite", "sandstone", "red_sandstone",
                "netherrack", "blackstone", "basalt", "end_stone")) {
            stone(s, "minecraft:" + s);
        }

        dirt("dirt", "minecraft:dirt", 1);
        dirt("grass_block", "minecraft:dirt", 1);
        dirt("coarse_dirt", "minecraft:coarse_dirt", 1);
        dirt("podzol", "minecraft:dirt", 1);
        dirt("mycelium", "minecraft:dirt", 1);
        dirt("rooted_dirt", "minecraft:dirt", 1);
        dirt("mud", "minecraft:mud", 1);
        dirt("clay", "minecraft:clay_ball", 4);
        dirt("soul_sand", "minecraft:soul_sand", 1);
        dirt("soul_soil", "minecraft:soul_soil", 1);

        for (String wood : List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak")) {
            for (String form : List.of("_log", "_wood")) {
                TABLE.put("minecraft:" + wood + form, new Reward(Skill.WOODCUTTING, 1, "minecraft:" + wood + form, 1,
                        Tool.AXE_OR_HAND, -1, false));
            }
        }
        for (String stem : List.of("crimson", "warped")) {
            for (String form : List.of("_stem", "_hyphae")) {
                TABLE.put("minecraft:" + stem + form, new Reward(Skill.WOODCUTTING, 1, "minecraft:" + stem + form, 1,
                        Tool.AXE_OR_HAND, -1, false));
            }
        }

        crop("wheat", 1, "minecraft:wheat", 1, 7, true);
        crop("carrots", 1, "minecraft:carrot", 1, 7, true);
        crop("potatoes", 1, "minecraft:potato", 1, 7, true);
        crop("beetroots", 1, "minecraft:beetroot", 1, 3, true);
        crop("nether_wart", 1, "minecraft:nether_wart", 1, 3, true);
        TABLE.put("minecraft:melon", new Reward(Skill.FARMING, 1, "minecraft:melon_slice", 3, Tool.ANY, -1, false));
        TABLE.put("minecraft:pumpkin", new Reward(Skill.FARMING, 1, "minecraft:pumpkin", 1, Tool.ANY, -1, false));

        for (String f : List.of("dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip",
                "white_tulip", "pink_tulip", "oxeye_daisy", "cornflower", "lily_of_the_valley", "torchflower")) {
            TABLE.put("minecraft:" + f, new Reward(Skill.FLORICULTURE, 1, "minecraft:bone_meal", 1, Tool.ANY, -1, false));
        }
    }

    static Optional<Reward> forBlock(String blockId) {
        return Optional.ofNullable(blockId == null ? null : TABLE.get(blockId));
    }

    /**
     * Whether a pushed block reached its new position, judged by the block there one tick later. The game keeps
     * {@code moving_piston} at the destination for the two or so ticks of the animation, before the real block appears.
     */
    static boolean arrivedByPiston(String blockId) {
        return "minecraft:moving_piston".equals(blockId) || forBlock(blockId).map(Reward::trackPlaced).orElse(false);
    }

    static Set<String> blockIds() {
        return TABLE.keySet();
    }

    /** The tool rule. {@code handEmpty}: nothing in the main hand. */
    static boolean toolOk(Tool tool, String heldId, boolean handEmpty) {
        String h = heldId == null ? "" : heldId;
        return switch (tool) {
            case ANY -> true;
            case PICKAXE -> h.endsWith("_pickaxe");
            case SHOVEL_OR_HAND -> handEmpty || h.endsWith("_shovel");
            case AXE_OR_HAND -> handEmpty || h.endsWith("_axe");
        };
    }

    private static final Set<String> NEEDS_STONE = Set.of("iron_ore", "copper_ore", "lapis_ore");
    private static final Set<String> NEEDS_IRON = Set.of("gold_ore", "redstone_ore", "diamond_ore", "emerald_ore");

    /**
     * True when the held pickaxe is good enough for the ore to drop anything in the game (the jar's {@code needs_*_tool}
     * block tags), so a wooden pickaxe on diamond ore pays nothing. Blocks without a tier are always fine.
     */
    static boolean tierOk(String blockId, String heldId) {
        String b = blockId.substring(blockId.indexOf(':') + 1);
        String ore = b.startsWith("deepslate_") ? b.substring("deepslate_".length()) : b;
        int need = ore.equals("ancient_debris") ? 3 : NEEDS_IRON.contains(ore) ? 2 : NEEDS_STONE.contains(ore) ? 1 : 0;
        return need == 0 || tier(heldId) >= need;
    }

    private static int tier(String heldId) {
        return switch (heldId == null ? "" : heldId) {
            case "minecraft:stone_pickaxe", "minecraft:copper_pickaxe" -> 1;
            case "minecraft:iron_pickaxe" -> 2;
            case "minecraft:diamond_pickaxe", "minecraft:netherite_pickaxe" -> 3;
            default -> 0;
        };
    }

    /** True when the block counts as grown. Blocks without growth are always grown; an unreadable state counts as not grown. */
    static boolean mature(Reward r, String state) {
        if (r.matureAge() < 0) {
            return true;
        }
        int i = state == null ? -1 : state.indexOf("age=");
        if (i < 0) {
            return false;
        }
        int end = i + 4;
        while (end < state.length() && Character.isDigit(state.charAt(end))) {
            end++;
        }
        try {
            return Integer.parseInt(state.substring(i + 4, end)) >= r.matureAge();
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** The state to plant again, e.g. {@code minecraft:wheat[age=0]}. */
    static String replantState(String blockId) {
        return blockId + "[age=0]";
    }
}
