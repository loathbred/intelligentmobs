package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.util.PathfindingHelper;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * AI task that makes soldiers return to leader when guard mode is enabled
 * - Only activates when leader has guard mode on
 * - Soldiers can still attack while moving back
 * - Lower priority than retreat, higher than idle movement
 */
public class EntityAIGuardModeReturn extends EntityAIBase {
    private final EntitySoldierBase soldier;
    private final World world;
    private EntityLeaderBase leader;
    private int checkCooldown;
    private static final int CHECK_INTERVAL = 60; // Check every 3 seconds
    private static final double GUARD_DISTANCE = 15.0; // Stay within 15 blocks of leader
    private BlockPos currentCheckpoint;

    public EntityAIGuardModeReturn(EntitySoldierBase soldier) {
        this.soldier = soldier;
        this.world = soldier.world;
        this.setMutexBits(0); // No mutex - allow concurrent attack AI
        this.checkCooldown = 0;
    }

    @Override
    public boolean shouldExecute() {
        // Check periodically
        if (checkCooldown > 0) {
            checkCooldown--;
            return false;
        }

        checkCooldown = CHECK_INTERVAL;

        // Get clan and leader
        Clan clan = soldier.getClan();
        if (clan == null) {
            return false;
        }

        // Find leader
        leader = findLeader(clan);
        if (leader == null) {
            return false;
        }

        // Only execute if leader has guard mode enabled
        if (!leader.isGuardMode()) {
            return false;
        }

        // Check distance to leader
        double distance = soldier.getDistance(leader);

        // If too far from leader, pathfind back
        return distance > GUARD_DISTANCE;
    }

    @Override
    public boolean shouldContinueExecuting() {
        // Stop if leader is null or guard mode disabled
        if (leader == null || !leader.isGuardMode()) {
            return false;
        }

        // DON'T stop if soldier has attack target - can attack while returning

        // Stop if close enough to leader
        double distance = soldier.getDistance(leader);
        return distance > GUARD_DISTANCE - 5.0; // Hysteresis: stop at 10 blocks
    }

    @Override
    public void startExecuting() {
        // DON'T clear attack target - soldiers can attack while returning
        currentCheckpoint = null;
        navigateToLeader();
    }

    @Override
    public void updateTask() {
        // DON'T clear attack target - allow attacking while moving back

        if (leader == null) return;

        // Face attack target while retreating to leader
        net.minecraft.entity.EntityLivingBase attackTarget = soldier.getAttackTarget();
        if (attackTarget != null) {
            soldier.getLookHelper().setLookPositionWithEntity(attackTarget, 30.0F, 30.0F);
        }

        // Use lightweight checkpoint pathfinding
        currentCheckpoint = PathfindingHelper.navigateWithCheckpoints(
            soldier,
            leader.getPosition(),
            currentCheckpoint,
            1.1D
        );
    }

    @Override
    public void resetTask() {
        leader = null;
        currentCheckpoint = null;
        soldier.getNavigator().clearPath();
    }

    /**
     * Navigate to leader using checkpoint pathfinding for long distances
     */
    private void navigateToLeader() {
        if (leader == null) return;

        // Use lightweight checkpoint pathfinding helper
        currentCheckpoint = PathfindingHelper.navigateWithCheckpoints(
            soldier,
            leader.getPosition(),
            currentCheckpoint,
            1.1D
        );
    }

    private EntityLeaderBase findLeader(Clan clan) {
        // Create copy to avoid ConcurrentModificationException
        java.util.List<net.minecraft.entity.Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                return (EntityLeaderBase) entity;
            }
        }
        return null;
    }
}
