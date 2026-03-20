package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.battle.LeaderAction;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.command.CommandOrder;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.order.ExploreOrder;
import com.yourname.intelligentmobs.order.Order;
import com.yourname.intelligentmobs.util.ToolHelper;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockMushroom;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.List;

/**
 * Passive AI: opportunistically breaks harvestable plants (tall grass, flowers,
 * mushrooms, double-plant lower half) within arm's reach as the entity moves.
 *
 * Active only when:
 *   - The entity is not in combat (no attack target).
 *   - The clan has no active orders other than ExploreOrder.
 *
 * Design goals:
 *   - mutex bits = 0: runs alongside ALL other AI tasks — never blocks movement.
 *   - No navigation: only checks blocks at the entity's current position.
 *   - 0.5-second (10-tick) cooldown between each plant break.
 *   - Awards 1 herb to the clan per plant broken.
 *
 * Intended to eventually replace GatherPlantsOrder as the primary herb collection.
 */
public class EntityAIPassiveHerbCollect extends EntityAIBase {

    /** Scan a 3×3 footprint at the entity's feet level. */
    private static final int SCAN_RADIUS = 1;

    /** Base ticks between plant breaks (0.5 s at 20 tps, no tool). */
    private static final int BASE_BREAK_COOLDOWN = 10;

    private final EntityMob entity;
    private int cooldownTicks = 0;

    public EntityAIPassiveHerbCollect(EntityMob entity) {
        this.entity = entity;
        this.setMutexBits(0); // no mutual exclusion — runs alongside everything
    }

    @Override
    public boolean shouldExecute() {
        if (entity.world.isRemote) return false;
        if (!entity.world.isDaytime()) return false;
        if (entity.getAttackTarget() != null) return false;
        if (isInCombat()) return false;
        Clan clan = getClan();
        if (clan == null) return false;
        return !hasNonExploreOrders(clan);
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (!entity.world.isDaytime()) return false;
        if (entity.getAttackTarget() != null) return false;
        if (isInCombat()) return false;
        Clan clan = getClan();
        if (clan == null) return false;
        return !hasNonExploreOrders(clan);
    }

    @Override
    public void startExecuting() {
        cooldownTicks = 0;
    }

    @Override
    public void updateTask() {
        // Decrement cooldown every tick; only attempt a break when it reaches zero
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }

        World    world      = entity.world;
        BlockPos entityFeet = entity.getPosition();

        for (int x = -SCAN_RADIUS; x <= SCAN_RADIUS; x++) {
            for (int z = -SCAN_RADIUS; z <= SCAN_RADIUS; z++) {
                BlockPos    pos   = entityFeet.add(x, 0, z);
                IBlockState state = world.getBlockState(pos);

                if (!isHarvestablePlant(state)) continue;

                world.setBlockToAir(pos);
                world.playEvent(2001, pos, net.minecraft.block.Block.getStateId(state)); // break sound + particles

                Clan clan = getClan();
                if (clan != null) {
                    clan.addResource(Clan.RESOURCE_HERBS, 1);
                    IntelligentMobsMod.logger.debug(
                        entity.getName() + " passively collected herb at " + pos
                        + " (" + clan.getClanName() + " herbs: "
                        + clan.getResource(Clan.RESOURCE_HERBS) + ")"
                    );
                }

                // Damage tool on use; compute next cooldown from tool quality
                String toolId = getEntityTool();
                damageTool(1);
                cooldownTicks = computeBreakCooldown(toolId);
                return; // one plant per break event
            }
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    /**
     * Returns true if the clan has any active order that is NOT an ExploreOrder.
     * ExploreOrder is allowed because the leader is just wandering/scouting —
     * passive collection during exploration is the intended behaviour.
     */
    private boolean hasNonExploreOrders(Clan clan) {
        List<Order> orders = CommandOrder.ACTIVE_ORDERS.get(clan.getClanName());
        if (orders == null || orders.isEmpty()) return false;
        for (Order order : orders) {
            if (!(order instanceof ExploreOrder)) return true;
        }
        return false;
    }

    private boolean isHarvestablePlant(IBlockState state) {
        net.minecraft.block.Block block = state.getBlock();
        if (block instanceof BlockTallGrass) return true;
        if (block instanceof BlockFlower)    return true;
        if (block instanceof BlockMushroom)  return true;
        if (block instanceof BlockDoublePlant) {
            try {
                return state.getValue(BlockDoublePlant.HALF) == BlockDoublePlant.EnumBlockHalf.LOWER;
            } catch (Exception ignored) {
                return false;
            }
        }
        return false;
    }

    /** True when the battle manager has assigned an ATTACK or RETREAT order to this entity. */
    private boolean isInCombat() {
        if (entity instanceof EntitySoldierBase) {
            LeaderAction action = ((EntitySoldierBase) entity).getLeaderAssignedAction();
            return action == LeaderAction.ATTACK || action == LeaderAction.RETREAT;
        }
        return false;
    }

    private Clan getClan() {
        if (entity instanceof EntitySoldierBase) return ((EntitySoldierBase) entity).getClan();
        if (entity instanceof EntityLeaderBase)  return ((EntityLeaderBase)  entity).getClan();
        return null;
    }

    /** Returns the entity's current tool ID, or null if none / wrong type. */
    private String getEntityTool() {
        String toolId;
        if (entity instanceof EntitySoldierBase) toolId = ((EntitySoldierBase) entity).getTool();
        else if (entity instanceof EntityLeaderBase) toolId = ((EntityLeaderBase) entity).getTool();
        else return null;
        // Only hoes provide a bonus for herb collection
        return ToolHelper.getToolType(toolId) == ToolHelper.ToolType.HOE ? toolId : null;
    }

    /** Damage the entity's tool by 1 use. */
    private void damageTool(int amount) {
        if (entity instanceof EntitySoldierBase) ((EntitySoldierBase) entity).damageTool(amount);
        else if (entity instanceof EntityLeaderBase) ((EntityLeaderBase) entity).damageTool(amount);
    }

    /**
     * Compute the cooldown for the next break based on the hoe's material.
     * A null toolId (no hoe equipped) returns the full base cooldown.
     * Minimum 2 ticks to avoid single-frame harvesting.
     */
    private int computeBreakCooldown(String toolId) {
        if (toolId == null) return BASE_BREAK_COOLDOWN;
        float mult = ToolHelper.getMaterialMultiplier(toolId);
        return Math.max(2, (int)(BASE_BREAK_COOLDOWN / mult));
    }
}
