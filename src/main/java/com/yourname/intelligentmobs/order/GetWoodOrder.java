package com.yourname.intelligentmobs.order;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.block.BlockLog;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

/**
 * Complex order: Find and chop trees in a 50x50 radius around leader
 * - Groups adjacent logs into trees
 * - Groups trees into clumps by distance
 * - Assigns soldiers efficiently
 * - Breaks trees ground-up
 * - Adds wood resource (+4 per log)
 */
public class GetWoodOrder extends Order {
    private static final int SEARCH_RADIUS = 25; // 50x50 area
    private static final int CLUMP_DISTANCE = 10; // Trees within 10 blocks = same clump

    private Map<UUID, List<BlockPos>> soldierAssignments; // Soldier -> list of log positions
    private Map<UUID, Integer> soldierProgress; // Soldier -> current log index
    private Map<UUID, Integer> soldierStuckTimer; // Soldier -> ticks stuck on current log
    private Map<UUID, BlockPos> soldierLastPosition; // Soldier -> last known position
    private boolean initialized = false;

    private static final int STUCK_CHECK_THRESHOLD = 60; // 3 seconds (60 ticks)

    public GetWoodOrder(String orderID, Clan clan, int allottedSoldiers) {
        super(orderID, clan, allottedSoldiers, Order.PRIORITY_NORMAL);
        this.soldierAssignments = new HashMap<>();
        this.soldierProgress = new HashMap<>();
        this.soldierStuckTimer = new HashMap<>();
        this.soldierLastPosition = new HashMap<>();
    }

    @Override
    public void initializeOrder(World world) {
        // Find leader
        EntityLeaderBase leader = findLeader(world);
        if (leader == null) {
            IntelligentMobsMod.logger.warn("GetWoodOrder: Leader not found for " + clan.getClanName());
            completed = true;
            return;
        }

        BlockPos leaderPos = leader.getPosition();

        // Step 1: Find all wood logs in radius
        List<BlockPos> allLogs = findAllLogs(world, leaderPos);
        if (allLogs.isEmpty()) {
            IntelligentMobsMod.logger.info("GetWoodOrder: No wood found in radius");
            completed = true;
            return;
        }

        // Step 2: Group adjacent logs into trees
        List<List<BlockPos>> trees = groupLogsIntoTrees(allLogs, world);
        IntelligentMobsMod.logger.info("GetWoodOrder: Found " + trees.size() + " trees:");
        for (int i = 0; i < trees.size(); i++) {
            List<BlockPos> tree = trees.get(i);
            BlockPos basePos = tree.get(0); // Bottom log
            IntelligentMobsMod.logger.info("  Tree " + i + ": " + tree.size() + " logs at " + basePos);
        }

        // Step 3: Group trees into clumps by distance
        List<List<List<BlockPos>>> clumps = groupTreesIntoClumps(trees);
        IntelligentMobsMod.logger.info("GetWoodOrder: Grouped into " + clumps.size() + " clumps:");
        for (int i = 0; i < clumps.size(); i++) {
            List<List<BlockPos>> clump = clumps.get(i);
            int totalLogs = clump.stream().mapToInt(List::size).sum();
            BlockPos clumpCenter = clump.get(0).get(0);
            IntelligentMobsMod.logger.info("  Clump " + i + ": " + clump.size() + " trees, " + totalLogs + " logs, center: " + clumpCenter);
        }

        // Step 4: Get available soldiers
        List<EntitySoldierBase> availableSoldiers = getAvailableSoldiers(world);
        if (availableSoldiers.size() > allottedSoldiers) {
            availableSoldiers = availableSoldiers.subList(0, allottedSoldiers);
        }

        if (availableSoldiers.isEmpty()) {
            IntelligentMobsMod.logger.warn("GetWoodOrder: No soldiers available");
            completed = true;
            return;
        }

        // Step 5: Assign soldiers to clumps
        assignSoldiersToClumps(availableSoldiers, clumps, world);

        initialized = true;
        IntelligentMobsMod.logger.info(
            "GetWoodOrder initialized: " + allLogs.size() + " logs, " +
            trees.size() + " trees, " + clumps.size() + " clumps, " +
            availableSoldiers.size() + " soldiers"
        );
    }

