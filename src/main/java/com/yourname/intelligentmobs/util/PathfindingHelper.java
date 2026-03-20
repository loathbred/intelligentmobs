package com.yourname.intelligentmobs.util;

import net.minecraft.entity.EntityLiving;
import net.minecraft.util.math.BlockPos;

/**
 * Lightweight pathfinding helper for long-distance navigation
 * Uses checkpoint system to break long paths into manageable chunks
 */
public class PathfindingHelper {
    private static final double CHECKPOINT_THRESHOLD = 24.0; // Use checkpoints beyond this distance
    private static final double CHECKPOINT_RANGE = 20.0; // Distance of each checkpoint
    private static final double CHECKPOINT_ARRIVAL_DISTANCE = 5.0; // Lenient arrival check (accounts for blocks/air)

    /**
     * Navigate entity to target with automatic checkpoint pathfinding
     * Returns the current pathfinding target (either checkpoint or final target)
     *
     * @param entity The entity that's pathfinding
     * @param target Final destination
     * @param currentCheckpoint Current intermediate checkpoint (null if none)
     * @param speed Movement speed
     * @return New checkpoint position (null if navigating directly to target)
     */
    public static BlockPos navigateWithCheckpoints(EntityLiving entity, BlockPos target, BlockPos currentCheckpoint, double speed) {
        double distanceToTarget = entity.getDistance(target.getX(), target.getY(), target.getZ());

        // If close enough, navigate directly to target
        if (distanceToTarget <= CHECKPOINT_THRESHOLD) {
            entity.getNavigator().tryMoveToXYZ(target.getX(), target.getY(), target.getZ(), speed);
            return null; // No checkpoint needed
        }

        // Long distance - use checkpoint pathfinding
        if (currentCheckpoint != null) {
            // Check if we've reached the current checkpoint (lenient check)
            double checkpointDist = entity.getDistance(
                currentCheckpoint.getX(),
                currentCheckpoint.getY(),
                currentCheckpoint.getZ()
            );

            // Lenient arrival - accounts for checkpoints in blocks/air
            if (checkpointDist < CHECKPOINT_ARRIVAL_DISTANCE) {
                // Reached checkpoint, calculate next one
                BlockPos nextCheckpoint = calculateCheckpoint(entity, target);
                entity.getNavigator().tryMoveToXYZ(
                    nextCheckpoint.getX(),
                    nextCheckpoint.getY(),
                    nextCheckpoint.getZ(),
                    speed
                );
                return nextCheckpoint;
            } else {
                // Still moving to current checkpoint
                if (entity.getNavigator().noPath()) {
                    entity.getNavigator().tryMoveToXYZ(
                        currentCheckpoint.getX(),
                        currentCheckpoint.getY(),
                        currentCheckpoint.getZ(),
                        speed
                    );
                }
                return currentCheckpoint;
            }
        } else {
            // No checkpoint yet, calculate first one
            BlockPos firstCheckpoint = calculateCheckpoint(entity, target);
            entity.getNavigator().tryMoveToXYZ(
                firstCheckpoint.getX(),
                firstCheckpoint.getY(),
                firstCheckpoint.getZ(),
                speed
            );
            return firstCheckpoint;
        }
    }

    /**
     * Calculate intermediate checkpoint between entity and target.
     * Returns a point CHECKPOINT_RANGE blocks toward the target, snapped to the
     * surface so the pathfinder always receives a navigable ground position.
     */
    private static BlockPos calculateCheckpoint(EntityLiving entity, BlockPos target) {
        double dx = target.getX() - entity.posX;
        double dz = target.getZ() - entity.posZ;

        double distance = Math.sqrt(dx * dx + dz * dz);

        // Normalize horizontally and scale to checkpoint range
        double factor = CHECKPOINT_RANGE / distance;
        int checkpointX = (int)(entity.posX + (dx * factor));
        int checkpointZ = (int)(entity.posZ + (dz * factor));

        // Interpolate Y toward the target so underground checkpoints stay underground
        int checkpointY = (int)(entity.posY + (target.getY() - entity.posY) * factor);
        return new BlockPos(checkpointX, checkpointY, checkpointZ);
    }

    /**
     * Check if entity is close enough to target (lenient check for blocks/air)
     */
    public static boolean hasReachedTarget(EntityLiving entity, BlockPos target, double arrivalDistance) {
        double distance = entity.getDistance(target.getX(), target.getY(), target.getZ());
        return distance < arrivalDistance;
    }
}
