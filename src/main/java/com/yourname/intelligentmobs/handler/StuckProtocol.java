package com.yourname.intelligentmobs.handler;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.*;

/**
 * Monitors soldiers for being stuck and triggers recovery protocol
 */
public class StuckProtocol {
    private static final int STUCK_TIME_THRESHOLD = 600; // 30 seconds (600 ticks)
    private static final int CHECK_INTERVAL = 20; // Check every second

    // Track soldier activity
    private static class SoldierActivity {
        BlockPos lastPosition;
        long lastMoveTime;
        long lastBlockBreakTime;
        long lastActivityTime;

        SoldierActivity(BlockPos pos, long time) {
            this.lastPosition = pos;
            this.lastMoveTime = time;
            this.lastBlockBreakTime = time;
            this.lastActivityTime = time;
        }
    }

    private static final Map<UUID, SoldierActivity> soldierTracking = new HashMap<>();

    /**
     * Update tracking for all soldiers (called every tick from world tick)
     */
    public static void updateTracking(World world) {
        if (world.getTotalWorldTime() % CHECK_INTERVAL != 0) {
            return; // Only check every second
        }

        long currentTime = world.getTotalWorldTime();

        // Check all loaded soldiers (create copy to avoid ConcurrentModificationException)
        List<net.minecraft.entity.Entity> entityList = new ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (!(entity instanceof EntitySoldierBase)) continue;

            EntitySoldierBase soldier = (EntitySoldierBase) entity;
            UUID soldierUUID = soldier.getUniqueID();
            BlockPos currentPos = soldier.getPosition();

            // Get or create activity tracker
            SoldierActivity activity = soldierTracking.get(soldierUUID);
            if (activity == null) {
                activity = new SoldierActivity(currentPos, currentTime);
                soldierTracking.put(soldierUUID, activity);
                continue;
            }

            // Check if soldier has a task (only monitor soldiers with tasks)
            SingleBlockTask task = SingleBlockTask.getTaskForSoldier(soldierUUID);
            if (task == null || task.isCompleted()) {
                // No active task, reset tracking
                activity.lastActivityTime = currentTime;
                activity.lastPosition = currentPos;
                continue;
            }

            // Check if soldier has moved
            if (!currentPos.equals(activity.lastPosition)) {
                activity.lastMoveTime = currentTime;
                activity.lastActivityTime = currentTime;
                activity.lastPosition = currentPos;
            }

            // Calculate time since last activity
            long timeSinceActivity = currentTime - activity.lastActivityTime;

            // Check if stuck
            if (timeSinceActivity >= STUCK_TIME_THRESHOLD) {
                IntelligentMobsMod.logger.warn(
                    "Soldier " + soldier.getSoldierID() + " is stuck! Teleporting to leader."
                );

                // Send chat message to nearby players
                String taskDescription = task != null ? getTaskDescription(task) : "unknown task";
                sendStuckMessage(world, soldier, taskDescription, currentPos);

                // Teleport to leader
                teleportToLeader(soldier, world);

                activity.lastActivityTime = currentTime; // Reset to prevent spam
            }
        }

        // Clean up tracking for despawned soldiers
        soldierTracking.entrySet().removeIf(entry -> {
            UUID uuid = entry.getKey();
            return world.loadedEntityList.stream()
                .noneMatch(e -> e.getUniqueID().equals(uuid));
        });
    }

    /**
     * Called when a soldier breaks a block - updates activity tracking
     */
    public static void onBlockBroken(EntitySoldierBase soldier, World world) {
        UUID soldierUUID = soldier.getUniqueID();
        long currentTime = world.getTotalWorldTime();

        SoldierActivity activity = soldierTracking.get(soldierUUID);
        if (activity != null) {
            activity.lastBlockBreakTime = currentTime;
            activity.lastActivityTime = currentTime;
        }
    }

    /**
     * Teleport stuck soldier to their leader
     */
    private static void teleportToLeader(EntitySoldierBase soldier, World world) {
        String clanName = soldier.getClanName();
        if (clanName == null) {
            IntelligentMobsMod.logger.warn("Cannot teleport soldier - no clan name");
            return;
        }

        // Find leader
        ClanManager manager = ClanManager.get(world);
        Clan clan = manager.getClan(clanName);
        if (clan == null) {
            IntelligentMobsMod.logger.warn("Cannot teleport soldier - clan not found");
            return;
        }

        // Find leader entity
        com.yourname.intelligentmobs.entity.EntityLeaderBase leader = null;
        List<net.minecraft.entity.Entity> entityList = new ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) &&
                entity instanceof com.yourname.intelligentmobs.entity.EntityLeaderBase) {
                leader = (com.yourname.intelligentmobs.entity.EntityLeaderBase) entity;
                break;
            }
        }

        if (leader == null) {
            IntelligentMobsMod.logger.warn("Cannot teleport soldier - leader not found");
            return;
        }

        // Teleport to leader
        soldier.setPositionAndUpdate(leader.posX, leader.posY, leader.posZ);
        IntelligentMobsMod.logger.info("Teleported soldier " + soldier.getSoldierID() + " to leader");
    }

    /**
     * Send stuck message to nearby players
     */
    private static void sendStuckMessage(World world, EntitySoldierBase soldier, String taskDescription, BlockPos pos) {
        String clanName = soldier.getClanName() != null ? soldier.getClanName() : "Unknown";
        String message = TextFormatting.YELLOW + "[" + clanName + " Soldier " + soldier.getSoldierID() + "] " +
                        TextFormatting.RED + "I'm stuck! " +
                        TextFormatting.GRAY + "Task: " + taskDescription +
                        " at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ();

        // Send to nearby players (within 64 blocks)
        for (EntityPlayer player : world.playerEntities) {
            if (player.getDistance(soldier) <= 64.0) {
                player.sendMessage(new TextComponentString(message));
            }
        }
    }

    /**
     * Get task description for chat message
     */
    private static String getTaskDescription(SingleBlockTask task) {
        if (task == null) return "unknown";

        switch (task.getTaskType()) {
            case SingleBlockTask.TASK_TYPE_TREE:
                return "chopping tree";
            case SingleBlockTask.TASK_TYPE_NORMAL:
            default:
                return "working";
        }
    }

}