    @Override
    public void updateOrder(World world) {
        if (!initialized) {
            return;
        }

        boolean allComplete = true;

        for (Map.Entry<UUID, List<BlockPos>> entry : soldierAssignments.entrySet()) {
            UUID soldierUUID = entry.getKey();
            List<BlockPos> assignedLogs = entry.getValue();
            int currentIndex = soldierProgress.getOrDefault(soldierUUID, 0);

            if (currentIndex >= assignedLogs.size()) {
                // This soldier is done, give return order
                continue;
            }

            allComplete = false;

            // Find soldier entity first
            EntitySoldierBase soldier = findSoldier(world, soldierUUID);
            if (soldier == null) {
                continue;
            }

            // Check if soldier has a current task
            SingleBlockTask currentTask = SingleBlockTask.getTaskForSoldier(soldierUUID);
            if (currentTask != null && !currentTask.isCompleted()) {
                // Check if soldier is stuck (for tree-specific stuck detection)
                checkAndHandleTreeStuck(soldier, soldierUUID, assignedLogs, currentIndex, world);
                // Still working on current task
                continue;
            }

            // Assign next log
            if (currentIndex < assignedLogs.size()) {
                BlockPos logPos = assignedLogs.get(currentIndex);

                // Check if log still exists
                if (!(world.getBlockState(logPos).getBlock() instanceof BlockLog)) {
                    // Log already broken or doesn't exist, move to next
                    soldierProgress.put(soldierUUID, currentIndex + 1);
                    continue;
                }

                // Check if soldier can reach it (not directly under but out of range)
                if (!canSoldierReachLog(soldier, logPos)) {
                    IntelligentMobsMod.logger.info(
                        "Soldier " + soldier.getSoldierID() + " can't reach log at " + logPos + ", skipping"
                    );
                    soldierProgress.put(soldierUUID, currentIndex + 1);
                    continue;
                }

                // Create task to break this log (marked as TREE task)
                SingleBlockTask task = new SingleBlockTask(
                    logPos,
                    world.getBlockState(logPos).getBlock(), // Expected: wood
                    Blocks.AIR, // Target: air (break it)
                    false, 0, 0, // No alert
                    Clan.RESOURCE_WOOD, 4, // Add 4 wood resource
                    SingleBlockTask.TASK_TYPE_TREE // Tree task type
                );
                SingleBlockTask.assignTask(soldierUUID, task);

                soldierProgress.put(soldierUUID, currentIndex + 1);

                // Reset stuck timer for new task
                soldierStuckTimer.put(soldierUUID, 0);
                soldierLastPosition.put(soldierUUID, soldier.getPosition());

                // Log task assignment
                IntelligentMobsMod.logger.info(
                    "Soldier " + soldier.getSoldierID() + " assigned log " + (currentIndex + 1) + "/" +
                    assignedLogs.size() + " at " + logPos + " (distance: " +
                    String.format("%.1f", soldier.getDistanceSq(logPos)) + ")"
                );
            }
        }

        if (allComplete) {
            // All soldiers done, issue return order
            completed = true;
            IntelligentMobsMod.logger.info("GetWoodOrder complete for " + clan.getClanName());
        }
    }

    @Override
    public boolean isComplete() {
        return completed;
    }

