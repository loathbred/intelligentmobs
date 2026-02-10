package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.math.BlockPos;

/**
 * AI task for soldiers to stay in formation near their assigned captain
 * - Only activates if soldier has a captain assigned (captainUUID != null)
 * - Maintains 3-block proximity to captain
 * - Higher priority than attack AI - PREVENTS CHASING away from formation
 * - Always active when soldier has captain (supersedes chasing mobs)
 * - Allows concurrent combat (mutex 1 = movement only)
 * - CRITICAL: Keeps gaze on attack target while staying near captain
 * - Soldiers can attack but cannot chase far from captain
 * - Check interval: 40 ticks (2 seconds)
 */
public class EntityAISoldierFormation extends EntityAIBase {
    private final EntitySoldierBase soldier;
    private int recheckTimer;
    private BlockPos targetPos;
    private boolean isActive; // Track if formation is being maintained

    private static final int RECHECK_INTERVAL = 40; // Check every 2 seconds
    private static final double FORMATION_DISTANCE = 3.0D; // Stay within 3 blocks
    private static final double MAX_CHASE_DISTANCE = 5.0D; // Max distance to chase from captain

    public EntityAISoldierFormation(EntitySoldierBase soldier) {
        this.soldier = soldier;
        this.recheckTimer = 0;
        this.isActive = false;
        this.setMutexBits(0); // No mutex - allows concurrent attack AI
    }

    @Override
    public boolean shouldExecute() {
        // Must have a captain assigned
        if (soldier.getCaptainUUID() == null) {
            return false;
        }

        // Only activate during night or when guard mode is active
        // This allows soldiers to follow leader during daytime non-combat
        if (!isFormationActive()) {
            return false;
        }

        // Lightweight check - only run every 40 ticks
        if (recheckTimer > 0) {
            recheckTimer--;
            return false;
        }

        recheckTimer = RECHECK_INTERVAL;

        // Find captain
        EntitySoldierBase captain = soldier.getCaptain();
        if (captain == null) {
            return false;
        }

        // Only activate if soldier is too far from captain OR has attack target far from captain
        // This allows soldiers to attack freely within formation distance
        double distance = soldier.getDistance(captain);

        // If too far from captain, return to formation
        if (distance > FORMATION_DISTANCE) {
            targetPos = captain.getPosition();
            isActive = true;
            return true;
        }

        // If within formation distance, check if attack target would pull soldier too far
        EntityLivingBase attackTarget = soldier.getAttackTarget();
        if (attackTarget != null) {
            double targetDistanceFromCaptain = captain.getDistance(attackTarget);
            // If chasing would pull soldier >MAX_CHASE_DISTANCE from captain, intercept
            if (targetDistanceFromCaptain > MAX_CHASE_DISTANCE) {
                targetPos = captain.getPosition();
                isActive = true;
                return true;
            }
        }

        // Within formation distance and no distant threats - let attack AI handle combat
        return false;
    }

    /**
     * Check if formation should be active
     * Only active during night or when guard mode is enabled
     */
    private boolean isFormationActive() {
        // Find leader to check guard mode
        com.yourname.intelligentmobs.clan.Clan clan = soldier.getClan();
        if (clan == null) {
            return false;
        }

        com.yourname.intelligentmobs.entity.EntityLeaderBase leader = findLeader(clan);
        if (leader == null) {
            return false;
        }

        // Active if guard mode is enabled OR it's night time
        return leader.isGuardMode() || !soldier.world.isDaytime();
    }

    private com.yourname.intelligentmobs.entity.EntityLeaderBase findLeader(com.yourname.intelligentmobs.clan.Clan clan) {
        java.util.List<net.minecraft.entity.Entity> entityList = new java.util.ArrayList<>(soldier.world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof com.yourname.intelligentmobs.entity.EntityLeaderBase) {
                return (com.yourname.intelligentmobs.entity.EntityLeaderBase) entity;
            }
        }
        return null;
    }

    @Override
    public boolean shouldContinueExecuting() {
        EntitySoldierBase captain = soldier.getCaptain();
        if (captain == null) {
            return false;
        }

        // Update target position to captain's current position
        targetPos = captain.getPosition();
        double distance = soldier.getDistance(captain);

        // Stop when back within formation distance
        if (distance <= FORMATION_DISTANCE) {
            // Check if attack target is still far
            EntityLivingBase attackTarget = soldier.getAttackTarget();
            if (attackTarget != null) {
                double targetDistanceFromCaptain = captain.getDistance(attackTarget);
                // Only continue if target is still far from captain
                return targetDistanceFromCaptain > MAX_CHASE_DISTANCE;
            }
            return false; // No threat, stop formation AI
        }

        return true; // Still far from captain, continue returning
    }

    @Override
    public void startExecuting() {
        EntitySoldierBase captain = soldier.getCaptain();
        if (captain != null && targetPos != null) {
            soldier.getNavigator().tryMoveToXYZ(
                targetPos.getX(),
                targetPos.getY(),
                targetPos.getZ(),
                1.0D
            );
        }
    }

    @Override
    public void updateTask() {
        EntitySoldierBase captain = soldier.getCaptain();
        if (captain == null) {
            return;
        }

        // Update target position to captain's current location
        targetPos = captain.getPosition();
        double distance = soldier.getDistance(captain);

        // Navigate back to captain
        soldier.getNavigator().tryMoveToXYZ(
            targetPos.getX(),
            targetPos.getY(),
            targetPos.getZ(),
            1.0D
        );

        // Keep looking at attack target while returning to formation
        // This allows soldiers to still see and attack enemies while maintaining formation
        EntityLivingBase attackTarget = soldier.getAttackTarget();
        if (attackTarget != null) {
            soldier.getLookHelper().setLookPositionWithEntity(attackTarget, 30.0F, 30.0F);
        }
    }

    @Override
    public void resetTask() {
        targetPos = null;
        isActive = false;
        // Don't clear path here - let natural completion handle it
    }
}
