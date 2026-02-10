package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.util.PathfindingHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * AI task that makes leaders walk backwards slowly while attacking
 * When guard mode enabled: Full retreat away from enemies (fall back command)
 * When not in guard mode but under attack: Slowly walk backwards while attacking (calls protect me via EntityAIProtectMe)
 * Uses lightweight checkpoint pathfinding for long distances
 */
public class EntityAILeaderRetreat extends EntityAIBase {
    private final EntityLeaderBase leader;
    private final World world;
    private BlockPos retreatTarget;
    private BlockPos currentCheckpoint;
    private int recheckTimer;
    private static final int RECHECK_INTERVAL = 40; // Recalculate retreat every 2 seconds
    private static final double FULL_RETREAT_DISTANCE = 20.0; // Full retreat: 20 blocks away
    private static final double SLOW_RETREAT_DISTANCE = 5.0; // Slow retreat: 5 blocks away

    public EntityAILeaderRetreat(EntityLeaderBase leader) {
        this.leader = leader;
        this.world = leader.world;
        this.setMutexBits(0); // No mutex - allow concurrent attack AI
        this.recheckTimer = 0;
    }

    @Override
    public boolean shouldExecute() {
        // Only retreat if under attack
        EntityLivingBase target = leader.getAttackTarget();
        if (target == null) {
            return false;
        }

        // Only activate in guard mode (full retreat)
        // During normal combat, let attack AI handle movement
        return leader.isGuardMode();
    }

    @Override
    public boolean shouldContinueExecuting() {
        // Continue while under attack
        EntityLivingBase target = leader.getAttackTarget();
        if (target == null) {
            return false;
        }

        // If in guard mode, continue full retreat
        // Otherwise, only continue if enemy is close
        if (leader.isGuardMode()) {
            return true;
        } else {
            double distance = leader.getDistance(target);
            return distance < 10.0; // Stop slow retreat if enemy is far
        }
    }

    @Override
    public void startExecuting() {
        currentCheckpoint = null;
        calculateRetreatTarget();
    }

    @Override
    public void updateTask() {
        EntityLivingBase target = leader.getAttackTarget();
        if (target == null) return;

        // Face the enemy while retreating
        leader.getLookHelper().setLookPositionWithEntity(target, 30.0F, 30.0F);

        // Recalculate retreat target periodically
        recheckTimer++;
        if (recheckTimer >= RECHECK_INTERVAL) {
            recheckTimer = 0;
            calculateRetreatTarget();
        }

        if (retreatTarget == null) {
            calculateRetreatTarget();
        }

        if (retreatTarget != null) {
            // Guard mode: Full retreat at normal speed
            // Combat mode: Slow retreat at reduced speed
            double moveSpeed = leader.isGuardMode() ? 1.0D : 0.6D;

            // Use lightweight checkpoint pathfinding for guard mode
            // Use direct pathfinding for slow retreat
            if (leader.isGuardMode()) {
                currentCheckpoint = PathfindingHelper.navigateWithCheckpoints(
                    leader,
                    retreatTarget,
                    currentCheckpoint,
                    moveSpeed
                );
            } else {
                leader.getNavigator().tryMoveToXYZ(
                    retreatTarget.getX(),
                    retreatTarget.getY(),
                    retreatTarget.getZ(),
                    moveSpeed
                );
            }
        }
    }

    @Override
    public void resetTask() {
        retreatTarget = null;
        currentCheckpoint = null;
        recheckTimer = 0;
        leader.getNavigator().clearPath();
    }

    /**
     * Calculate retreat position (away from nearest enemy)
     * Guard mode: Full retreat (20 blocks)
     * Combat mode: Slow retreat (5 blocks)
     */
    private void calculateRetreatTarget() {
        EntityLivingBase target = leader.getAttackTarget();
        if (target == null) {
            retreatTarget = null;
            return;
        }

        Vec3d leaderPos = leader.getPositionVector();
        Vec3d targetPos = target.getPositionVector();

        // Calculate direction away from target
        Vec3d retreatDirection = leaderPos.subtract(targetPos).normalize();

        // Use different retreat distances based on guard mode
        double retreatDistance = leader.isGuardMode() ? FULL_RETREAT_DISTANCE : SLOW_RETREAT_DISTANCE;

        // Move retreat distance blocks in retreat direction
        Vec3d targetPosVec = leaderPos.add(retreatDirection.scale(retreatDistance));

        retreatTarget = new BlockPos(targetPosVec);
    }
}
