package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.util.PathfindingHelper;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.math.BlockPos;

/**
 * AI task for debug pathfinding commands
 * Uses checkpoint system for long-distance pathfinding
 * Higher priority than other AI tasks to ensure command execution
 */
public class EntityAIDebugPathfinding extends EntityAIBase {
    private final EntityLeaderBase leader;
    private BlockPos targetPos;
    private BlockPos currentCheckpoint;
    private boolean active;
    private static final double ARRIVAL_DISTANCE = 3.0;

    public EntityAIDebugPathfinding(EntityLeaderBase leader) {
        this.leader = leader;
        this.setMutexBits(1); // Movement mutex
        this.active = false;
        this.targetPos = null;
        this.currentCheckpoint = null;
    }

    /**
     * Start pathfinding to target position
     * Called by CommandDebugLeader
     */
    public void startPathfinding(BlockPos target) {
        this.targetPos = target;
        this.currentCheckpoint = null;
        this.active = true;
    }

    /**
     * Stop current pathfinding
     * Called by CommandDebugLeader
     */
    public void stopPathfinding() {
        this.active = false;
        this.targetPos = null;
        this.currentCheckpoint = null;
        leader.getNavigator().clearPath();
    }

    /**
     * Check if currently pathfinding
     */
    public boolean isActive() {
        return active;
    }

    /**
     * Get current target position
     */
    public BlockPos getTargetPos() {
        return targetPos;
    }

    @Override
    public boolean shouldExecute() {
        return active && targetPos != null;
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (!active || targetPos == null) {
            return false;
        }

        // Check if reached target
        double distance = leader.getDistance(targetPos.getX(), targetPos.getY(), targetPos.getZ());
        if (distance < ARRIVAL_DISTANCE) {
            return false;
        }

        return true;
    }

    @Override
    public void startExecuting() {
        // Clear attack target to prevent AI interference
        leader.setAttackTarget(null);

        // Start pathfinding with checkpoint system
        currentCheckpoint = null;
        navigateToTarget();
    }

    @Override
    public void updateTask() {
        // Clear attack target every tick to prevent interference
        leader.setAttackTarget(null);

        // Update pathfinding with checkpoint system
        if (targetPos != null) {
            currentCheckpoint = PathfindingHelper.navigateWithCheckpoints(
                leader,
                targetPos,
                currentCheckpoint,
                1.0D
            );
        }
    }

    @Override
    public void resetTask() {
        active = false;
        targetPos = null;
        currentCheckpoint = null;
    }

    /**
     * Start navigation to target using checkpoint system
     */
    private void navigateToTarget() {
        if (targetPos == null) return;

        currentCheckpoint = PathfindingHelper.navigateWithCheckpoints(
            leader,
            targetPos,
            currentCheckpoint,
            1.0D
        );
    }
}
