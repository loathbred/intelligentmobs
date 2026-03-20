package com.yourname.intelligentmobs.util;

import net.minecraft.block.*;
import net.minecraft.init.Blocks;

/**
 * Utility for tool type detection and material-based speed multipliers.
 *
 * Tool IDs follow the vanilla pattern: "minecraft:<material>_<type>"
 * e.g. "minecraft:iron_pickaxe", "minecraft:stone_hoe".
 *
 * Speed multipliers mirror vanilla harvest speed ratios
 * (wood=2, stone=4, iron=6, gold=12, diamond=8 → normalized to wood baseline):
 *   Wood   → 1.0×
 *   Stone  → 2.0×
 *   Iron   → 3.0×
 *   Gold   → 6.0×  (fast but fragile)
 *   Diamond→ 4.0×
 */
public final class ToolHelper {

    private ToolHelper() {}

    // =========================================================================
    // Tool type
    // =========================================================================

    public enum ToolType { NONE, HOE, AXE, PICKAXE, SHOVEL }

    /**
     * Infer tool type from item registry name (e.g. "minecraft:iron_hoe" → HOE).
     * Returns NONE for null, unknown, or non-tool IDs.
     */
    public static ToolType getToolType(String toolId) {
        if (toolId == null) return ToolType.NONE;
        String id = toolId.toLowerCase();
        if (id.contains("_hoe"))     return ToolType.HOE;
        if (id.contains("_axe"))     return ToolType.AXE;
        if (id.contains("_pickaxe")) return ToolType.PICKAXE;
        if (id.contains("_shovel"))  return ToolType.SHOVEL;
        return ToolType.NONE;
    }

    // =========================================================================
    // Material speed multiplier
    // =========================================================================

    /**
     * Returns the break-time divisor for the given tool ID.
     * Applied as: effectiveBreakTicks = max(1, (int)(baseTicks / multiplier))
     */
    public static float getMaterialMultiplier(String toolId) {
        if (toolId == null) return 1.0f;
        // Strip namespace ("minecraft:wooden_hoe" → "wooden_hoe")
        String id = toolId.toLowerCase();
        int colon = id.indexOf(':');
        if (colon >= 0) id = id.substring(colon + 1);

        if (id.startsWith("wooden_"))  return 1.0f;
        if (id.startsWith("stone_"))   return 2.0f;
        if (id.startsWith("iron_"))    return 3.0f;
        if (id.startsWith("golden_"))  return 6.0f;
        if (id.startsWith("diamond_")) return 4.0f;
        return 1.0f;
    }

    // =========================================================================
    // Tool–block compatibility
    // =========================================================================

    /**
     * Returns true when this tool type provides a speed bonus on the given block.
     * Used to gate whether the multiplier applies in EntityAIWorkTask.
     */
    public static boolean isEffectiveOn(ToolType type, Block block) {
        switch (type) {
            case HOE:
                return block instanceof BlockTallGrass
                    || block instanceof BlockFlower
                    || block instanceof BlockMushroom
                    || block instanceof BlockDoublePlant
                    || block instanceof BlockCrops;

            case AXE:
                return block instanceof BlockLog
                    || block instanceof BlockNewLog;

            case PICKAXE:
                return block == Blocks.STONE
                    || block == Blocks.COBBLESTONE
                    || block == Blocks.SANDSTONE
                    || block == Blocks.RED_SANDSTONE
                    || block == Blocks.NETHERRACK
                    || block == Blocks.END_STONE
                    || block == Blocks.OBSIDIAN
                    || block == Blocks.COAL_ORE
                    || block == Blocks.IRON_ORE
                    || block == Blocks.GOLD_ORE
                    || block == Blocks.DIAMOND_ORE
                    || block == Blocks.EMERALD_ORE
                    || block == Blocks.REDSTONE_ORE
                    || block == Blocks.LIT_REDSTONE_ORE
                    || block == Blocks.LAPIS_ORE
                    || block == Blocks.QUARTZ_ORE;

            case SHOVEL:
                return block == Blocks.DIRT
                    || block == Blocks.GRASS
                    || block == Blocks.SAND
                    || block == Blocks.GRAVEL
                    || block == Blocks.SOUL_SAND
                    || block == Blocks.CLAY;

            default:
                return false;
        }
    }

    // =========================================================================
    // Convenience: compute effective break ticks
    // =========================================================================

    /**
     * Applies the material multiplier to {@code baseTicks} if the tool is
     * effective on the block; otherwise returns {@code baseTicks} unchanged.
     * Result is always >= 1.
     */
    public static int effectiveBreakTicks(int baseTicks, String toolId, Block block) {
        ToolType type = getToolType(toolId);
        if (type == ToolType.NONE || !isEffectiveOn(type, block)) return baseTicks;
        return Math.max(1, (int)(baseTicks / getMaterialMultiplier(toolId)));
    }
}