    /**
     * Check if soldier is stuck on top of a tree and handle it
     */
    private void checkAndHandleTreeStuck(EntitySoldierBase soldier, UUID soldierUUID,
                                         List<BlockPos> assignedLogs, int currentIndex, World world) {
        if (currentIndex >= assignedLogs.size()) {
            return;
        }

        BlockPos targetLog = assignedLogs.get(currentIndex);
        BlockPos soldierPos = soldier.getPosition();
        BlockPos lastPos = soldierLastPosition.get(soldierUUID);

        // Check if soldier has moved
        boolean hasMoved = lastPos == null || !soldierPos.equals(lastPos);

        if (hasMoved) {
            // Reset stuck timer if soldier moved
            soldierStuckTimer.put(soldierUUID, 0);
            soldierLastPosition.put(soldierUUID, soldierPos);
            return;
        }

        // Soldier hasn't moved, increment stuck timer
        int stuckTime = soldierStuckTimer.getOrDefault(soldierUUID, 0) + 1;
        soldierStuckTimer.put(soldierUUID, stuckTime);

        // Check if stuck for 3 seconds
        if (stuckTime >= STUCK_CHECK_THRESHOLD) {
            // Check if soldier is above the target log
            if (soldierPos.getY() > targetLog.getY() &&
                Math.abs(soldierPos.getX() - targetLog.getX()) <= 2 &&
                Math.abs(soldierPos.getZ() - targetLog.getZ()) <= 2) {

                IntelligentMobsMod.logger.info(
                    "Soldier " + soldier.getSoldierID() + " stuck on top of tree at " + soldierPos +
                    ", attempting to dig down"
                );

                // Try to dig down - find block directly below soldier
                BlockPos digPos = soldierPos.down();
                if (world.getBlockState(digPos).getBlock() instanceof net.minecraft.block.BlockLog) {
                    // Clear current task and create dig-down task
                    SingleBlockTask.removeTask(soldierUUID);

                    SingleBlockTask digTask = new SingleBlockTask(
                        digPos,
                        world.getBlockState(digPos).getBlock(), // Expected: wood log
                        net.minecraft.init.Blocks.AIR, // Target: air (break it)
                        false, 0, 0, // No alert
                        Clan.RESOURCE_WOOD, 4, // Add 4 wood resource
                        SingleBlockTask.TASK_TYPE_TREE // Tree task type
                    );
                    SingleBlockTask.assignTask(soldierUUID, digTask);

                    IntelligentMobsMod.logger.info(
                        "Soldier " + soldier.getSoldierID() + " digging down at " + digPos
                    );
                } else {
                    // Can't dig down (not a log below), abandon this tree
                    IntelligentMobsMod.logger.info(
                        "Soldier " + soldier.getSoldierID() + " abandoning tree, moving to next log"
                    );

                    // Clear task and move to next log
                    SingleBlockTask.removeTask(soldierUUID);
                    soldierProgress.put(soldierUUID, currentIndex + 1);
                }

                // Reset stuck timer
                soldierStuckTimer.put(soldierUUID, 0);
            } else if (stuckTime >= STUCK_CHECK_THRESHOLD * 2) {
                // Stuck for 6 seconds but not above tree, skip to next log
                IntelligentMobsMod.logger.info(
                    "Soldier " + soldier.getSoldierID() + " stuck for 6 seconds, skipping to next log"
                );

                SingleBlockTask.removeTask(soldierUUID);
                soldierProgress.put(soldierUUID, currentIndex + 1);
                soldierStuckTimer.put(soldierUUID, 0);
            }
        }
    }

    @Override
    public void cancelOrder() {
        // Clear all tasks for assigned soldiers
        for (UUID soldierUUID : assignedSoldiers) {
            SingleBlockTask.removeTask(soldierUUID);
        }
        // Clear assignments
        soldierAssignments.clear();
        soldierProgress.clear();
        soldierStuckTimer.clear();
        soldierLastPosition.clear();
        assignedSoldiers.clear();
        completed = true;
        IntelligentMobsMod.logger.info("GetWoodOrder cancelled for " + clan.getClanName());
    }

    // Helper methods

