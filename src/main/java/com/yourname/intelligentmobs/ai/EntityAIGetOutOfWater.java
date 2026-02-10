package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.pathfinding.Path;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * AI task that helps entities escape water by pathfinding to nearby land
 * - Detects when entity is in water OR touching water blocks
 * - Aggressive water avoidance - triggers immediately on water contact
 * - Saves original pathfinding destination before escaping
 * - Pathfinds through water toward destination while escaping
 * - Restores original path when back on land
 * - Sends chat message if stuck in water for too long
 */
public class EntityAIGetOutOfWater extends EntityAIBase {
    private final EntityCreature entity;
    private final World world;
    private final double speed;
    private BlockPos targetPos; // Land position to escape to
    private BlockPos originalDestination; // Original pathfinding destination (restored after)
    private int checkCooldown;
    private int stuckTimer; // Track how long stuck in water
    private static final int CHECK_INTERVAL = 10; // Check every 0.5 seconds
    private static final int STUCK_MESSAGE_THRESHOLD = 400; // Send message after 20 seconds stuck
    private boolean messageSent; // Track if we already sent stuck message

    public EntityAIGetOutOfWater(EntityCreature entity, double speed) {
        this.entity = entity;
        this.world = entity.world;
        this.speed = speed;
        this.setMutexBits(0); // No mutex - allow concurrent attack AI
        this.checkCooldown = 0;
        this.stuckTimer = 0;
        this.messageSent = false;
        this.originalDestination = null;
    }

    @Override
    public boolean shouldExecute() {
        // Check periodically
        if (checkCooldown > 0) {
            checkCooldown--;
            return false;
        }

        checkCooldown = CHECK_INTERVAL;

        // Execute if entity is in water OR touching water blocks
        // This makes water avoidance more aggressive
        if (!entity.isInWater() && !isTouchingWater()) {
            return false;
        }

        // Find nearby land
        targetPos = findNearbyLand();
        return targetPos != null;
    }

