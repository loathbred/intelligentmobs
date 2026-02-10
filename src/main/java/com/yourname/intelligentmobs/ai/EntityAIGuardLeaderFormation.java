package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Very low-priority AI that makes soldiers form evenly spaced formation around leader
 * - Checks every 80 ticks (4 seconds) for efficiency
 * - Position based on soldier ID for even distribution
 * - Only active when not in combat and close to leader
 */
public class EntityAIGuardLeaderFormation extends EntityAIBase {
    private final EntitySoldierBase soldier;
    private final World world;
    private EntityLeaderBase leader;
    private int checkCooldown;
    private static final int CHECK_INTERVAL = 80; // Check every 4 seconds
    private static final double FORMATION_RADIUS = 3.0D; // 3 blocks from leader
    private static final double POSITION_THRESHOLD = 2.0D; // How close to position before stopping
    private BlockPos formationPos;

    public EntityAIGuardLeaderFormation(EntitySoldierBase soldier) {
        this.soldier = soldier;
        this.world = soldier.world;
        this.setMutexBits(0); // No mutex - allow concurrent attack AI
        this.checkCooldown = 0;
    }

    @Override
    public boolean shouldExecute() {
        // Only execute if setting enabled
        if (!soldier.isGuardLeaderFormation()) {
            return false;
        }

        // Check periodically (low-cost)
        if (checkCooldown > 0) {
            checkCooldown--;
            return false;
        }

        checkCooldown = CHECK_INTERVAL;

        // Don't execute if soldier is in combat or has work
        if (soldier.getAttackTarget() != null) {
            return false;
        }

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

        // Don't execute if too far from leader (other AI will handle that)
        double distance = soldier.getDistance(leader);
        if (distance > 15.0D) {
            return false;
        }

        // Calculate formation position
        formationPos = calculateFormationPosition();
        if (formationPos == null) {
            return false;
        }

        // Check if already at position
        double distanceToPos = soldier.getDistance(
            formationPos.getX() + 0.5,
            formationPos.getY(),
            formationPos.getZ() + 0.5
        );

        return distanceToPos > POSITION_THRESHOLD;
    }

    @Override
    public boolean shouldContinueExecuting() {
        // Stop if leader gone or soldier has attack target
        if (leader == null || soldier.getAttackTarget() != null) {
            return false;
        }

        // Stop if close enough to position
        if (formationPos != null) {
            double distance = soldier.getDistance(
                formationPos.getX() + 0.5,
                formationPos.getY(),
                formationPos.getZ() + 0.5
            );
            return distance > POSITION_THRESHOLD && !soldier.getNavigator().noPath();
        }

        return false;
    }

    @Override
    public void startExecuting() {
        if (formationPos != null) {
            soldier.getNavigator().tryMoveToXYZ(
                formationPos.getX() + 0.5,
                formationPos.getY(),
                formationPos.getZ() + 0.5,
                1.0D
            );
        }
    }

    @Override
    public void resetTask() {
        leader = null;
        formationPos = null;
        soldier.getNavigator().clearPath();
    }

    /**
     * Calculate formation position around leader based on soldier ID
     * Uses soldier ID to determine angle for even distribution
     */
    private BlockPos calculateFormationPosition() {
        if (leader == null) return null;

        // Use soldier ID to determine angle (8 positions: 0°, 45°, 90°, 135°, 180°, 225°, 270°, 315°)
        int soldierID = soldier.getSoldierID();
        double angleRadians = Math.toRadians((soldierID % 8) * 45.0D);

        // Calculate position in circle around leader
        double offsetX = Math.cos(angleRadians) * FORMATION_RADIUS;
        double offsetZ = Math.sin(angleRadians) * FORMATION_RADIUS;

        double targetX = leader.posX + offsetX;
        double targetY = leader.posY;
        double targetZ = leader.posZ + offsetZ;

        return new BlockPos(targetX, targetY, targetZ);
    }

    private EntityLeaderBase findLeader(Clan clan) {
        // Create copy to avoid ConcurrentModificationException (low cost - only when executing)
        java.util.List<net.minecraft.entity.Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                return (EntityLeaderBase) entity;
            }
        }
        return null;
    }
}