    private EntityLeaderBase findLeader(World world) {
        for (Entity entity : world.loadedEntityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                return (EntityLeaderBase) entity;
            }
        }
        return null;
    }

    private EntitySoldierBase findSoldier(World world, UUID soldierUUID) {
        for (Entity entity : world.loadedEntityList) {
            if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                return (EntitySoldierBase) entity;
            }
        }
        return null;
    }

    private List<BlockPos> findAllLogs(World world, BlockPos center) {
        List<BlockPos> logs = new ArrayList<>();
        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int y = -20; y <= 20; y++) { // Check vertical range too
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    BlockPos pos = center.add(x, y, z);
                    if (world.getBlockState(pos).getBlock() instanceof BlockLog) {
                        logs.add(pos);
                    }
                }
            }
        }
        return logs;
    }

    private List<List<BlockPos>> groupLogsIntoTrees(List<BlockPos> logs, World world) {
        List<List<BlockPos>> trees = new ArrayList<>();
        Set<BlockPos> processed = new HashSet<>();

        for (BlockPos log : logs) {
            if (processed.contains(log)) continue;

            List<BlockPos> tree = new ArrayList<>();
            Queue<BlockPos> queue = new LinkedList<>();
            queue.add(log);
            processed.add(log);

            while (!queue.isEmpty()) {
                BlockPos current = queue.poll();
                tree.add(current);

                // Check all 6 adjacent positions
                for (BlockPos adjacent : getAdjacentPositions(current)) {
                    if (!processed.contains(adjacent) && logs.contains(adjacent)) {
                        processed.add(adjacent);
                        queue.add(adjacent);
                    }
                }
            }

            // Sort tree logs from bottom to top (ground-up breaking)
            tree.sort(Comparator.comparingInt(BlockPos::getY));
            trees.add(tree);
        }

        return trees;
    }

    private List<BlockPos> getAdjacentPositions(BlockPos pos) {
        List<BlockPos> adjacent = new ArrayList<>();
        adjacent.add(pos.up());
        adjacent.add(pos.down());
        adjacent.add(pos.north());
        adjacent.add(pos.south());
        adjacent.add(pos.east());
        adjacent.add(pos.west());
        return adjacent;
    }

    private List<List<List<BlockPos>>> groupTreesIntoClumps(List<List<BlockPos>> trees) {
        List<List<List<BlockPos>>> clumps = new ArrayList<>();
        Set<Integer> processed = new HashSet<>();

        for (int i = 0; i < trees.size(); i++) {
            if (processed.contains(i)) continue;

            List<List<BlockPos>> clump = new ArrayList<>();
            Queue<Integer> queue = new LinkedList<>();
            queue.add(i);
            processed.add(i);

            while (!queue.isEmpty()) {
                int currentIdx = queue.poll();
                clump.add(trees.get(currentIdx));

                // Find nearby trees
                BlockPos currentPos = trees.get(currentIdx).get(0);
                for (int j = 0; j < trees.size(); j++) {
                    if (processed.contains(j)) continue;

                    BlockPos otherPos = trees.get(j).get(0);
                    double distance = currentPos.getDistance(otherPos.getX(), otherPos.getY(), otherPos.getZ());

                    if (distance <= CLUMP_DISTANCE) {
                        processed.add(j);
                        queue.add(j);
                    }
                }
            }

            clumps.add(clump);
        }

        return clumps;
    }

    private List<EntitySoldierBase> getAvailableSoldiers(World world) {
        List<EntitySoldierBase> soldiers = new ArrayList<>();
        for (UUID soldierUUID : clan.getSoldiers()) {
            for (Entity entity : world.loadedEntityList) {
                if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                    soldiers.add((EntitySoldierBase) entity);
                    break;
                }
            }
        }
        return soldiers;
    }

    private void assignSoldiersToClumps(List<EntitySoldierBase> soldiers, List<List<List<BlockPos>>> clumps, World world) {
        // Sort clumps by work (most logs first)
        clumps.sort((c1, c2) -> {
            int work1 = c1.stream().mapToInt(List::size).sum();
            int work2 = c2.stream().mapToInt(List::size).sum();
            return Integer.compare(work2, work1);
        });

        int[] soldiersPerClump = new int[clumps.size()];

        // First pass: assign 1 soldier per clump
        int soldierIdx = 0;
        for (int i = 0; i < Math.min(clumps.size(), soldiers.size()); i++) {
            soldiersPerClump[i] = 1;
            soldierIdx++;
        }

        // Second pass: distribute remaining soldiers by work
        while (soldierIdx < soldiers.size()) {
            // Find clump with most work per soldier
            int bestClump = -1;
            double maxWorkRatio = 0;

            for (int i = 0; i < clumps.size(); i++) {
                if (soldiersPerClump[i] == 0) continue;
                int totalWork = clumps.get(i).stream().mapToInt(List::size).sum();
                double workRatio = (double) totalWork / soldiersPerClump[i];

                if (workRatio > maxWorkRatio) {
                    maxWorkRatio = workRatio;
                    bestClump = i;
                }
            }

            if (bestClump >= 0) {
                soldiersPerClump[bestClump]++;
            }
            soldierIdx++;
        }

        // Track assigned logs to prevent duplicates
        Set<BlockPos> assignedLogsSet = new HashSet<>();

        // Assign logs to soldiers
        soldierIdx = 0;
        for (int clumpIdx = 0; clumpIdx < clumps.size(); clumpIdx++) {
            List<List<BlockPos>> clump = clumps.get(clumpIdx);
            int numSoldiers = soldiersPerClump[clumpIdx];
            if (numSoldiers == 0) continue;

            // Flatten all logs in clump
            List<BlockPos> allLogs = new ArrayList<>();
            for (List<BlockPos> tree : clump) {
                allLogs.addAll(tree); // Already sorted ground-up
            }

            // Distribute logs among soldiers (ensuring no duplicates)
            int logsPerSoldier = allLogs.size() / numSoldiers;
            int remainder = allLogs.size() % numSoldiers;

            int logIdx = 0;
            for (int s = 0; s < numSoldiers && soldierIdx < soldiers.size(); s++, soldierIdx++) {
                EntitySoldierBase soldier = soldiers.get(soldierIdx);
                int logsForThisSoldier = logsPerSoldier + (s < remainder ? 1 : 0);

                List<BlockPos> assignedLogs = new ArrayList<>();
                for (int i = 0; i < logsForThisSoldier && logIdx < allLogs.size(); i++, logIdx++) {
                    BlockPos log = allLogs.get(logIdx);
                    if (!assignedLogsSet.contains(log)) {
                        assignedLogs.add(log);
                        assignedLogsSet.add(log); // Mark as assigned
                    } else {
                        IntelligentMobsMod.logger.warn("Duplicate log assignment prevented at " + log);
                    }
                }

                if (!assignedLogs.isEmpty()) {
                    soldierAssignments.put(soldier.getUniqueID(), assignedLogs);
                    soldierProgress.put(soldier.getUniqueID(), 0);
                    assignedSoldiers.add(soldier.getUniqueID());

                    // Log assignment details
                    BlockPos firstLog = assignedLogs.get(0);
                    BlockPos lastLog = assignedLogs.get(assignedLogs.size() - 1);
                    IntelligentMobsMod.logger.info(
                        "  Soldier " + soldier.getSoldierID() + " assigned " + assignedLogs.size() +
                        " logs (from " + firstLog + " to " + lastLog + ")"
                    );
                }
            }
        }

        // Log final assignment summary
        IntelligentMobsMod.logger.info("GetWoodOrder: Assignment complete - " + soldierAssignments.size() + " soldiers assigned");
    }

    private boolean canSoldierReachLog(EntitySoldierBase soldier, BlockPos logPos) {
        BlockPos soldierPos = soldier.getPosition();

        // Check if soldier is directly under the log but out of breaking range
        // Breaking range is ~4 blocks horizontally
        double horizontalDist = Math.sqrt(
            Math.pow(soldierPos.getX() - logPos.getX(), 2) +
            Math.pow(soldierPos.getZ() - logPos.getZ(), 2)
        );

        // If soldier is directly below (< 2 blocks horizontal) and log is high up, they can't reach
        if (horizontalDist < 2 && logPos.getY() - soldierPos.getY() > 5) {
            return false;
        }

        return true;
    }
}
