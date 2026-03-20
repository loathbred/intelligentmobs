package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.util.PathfindingHelper;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import java.util.UUID;

/**
 * Low-priority AI task that keeps soldiers within 25 blocks of their leader
 * Uses lightweight checkpoint pathfinding for long distances
 */
public class EntityAIStayNearLeader extends EntityAIBase {
    private final EntitySoldierBase soldier;
    private final World world;
    private EntityLeaderBase leader;
    private int checkCooldown;
    private static final int CHECK_INTERVAL = 100; // Check every 5 seconds (100 ticks)
    private static final double MAX_DISTANCE = 25.0;
    private BlockPos currentCheckpoint; // Current intermediate checkpoint

    public EntityAIStayNearLeader(EntitySoldierBase soldier) {
        this.soldier = soldier;
        this.world = soldier.world;
        this.setMutexBits(1); // Movement mutex
        this.checkCooldown = 0;
    }

    @Override
    public boolean shouldExecute() {
        // Captains navigate via EntityAIExecuteLeaderOrder — skip to avoid mutex conflict
        if (soldier.isCaptain()) return false;

        // Soldiers with a captain follow them via EntityAISoldierFormation — never pathfind to leader
        if (soldier.getCaptainUUID() != null) return false;

        // Only check periodically (every 5 seconds)
        if (checkCooldown > 0) {
            checkCooldown--;
            return false;
        }

        checkCooldown = CHECK_INTERVAL;

        // Don't execute if soldier has an attack target
        if (soldier.getAttackTarget() != null) {
            return false;
        }

        // Don't execute if soldier has an active work task (prevents tug-of-war with getwood)
        if (com.yourname.intelligentmobs.task.SingleBlockTask.getTaskForSoldier(soldier.getUniqueID()) != null) {
            return false;
        }

        // Get clan and leader
        Clan clan = soldier.getClan();
        if (clan == null) {
            return false;
        }

        // Find leader entity
        leader = findLeader(clan);
        if (leader == null) {
            return false;
        }

        // Check distance to leader
        double distance = soldier.getDistance(leader);

        // If too far from leader, pathfind back
        return distance > MAX_DISTANCE;
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (soldier.isCaptain()) return false;
        if (soldier.getCaptainUUID() != null) return false;
        // Stop if leader is null or soldier has attack target
        if (leader == null || soldier.getAttackTarget() != null) {
            return false;
        }

        // Stop if a work task was assigned
        if (com.yourname.intelligentmobs.task.SingleBlockTask.getTaskForSoldier(soldier.getUniqueID()) != null) {
            return false;
        }

        // Stop if close enough to leader
        double distance = soldier.getDistance(leader);
        return distance > MAX_DISTANCE - 5.0; // Hysteresis: stop at 20 blocks
    }

    @Override
    public void startExecuting() {
        currentCheckpoint = null;
        navigateToLeader();
    }

    @Override
    public void updateTask() {
        if (leader == null) return;

        // Use lightweight checkpoint pathfinding
        currentCheckpoint = PathfindingHelper.navigateWithCheckpoints(
            soldier,
            leader.getPosition(),
            currentCheckpoint,
            1.0D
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
            1.0D
        );
    }

    private EntityLeaderBase findLeader(Clan clan) {
        UUID leaderUUID = clan.getLeaderUUID();
        for (net.minecraft.entity.Entity entity : world.loadedEntityList) {
            if (entity instanceof EntityLeaderBase && entity.getUniqueID().equals(leaderUUID)) {
                return (EntityLeaderBase) entity;
            }
        }
        return null;
    }
}
