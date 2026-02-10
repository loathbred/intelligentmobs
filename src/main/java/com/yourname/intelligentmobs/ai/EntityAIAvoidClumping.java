package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Very low-priority AI that makes soldiers avoid clustering
 * - Checks every 40-60 ticks (2-3 seconds) for efficiency
 * - Only moves if another clan soldier is within 1.5 blocks
 * - Small movement offset to avoid clumping
 */
public class EntityAIAvoidClumping extends EntityAIBase {
    private final EntitySoldierBase soldier;
    private final World world;
    private int checkCooldown;
    private static final int CHECK_INTERVAL = 50; // Check every 2.5 seconds
    private static final double CLUMP_DISTANCE = 1.5D; // Minimum distance to maintain
    private Vec3d moveAwayPos;

    public EntityAIAvoidClumping(EntitySoldierBase soldier) {
        this.soldier = soldier;
        this.world = soldier.world;
        this.setMutexBits(0); // No mutex - allow concurrent attack AI
        this.checkCooldown = 0;
    }

    @Override
    public boolean shouldExecute() {
        // Only execute if setting enabled
        if (!soldier.isAvoidClumping()) {
            return false;
        }

        // Check periodically (low-cost)
        if (checkCooldown > 0) {
            checkCooldown--;
            return false;
        }

        checkCooldown = CHECK_INTERVAL;

        // Don't execute if soldier is busy with higher priority tasks
        if (soldier.getAttackTarget() != null) {
            return false;
        }

        // Check for nearby clan soldiers
        moveAwayPos = findMoveAwayPosition();
        return moveAwayPos != null;
    }

    @Override
    public boolean shouldContinueExecuting() {
        // Stop if reached position or if attack target appears
        if (soldier.getAttackTarget() != null) {
            return false;
        }

        if (moveAwayPos != null) {
            double distance = soldier.getDistance(moveAwayPos.x, moveAwayPos.y, moveAwayPos.z);
            return distance > 1.0D && !soldier.getNavigator().noPath();
        }

        return false;
    }

    @Override
    public void startExecuting() {
        if (moveAwayPos != null) {
            soldier.getNavigator().tryMoveToXYZ(moveAwayPos.x, moveAwayPos.y, moveAwayPos.z, 1.0D);
        }
    }

    @Override
    public void resetTask() {
        moveAwayPos = null;
        soldier.getNavigator().clearPath();
    }

    /**
     * Find a position to move away from nearby soldiers
     * Returns null if no nearby soldiers
     */
    private Vec3d findMoveAwayPosition() {
        // Calculate average direction away from nearby soldiers
        double totalX = 0;
        double totalZ = 0;
        int nearbyCount = 0;

        // Create copy to avoid ConcurrentModificationException (low cost - only when executing)
        java.util.List<net.minecraft.entity.Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity instanceof EntitySoldierBase && entity != soldier) {
                EntitySoldierBase otherSoldier = (EntitySoldierBase) entity;

                // Check if same clan
                if (!otherSoldier.getClanName().equals(soldier.getClanName())) {
                    continue;
                }

                // Check distance
                double distance = soldier.getDistance(otherSoldier);
                if (distance < CLUMP_DISTANCE) {
                    // Calculate direction away from this soldier
                    double dx = soldier.posX - otherSoldier.posX;
                    double dz = soldier.posZ - otherSoldier.posZ;

                    totalX += dx;
                    totalZ += dz;
                    nearbyCount++;
                }
            }
        }

        // If no nearby soldiers, don't move
        if (nearbyCount == 0) {
            return null;
        }

        // Normalize direction and create move position (2 blocks away)
        double length = Math.sqrt(totalX * totalX + totalZ * totalZ);
        if (length > 0) {
            totalX /= length;
            totalZ /= length;
        }

        // Move 2 blocks in the away direction
        double targetX = soldier.posX + (totalX * 2.0D);
        double targetZ = soldier.posZ + (totalZ * 2.0D);
        double targetY = soldier.posY;

        return new Vec3d(targetX, targetY, targetZ);
    }
}
