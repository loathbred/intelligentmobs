package com.yourname.intelligentmobs.handler;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.*;

/**
 * Stuck protocol for leaders during debug pathfinding
 */
public class LeaderStuckProtocol {
    private static final int STUCK_TIME_THRESHOLD = 600; // 30 seconds
    private static final int CHECK_INTERVAL = 20; // Check every second

    private static class LeaderActivity {
        BlockPos lastPosition;
        BlockPos targetPosition;
        long lastMoveTime;
        long lastActivityTime;
        boolean monitoring;

        LeaderActivity(BlockPos pos, BlockPos target, long time) {
            this.lastPosition = pos;
            this.targetPosition = target;
            this.lastMoveTime = time;
            this.lastActivityTime = time;
            this.monitoring = true;
        }
    }

    private static final Map<UUID, LeaderActivity> leaderTracking = new HashMap<>();

    public static void startMonitoring(EntityLeaderBase leader, BlockPos target) {
        long currentTime = leader.world.getTotalWorldTime();
        leaderTracking.put(leader.getUniqueID(), new LeaderActivity(leader.getPosition(), target, currentTime));
        IntelligentMobsMod.logger.info("LeaderStuckProtocol: Started monitoring leader " + leader.getClanName());
    }

    public static void stopMonitoring(EntityLeaderBase leader) {
        leaderTracking.remove(leader.getUniqueID());
        IntelligentMobsMod.logger.info("LeaderStuckProtocol: Stopped monitoring leader " + leader.getClanName());
    }

    public static void updateTracking(World world) {
        if (world.getTotalWorldTime() % CHECK_INTERVAL != 0) {
            return;
        }

        long currentTime = world.getTotalWorldTime();

        // Check all monitored leaders
        for (Map.Entry<UUID, LeaderActivity> entry : leaderTracking.entrySet()) {
            UUID leaderUUID = entry.getKey();
            LeaderActivity activity = entry.getValue();

            if (!activity.monitoring) continue;

            // Find leader entity (create copy to avoid ConcurrentModificationException)
            EntityLeaderBase leader = null;
            List<net.minecraft.entity.Entity> entityList = new ArrayList<>(world.loadedEntityList);
            for (net.minecraft.entity.Entity entity : entityList) {
                if (entity.getUniqueID().equals(leaderUUID) && entity instanceof EntityLeaderBase) {
                    leader = (EntityLeaderBase) entity;
                    break;
                }
            }

            if (leader == null) continue;

            BlockPos currentPos = leader.getPosition();

            // Check if leader has moved
            if (!currentPos.equals(activity.lastPosition)) {
                activity.lastMoveTime = currentTime;
                activity.lastActivityTime = currentTime;
                activity.lastPosition = currentPos;
            }

            // Check if reached target
            double distanceToTarget = currentPos.getDistance(
                activity.targetPosition.getX(),
                activity.targetPosition.getY(),
                activity.targetPosition.getZ()
            );

            if (distanceToTarget <= 2.0) {
                IntelligentMobsMod.logger.info(
                    "LeaderStuckProtocol: Leader " + leader.getClanName() + " reached target!"
                );
                stopMonitoring(leader);
                continue;
            }

            // Calculate time since last activity
            long timeSinceActivity = currentTime - activity.lastActivityTime;

            // Check if stuck
            if (timeSinceActivity >= STUCK_TIME_THRESHOLD) {
                IntelligentMobsMod.logger.warn(
                    "LeaderStuckProtocol: Leader " + leader.getClanName() + " is stuck! Engaging protocol."
                );

                // Send chat message to nearby players
                String clanName = leader.getClanName() != null ? leader.getClanName() : "Unknown";
                String message = TextFormatting.GOLD + "[Leader " + clanName + "] " +
                                TextFormatting.RED + "I'm stuck! " +
                                TextFormatting.GRAY + "Trying to reach " +
                                activity.targetPosition.getX() + ", " +
                                activity.targetPosition.getY() + ", " +
                                activity.targetPosition.getZ();

                for (EntityPlayer player : world.playerEntities) {
                    if (player.getDistance(leader) <= 64.0) {
                        player.sendMessage(new TextComponentString(message));
                    }
                }

                engageStuckProtocol(leader, world, activity.targetPosition);
                activity.lastActivityTime = currentTime; // Reset to prevent spam
            }
        }

        // Clean up tracking for despawned leaders
        leaderTracking.entrySet().removeIf(entry -> {
            UUID uuid = entry.getKey();
            return world.loadedEntityList.stream()
                .noneMatch(e -> e.getUniqueID().equals(uuid));
        });
    }

    private static void engageStuckProtocol(EntityLeaderBase leader, World world, BlockPos targetPos) {
        BlockPos leaderPos = leader.getPosition();

        IntelligentMobsMod.logger.info(
            "Leader " + leader.getClanName() + " is stuck! Teleporting closer to target."
        );

        double horizontalDist = Math.sqrt(
            Math.pow(leaderPos.getX() - targetPos.getX(), 2) +
            Math.pow(leaderPos.getZ() - targetPos.getZ(), 2)
        );

        // Teleport 20 blocks towards target
        double dx = (targetPos.getX() - leaderPos.getX()) / Math.max(horizontalDist, 0.1);
        double dz = (targetPos.getZ() - leaderPos.getZ()) / Math.max(horizontalDist, 0.1);

        double teleportDistance = Math.min(20.0, horizontalDist);

        leader.setPositionAndUpdate(
            leaderPos.getX() + dx * teleportDistance,
            leaderPos.getY(),
            leaderPos.getZ() + dz * teleportDistance
        );

        IntelligentMobsMod.logger.info("Teleported leader " + teleportDistance + " blocks towards target");
    }
}
