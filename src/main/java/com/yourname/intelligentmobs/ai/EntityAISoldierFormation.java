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

    private static final int RECHECK_INTERVAL = 20; // Check every 1 second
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
        // Force-return: captain is too far from the leader squad.
        // Bypasses the recheck timer and captain-UUID check so it activates at priority 1.
        if (soldier.isForceReturn()) {
            BlockPos target = soldier.getForceReturnTarget();
            if (target == null) return false;
            targetPos = target;
            return soldier.getDistanceSq(target.getX(), target.getY(), target.getZ())
                   > FORMATION_DISTANCE * FORMATION_DISTANCE;
        }

        // Must have a captain assigned
        if (soldier.getCaptainUUID() == null) {
            return false;
        }

        // Disabled while the soldier is executing a work task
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
     * Formation is active whenever the soldier is NOT executing a work task.
     * Soldiers always follow their captain — day, night, combat, explore — unless
     * they have been individually assigned a SingleBlockTask (getwood, digshaft, etc.).
     */
    private boolean isFormationActive() {
        return com.yourname.intelligentmobs.task.SingleBlockTask
                   .getTaskForSoldier(soldier.getUniqueID()) == null;
    }

    @Override
    public boolean shouldContinueExecuting() {
        // Force-return path
        if (soldier.isForceReturn()) {
            BlockPos target = soldier.getForceReturnTarget();
            if (target == null) return false;
            targetPos = target;
            return soldier.getDistanceSq(target.getX(), target.getY(), target.getZ())
                   > FORMATION_DISTANCE * FORMATION_DISTANCE;
        }

        // Stop if a work task was assigned mid-formation
        if (!isFormationActive()) return false;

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
        if (captain != null) {
            BlockPos nav = getOffsetNavTarget(captain);
            soldier.getNavigator().tryMoveToXYZ(nav.getX() + 0.5, nav.getY(), nav.getZ() + 0.5, 1.0D);
        }
    }

    @Override
    public void updateTask() {
        // Force-return path: navigate toward leader squad, look at attack target if any
        if (soldier.isForceReturn()) {
            BlockPos target = soldier.getForceReturnTarget();
            if (target != null) {
                soldier.getNavigator().tryMoveToXYZ(target.getX(), target.getY(), target.getZ(), 1.0D);
            }
            EntityLivingBase attackTarget = soldier.getAttackTarget();
            if (attackTarget != null) {
                soldier.getLookHelper().setLookPositionWithEntity(attackTarget, 30.0F, 30.0F);
            }
            return;
        }

        EntitySoldierBase captain = soldier.getCaptain();
        if (captain == null) return;

        // Re-issue navigation every 10 ticks to avoid stale paths without spamming every tick
        if (recheckTimer % 10 == 0) {
            BlockPos nav = getOffsetNavTarget(captain);
            soldier.getNavigator().tryMoveToXYZ(nav.getX() + 0.5, nav.getY(), nav.getZ() + 0.5, 1.0D);
            targetPos = nav;
        }

        // Keep looking at attack target while returning to formation
        EntityLivingBase attackTarget = soldier.getAttackTarget();
        if (attackTarget != null) {
            soldier.getLookHelper().setLookPositionWithEntity(attackTarget, 30.0F, 30.0F);
        }
    }

    /**
     * Returns a nav target 1.5 blocks away from the captain in the direction the soldier
     * is currently approaching from. This prevents soldiers on the same captain from all
     * pathing to the exact same block, which causes them to block each other and lock up.
     */
    private BlockPos getOffsetNavTarget(EntitySoldierBase captain) {
        double dx = soldier.posX - captain.posX;
        double dz = soldier.posZ - captain.posZ;
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist < 0.5) {
            // Soldier is basically on top of captain — use raw captain position
            return captain.getPosition();
        }
        double nx = dx / dist;
        double nz = dz / dist;
        return new BlockPos(captain.posX + nx * 1.5, captain.posY, captain.posZ + nz * 1.5);
    }

    @Override
    public void resetTask() {
        targetPos = null;
        isActive = false;
        // Don't clear path here - let natural completion handle it
    }
}