    /**
     * Check if entity is touching water blocks (feet level or surrounding)
     * More aggressive than isInWater() - triggers on any water contact
     */
    private boolean isTouchingWater() {
        BlockPos entityPos = entity.getPosition();

        // Check block at feet level
        if (world.getBlockState(entityPos).getMaterial() == Material.WATER) {
            return true;
        }

        // Check block below (standing in shallow water)
        if (world.getBlockState(entityPos.down()).getMaterial() == Material.WATER) {
            return true;
        }

        // Check surrounding blocks at feet level (touching water from side)
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) continue;
                BlockPos checkPos = entityPos.add(x, 0, z);
                if (world.getBlockState(checkPos).getMaterial() == Material.WATER) {
                    return true;
                }
            }
        }

        return false;
    }

    @Override
    public boolean shouldContinueExecuting() {
        // Stop if no longer in water AND not touching water
        if (!entity.isInWater() && !isTouchingWater()) {
            return false;
        }

        // Stop if reached target (closer threshold to ensure entity reaches land)
        if (targetPos != null) {
            double distance = entity.getDistance(targetPos.getX(), targetPos.getY(), targetPos.getZ());
            if (distance < 1.0) {
                return false;
            }
        }

        // Stop if pathfinding failed
        return !entity.getNavigator().noPath();
    }

    @Override
    public void startExecuting() {
        // Save original pathfinding destination
        if (!entity.getNavigator().noPath()) {
            Path currentPath = entity.getNavigator().getPath();
            if (currentPath != null) {
                PathPoint finalPoint = currentPath.getFinalPathPoint();
                if (finalPoint != null) {
                    originalDestination = new BlockPos(finalPoint.x, finalPoint.y, finalPoint.z);
                }
            }
        }

        if (targetPos != null) {
            // Try to pathfind to land
            entity.getNavigator().tryMoveToXYZ(targetPos.getX(), targetPos.getY(), targetPos.getZ(), speed);
        }
    }

    @Override
    public void updateTask() {
        // Pathfind through water toward original destination if one exists
        // Otherwise just head to land
        BlockPos pathfindTarget = targetPos;

        if (originalDestination != null && entity.isInWater()) {
            // Calculate direction toward original destination
            double dx = originalDestination.getX() - entity.posX;
            double dz = originalDestination.getZ() - entity.posZ;
            double distance = Math.sqrt(dx * dx + dz * dz);

            if (distance > 5.0) {
                // Move through water toward original destination
                // This allows water pathfinding toward goal while escaping
                pathfindTarget = new BlockPos(
                    entity.posX + (dx / distance) * 10.0,
                    entity.posY,
                    entity.posZ + (dz / distance) * 10.0
                );
            }
        }

        // Keep trying to pathfind
        if (pathfindTarget != null && entity.getNavigator().noPath()) {
            entity.getNavigator().tryMoveToXYZ(pathfindTarget.getX(), pathfindTarget.getY(), pathfindTarget.getZ(), speed);
        }

        // Track stuck time
        stuckTimer++;

        // If stuck for too long, send chat message
        if (stuckTimer > STUCK_MESSAGE_THRESHOLD && !messageSent && entity instanceof EntitySoldierBase) {
            sendStuckInWaterMessage((EntitySoldierBase) entity);
            messageSent = true;
        }
    }

    @Override
    public void resetTask() {
        // Restore original pathfinding destination after escaping water
        if (originalDestination != null && !entity.isInWater() && !isTouchingWater()) {
            entity.getNavigator().tryMoveToXYZ(
                originalDestination.getX(),
                originalDestination.getY(),
                originalDestination.getZ(),
                1.0D
            );
        }

        targetPos = null;
        originalDestination = null;
        stuckTimer = 0;
        messageSent = false;
    }

    /**
     * Send chat message that soldier is stuck in water
     */
    private void sendStuckInWaterMessage(EntitySoldierBase soldier) {
        String clanName = soldier.getClanName() != null ? soldier.getClanName() : "Unknown";
        BlockPos pos = soldier.getPosition();

        String message = net.minecraft.util.text.TextFormatting.YELLOW + "[" + clanName + " Soldier " + soldier.getSoldierID() + "] " +
                        net.minecraft.util.text.TextFormatting.RED + "I'm stuck in water! " +
                        net.minecraft.util.text.TextFormatting.GRAY +
                        "at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ();

        // Send to nearby players (within 64 blocks)
        for (net.minecraft.entity.player.EntityPlayer player : world.playerEntities) {
            if (player.getDistance(soldier) <= 64.0) {
                player.sendMessage(new net.minecraft.util.text.TextComponentString(message));
            }
        }
    }

    /**
     * Find a nearby land position (non-water block) within 16 blocks
     */
    private BlockPos findNearbyLand() {
        BlockPos entityPos = entity.getPosition();

        // Search in expanding radius
        for (int radius = 2; radius <= 16; radius += 2) {
            // Search in a circle at current Y level and one level up
            for (int yOffset = 0; yOffset <= 1; yOffset++) {
                for (int xOffset = -radius; xOffset <= radius; xOffset++) {
                    for (int zOffset = -radius; zOffset <= radius; zOffset++) {
                        // Skip if too close to center
                        if (Math.abs(xOffset) < 2 && Math.abs(zOffset) < 2) {
                            continue;
                        }

                        BlockPos checkPos = entityPos.add(xOffset, yOffset, zOffset);

                        // Check if this is a valid land position
                        if (isValidLandPosition(checkPos)) {
                            return checkPos;
                        }
                    }
                }
            }
        }

        return null;
    }

    /**
     * Check if a position is valid land (not water, has solid ground below, has air above)
     * IMPORTANT: Position must be at least 3 blocks away from water to prevent bobbing at edge
     */
    private boolean isValidLandPosition(BlockPos pos) {
        // Check if position is water
        if (world.getBlockState(pos).getMaterial() == Material.WATER) {
            return false;
        }

        // Check if position has air or replaceable block
        Material posMaterial = world.getBlockState(pos).getMaterial();
        if (posMaterial != Material.AIR && posMaterial.blocksMovement()) {
            return false;
        }

        // Check if has solid ground below
        BlockPos below = pos.down();
        Material belowMaterial = world.getBlockState(below).getMaterial();
        if (!belowMaterial.isSolid() || belowMaterial == Material.WATER) {
            return false;
        }

        // Check if has air above (so entity can stand)
        BlockPos above = pos.up();
        Material aboveMaterial = world.getBlockState(above).getMaterial();
        if (aboveMaterial != Material.AIR && aboveMaterial.blocksMovement()) {
            return false;
        }

        // CRITICAL: Ensure position is at least 2 blocks from any water (prevents edge bobbing)
        // Check 2-block radius around position
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                BlockPos checkPos = pos.add(x, 0, z);
                if (world.getBlockState(checkPos).getMaterial() == Material.WATER) {
                    return false; // Too close to water
                }
                // Also check one block down
                if (world.getBlockState(checkPos.down()).getMaterial() == Material.WATER) {
                    return false;
                }
            }
        }

        return true;
    }
}

