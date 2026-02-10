package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * AI task for captains to guard their leader in a defensive formation
 * - Only activates when soldier is a captain
 * - Captains surround leader on all sides in a circle
 * - Distance: 4 blocks from leader
 * - High priority - captains stay in position instead of chasing enemies
 * - Always active to provide constant protection
 * - Check interval: 60 ticks (3 seconds)
 */
public class EntityAICaptainGuardLeader extends EntityAIBase {
    private final EntitySoldierBase soldier;
    private final World world;
    private int recheckTimer;
    private BlockPos targetPos;

    private static final int RECHECK_INTERVAL = 60; // Check every 3 seconds
    private static final double GUARD_DISTANCE = 4.0D;
    private static final double POSITION_TOLERANCE = 1.5D; // Move if more than 1.5 blocks away

    public EntityAICaptainGuardLeader(EntitySoldierBase soldier) {
        this.soldier = soldier;
        this.world = soldier.world;
        this.recheckTimer = 0;
        this.setMutexBits(0); // No mutex - allow concurrent attack AI
    }

    @Override
    public boolean shouldExecute() {
        // Only captains use this AI
        if (!soldier.isCaptain()) {
            return false;
        }

        // Only activate during night or when guard mode is active
        // This allows captains to move freely during daytime non-combat
        if (!isFormationActive()) {
            return false;
        }

        // Lightweight check - only run every 60 ticks
        if (recheckTimer > 0) {
            recheckTimer--;
            return false;
        }

        recheckTimer = RECHECK_INTERVAL;

        // Find leader
        EntityLeaderBase leader = findLeader();
        if (leader == null) {
            return false;
        }

        // Calculate target position
        BlockPos guardPos = calculateGuardPosition(leader);
        if (guardPos == null) {
            return false;
        }

        // Only move if too far from target position
        double distance = soldier.getDistance(guardPos.getX(), guardPos.getY(), guardPos.getZ());
        if (distance > POSITION_TOLERANCE) {
            targetPos = guardPos;
            return true;
        }

        return false;
    }

    /**
     * Check if formation should be active
     * Only active during night or when guard mode is enabled
     */
    private boolean isFormationActive() {
        // Find leader to check guard mode
        EntityLeaderBase leader = findLeader();
        if (leader == null) {
            return false;
        }

        // Active if guard mode is enabled OR it's night time
        return leader.isGuardMode() || !world.isDaytime();
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (targetPos == null) {
            return false;
        }

        // Find leader
        EntityLeaderBase leader = findLeader();
        if (leader == null) {
            return false;
        }

        // Stop if close enough
        double distance = soldier.getDistance(targetPos.getX(), targetPos.getY(), targetPos.getZ());
        return distance > 1.0D;
    }

    @Override
    public void startExecuting() {
        if (targetPos != null) {
            soldier.getNavigator().tryMoveToXYZ(targetPos.getX(), targetPos.getY(), targetPos.getZ(), 1.0D);
        }
    }

    @Override
    public void updateTask() {
        if (targetPos != null) {
            soldier.getNavigator().tryMoveToXYZ(targetPos.getX(), targetPos.getY(), targetPos.getZ(), 1.0D);
        }

        // Face attack target while moving to guard position
        net.minecraft.entity.EntityLivingBase attackTarget = soldier.getAttackTarget();
        if (attackTarget != null) {
            soldier.getLookHelper().setLookPositionWithEntity(attackTarget, 30.0F, 30.0F);
        }
    }

    @Override
    public void resetTask() {
        targetPos = null;
        soldier.getNavigator().clearPath();
    }

    /**
     * Find this soldier's leader
     */
    private EntityLeaderBase findLeader() {
        String clanName = soldier.getClanName();
        if (clanName == null) {
            return null;
        }

        ClanManager manager = ClanManager.get(world);
        com.yourname.intelligentmobs.clan.Clan clan = manager.getClan(clanName);
        if (clan == null) {
            return null;
        }

        // Find leader entity
        List<Entity> entityList = new ArrayList<>(world.loadedEntityList);
        for (Entity ent : entityList) {
            if (ent.getUniqueID().equals(clan.getLeaderUUID()) && ent instanceof EntityLeaderBase) {
                return (EntityLeaderBase) ent;
            }
        }

        return null;
    }

    /**
     * Calculate guard position based on captain ID and leader's facing direction
     * Captains are distributed evenly in a circle around leader, relative to where leader is facing
     * Captain 0: 90° to leader's right (perpendicular right)
     * Captain 1: 270° to leader's left (perpendicular left)
     * For more captains: distribute evenly around the leader
     * Positions rotate with leader's facing direction
     */
    private BlockPos calculateGuardPosition(EntityLeaderBase leader) {
        int soldierID = soldier.getSoldierID();

        // Get leader's yaw (facing direction in degrees)
        // Minecraft yaw: 0° = South, 90° = West, 180° = North, 270° = East
        float leaderYaw = leader.rotationYaw;

        // Calculate relative angle for this captain
        // Captain 0: 90° to the right, Captain 1: -90° to the left (270°)
        double relativeAngle = 90.0D + soldierID * 180.0D;

        // Combine leader's facing with captain's relative position
        // Convert to radians and adjust for Minecraft's coordinate system
        double totalAngle = Math.toRadians(leaderYaw + relativeAngle);

        // Calculate offset using circle math
        // In Minecraft: X = East/West, Z = South/North
        // We need to adjust the trig functions for Minecraft's coordinate system
        double offsetX = -Math.sin(totalAngle) * GUARD_DISTANCE;
        double offsetZ = Math.cos(totalAngle) * GUARD_DISTANCE;

        // Get leader position
        BlockPos leaderPos = leader.getPosition();

        // Calculate target position
        return new BlockPos(
            leaderPos.getX() + offsetX,
            leaderPos.getY(),
            leaderPos.getZ() + offsetZ
        );
    }
}
