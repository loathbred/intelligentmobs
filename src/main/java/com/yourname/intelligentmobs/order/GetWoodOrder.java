package com.yourname.intelligentmobs.order;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.block.BlockLog;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.*;

/**
 * Order: Find and chop trees in a 20-block radius around leader
 * - Groups adjacent logs into trees
 * - Assigns trees to soldiers evenly (round-robin)
 * - Breaks trees ground-up
 * - Adds wood resource (+4 per log)
 */
public class GetWoodOrder extends Order {
    private static final int SEARCH_RADIUS = 20; // 40x40 area

    private Map<UUID, List<BlockPos>> soldierAssignments; // Soldier -> list of log positions
    private Map<UUID, Integer> soldierProgress; // Soldier -> current log index
    private Map<UUID, Integer> soldierStuckTimer; // Soldier -> ticks stuck on current log
    private Map<UUID, BlockPos> soldierLastPosition; // Soldier -> last known position
    private Map<BlockPos, Integer> logToTreeIndex; // Log -> tree index at scan time
    private boolean initialized = false;

    // Static map for stuck detection to communicate failed log positions
    private static final Map<UUID, BlockPos> failedLogPositions = new HashMap<>();

    private static final int STUCK_CHECK_THRESHOLD = 120; // 6 seconds (120 ticks)

    /**
     * Called by EntitySoldierBase stuck detection when a soldier gives up on a tree log
     */
    public static void markLogFailed(UUID soldierUUID, BlockPos failedPos) {
        failedLogPositions.put(soldierUUID, failedPos);
    }

    public GetWoodOrder(String orderID, Clan clan, int allottedSoldiers) {
        super(orderID, clan, allottedSoldiers, Order.PRIORITY_NORMAL);
        this.soldierAssignments = new HashMap<>();
        this.soldierProgress = new HashMap<>();
        this.soldierStuckTimer = new HashMap<>();
        this.soldierLastPosition = new HashMap<>();
        this.logToTreeIndex = new HashMap<>();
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
        IntelligentMobsMod.logger.info("GetWoodOrder: Found " + trees.size() + " trees");

        // Step 3: Get available soldiers
        List<EntitySoldierBase> availableSoldiers = getAvailableSoldiers(world);
        if (availableSoldiers.size() > allottedSoldiers) {
            availableSoldiers = availableSoldiers.subList(0, allottedSoldiers);
        }

        if (availableSoldiers.isEmpty()) {
            IntelligentMobsMod.logger.warn("GetWoodOrder: No soldiers available");
            completed = true;
            return;
        }

        // Step 4: Assign trees to soldiers evenly
        assignSoldiersToTrees(availableSoldiers, trees);

        initialized = true;
        IntelligentMobsMod.logger.info(
            "GetWoodOrder initialized: " + allLogs.size() + " logs, " +
            trees.size() + " trees, " + availableSoldiers.size() + " soldiers"
        );

        announce(world,
            availableSoldiers.size() + " soldier" + (availableSoldiers.size() == 1 ? "" : "s") +
            " sent to harvest " + trees.size() + " tree" + (trees.size() == 1 ? "" : "s") + ".",
            net.minecraft.util.text.TextFormatting.GREEN);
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
                // This soldier's list is fully queued — done only when task finishes
                SingleBlockTask activeTask = SingleBlockTask.getTaskForSoldier(soldierUUID);
                if (activeTask != null && !activeTask.isCompleted()) {
                    allComplete = false;
                    // Stuck check for queued soldiers
                    EntitySoldierBase qSoldier = findSoldier(world, soldierUUID);
                    if (qSoldier != null) checkStuckAndAbandon(qSoldier, soldierUUID, world);
                }
                continue;
            }

            allComplete = false;

            // Find soldier entity first
            EntitySoldierBase soldier = findSoldier(world, soldierUUID);
            if (soldier == null) {
                continue;
            }

            // Check if soldier already has an active task (queue is running)
            SingleBlockTask currentTask = SingleBlockTask.getTaskForSoldier(soldierUUID);
            if (currentTask != null && !currentTask.isCompleted()) {
                checkStuckAndAbandon(soldier, soldierUUID, world);
                continue;
            }

            // Queue all remaining valid logs into a single task, starting from currentIndex
            BlockPos firstLog = null;
            SingleBlockTask queuedTask = null;

            for (int i = currentIndex; i < assignedLogs.size(); i++) {
                BlockPos logPos = assignedLogs.get(i);

                if (!(world.getBlockState(logPos).getBlock() instanceof BlockLog)) {
                    continue; // Already broken, skip
                }

                if (firstLog == null) {
                    // First valid log — becomes the primary task position
                    firstLog = logPos;
                    queuedTask = new SingleBlockTask(
                        logPos,
                        null, // validateBlock handles type check for TASK_TYPE_TREE
                        Blocks.AIR,
                        false, 0, 0,
                        Clan.RESOURCE_WOOD, 4,
                        SingleBlockTask.TASK_TYPE_TREE
                    );
                } else {
                    // Remaining logs queued inside the task
                    queuedTask.queueBlock(logPos);
                }
            }

            if (queuedTask != null) {
                SingleBlockTask.assignTask(soldierUUID, queuedTask);
                soldierProgress.put(soldierUUID, assignedLogs.size()); // All logs handed to queue
                soldierStuckTimer.put(soldierUUID, 0);
                soldierLastPosition.put(soldierUUID, soldier.getPosition());
                IntelligentMobsMod.logger.info(
                    "Soldier " + soldier.getSoldierID() + " assigned all remaining logs as queue (" +
                    (assignedLogs.size() - currentIndex) + " blocks starting at " + firstLog + ")"
                );
            } else {
                // All remaining logs already broken or forgotten — soldier has nothing left to do
                soldierProgress.put(soldierUUID, assignedLogs.size());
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
                // Stuck for 12 seconds but not above tree, skip to next log
                IntelligentMobsMod.logger.info(
                    "Soldier " + soldier.getSoldierID() + " stuck for 12 seconds, skipping to next log"
                );

                SingleBlockTask.removeTask(soldierUUID);
                soldierProgress.put(soldierUUID, currentIndex + 1);
                soldierStuckTimer.put(soldierUUID, 0);
            }
        }
    }

    // updateOrder runs every 20 ticks; threshold of 3 = 60 ticks = 3 seconds
    private static final int STUCK_CALL_THRESHOLD = 3;

    private void checkStuckAndAbandon(EntitySoldierBase soldier, UUID soldierUUID, World world) {
        BlockPos pos = soldier.getPosition();
        BlockPos last = soldierLastPosition.get(soldierUUID);

        // Actively breaking a block is not stuck — reset timer and update position
        if (soldier.isBreakingBlock()) {
            soldierStuckTimer.put(soldierUUID, 0);
            soldierLastPosition.put(soldierUUID, pos);
            return;
        }

        if (last != null && pos.equals(last)) {
            int count = soldierStuckTimer.getOrDefault(soldierUUID, 0) + 1;
            soldierStuckTimer.put(soldierUUID, count);
            if (count >= STUCK_CALL_THRESHOLD) {
                SingleBlockTask.removeTask(soldierUUID);
                soldierStuckTimer.put(soldierUUID, 0);

                // Find the nearest assigned log to identify which tree to abandon
                List<BlockPos> logs = soldierAssignments.get(soldierUUID);
                BlockPos nearestLog = null;
                double nearestDist = Double.MAX_VALUE;
                if (logs != null) {
                    for (BlockPos log : logs) {
                        double d = soldier.getDistanceSq(log.getX(), log.getY(), log.getZ());
                        if (d < nearestDist) {
                            nearestDist = d;
                            nearestLog = log;
                        }
                    }
                }

                // Remove the whole connected tree from all assignments so no soldier retries it
                if (nearestLog != null) {
                    removeTreeFromAllAssignments(nearestLog, world);
                }

                // Reset progress to 0 so updateOrder re-queues any remaining (non-abandoned) logs
                soldierProgress.put(soldierUUID, 0);

                String msg = TextFormatting.YELLOW + "[" + soldier.getName() + "] I give up on this tree!";
                for (EntityPlayer player : world.playerEntities) {
                    player.sendMessage(new TextComponentString(msg));
                }
                IntelligentMobsMod.logger.info("Soldier " + soldier.getSoldierID() + " stuck 3s, abandoning tree near " + nearestLog);
            }
        } else {
            soldierStuckTimer.put(soldierUUID, 0);
            soldierLastPosition.put(soldierUUID, pos);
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
        logToTreeIndex.clear();
        assignedSoldiers.clear();
        completed = true;
        IntelligentMobsMod.logger.info("GetWoodOrder cancelled for " + clan.getClanName());
    }

    // Helper methods

    private EntityLeaderBase findLeader(World world) {
        UUID leaderUUID = clan.getLeaderUUID();
        for (Entity entity : world.loadedEntityList) {
            if (entity instanceof EntityLeaderBase && entity.getUniqueID().equals(leaderUUID)) {
                return (EntityLeaderBase) entity;
            }
        }
        return null;
    }

    private EntitySoldierBase findSoldier(World world, UUID soldierUUID) {
        for (Entity entity : world.loadedEntityList) {
            if (entity instanceof EntitySoldierBase && entity.getUniqueID().equals(soldierUUID)) {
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
        Set<BlockPos> logSet = new HashSet<>(logs);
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
                    if (!processed.contains(adjacent) && logSet.contains(adjacent)) {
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

    /**
     * Get all 26 touching positions (cardinal + diagonal) for tree detection
     */
    private List<BlockPos> getAdjacentPositions(BlockPos pos) {
        List<BlockPos> adjacent = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    adjacent.add(pos.add(dx, dy, dz));
                }
            }
        }
        return adjacent;
    }

    /**
     * BFS from a failed log to find all connected logs, then remove them
     * from every soldier's assignment list. Adjusts progress indices so
     * soldiers don't skip over their next valid log.
     */
    private int removeTreeFromAllAssignments(BlockPos failedPos, World world) {
        // Use the pre-built index to find all logs that originally belonged to this tree.
        // This works even when some logs have already been broken (no longer BlockLog in world),
        // which would break a live world-BFS and leave upper logs stranded in assignments.
        Integer treeIdx = logToTreeIndex.get(failedPos);
        Set<BlockPos> treeLogPositions = new HashSet<>();
        if (treeIdx != null) {
            for (Map.Entry<BlockPos, Integer> entry : logToTreeIndex.entrySet()) {
                if (entry.getValue().equals(treeIdx)) {
                    treeLogPositions.add(entry.getKey());
                }
            }
        } else {
            // Fallback for any log not in the index (shouldn't happen in normal flow)
            treeLogPositions.add(failedPos);
        }

        int totalRemoved = 0;

        // Remove these positions from every soldier's assignment list
        for (Map.Entry<UUID, List<BlockPos>> entry : soldierAssignments.entrySet()) {
            UUID sid = entry.getKey();
            List<BlockPos> logs = entry.getValue();
            int progress = soldierProgress.getOrDefault(sid, 0);

            // Count how many removed logs are before the current progress index
            int removedBeforeProgress = 0;
            Iterator<BlockPos> it = logs.iterator();
            int idx = 0;
            while (it.hasNext()) {
                BlockPos pos = it.next();
                if (treeLogPositions.contains(pos)) {
                    if (idx < progress) {
                        removedBeforeProgress++;
                    }
                    it.remove();
                    totalRemoved++;
                }
                idx++;
            }

            // Adjust progress index to account for removed entries before it
            soldierProgress.put(sid, progress - removedBeforeProgress);
        }

        return totalRemoved;
    }

    private List<EntitySoldierBase> getAvailableSoldiers(World world) {
        Set<UUID> soldierUUIDs = new HashSet<>(clan.getSoldiers());
        List<EntitySoldierBase> soldiers = new ArrayList<>();
        for (Entity entity : world.loadedEntityList) {
            if (entity instanceof EntitySoldierBase && soldierUUIDs.contains(entity.getUniqueID())) {
                soldiers.add((EntitySoldierBase) entity);
            }
        }
        return soldiers;
    }

    private void assignSoldiersToTrees(List<EntitySoldierBase> soldiers, List<List<BlockPos>> trees) {
        // Build one log list per soldier via round-robin tree distribution
        List<List<BlockPos>> soldierLogs = new ArrayList<>();
        for (int i = 0; i < soldiers.size(); i++) soldierLogs.add(new ArrayList<>());

        for (int i = 0; i < trees.size(); i++) {
            // trees are already sorted bottom-up from groupLogsIntoTrees
            soldierLogs.get(i % soldiers.size()).addAll(trees.get(i));
        }

        // Record tree identity for every log — used by stuck detection to remove whole trees
        for (int treeIdx = 0; treeIdx < trees.size(); treeIdx++) {
            for (BlockPos log : trees.get(treeIdx)) {
                logToTreeIndex.put(log, treeIdx);
            }
        }

        for (int i = 0; i < soldiers.size(); i++) {
            List<BlockPos> logs = soldierLogs.get(i);
            if (logs.isEmpty()) continue;
            EntitySoldierBase soldier = soldiers.get(i);
            soldierAssignments.put(soldier.getUniqueID(), logs);
            soldierProgress.put(soldier.getUniqueID(), 0);
            assignedSoldiers.add(soldier.getUniqueID());
            IntelligentMobsMod.logger.info(
                "  Soldier " + soldier.getSoldierID() + " assigned " + logs.size() + " logs"
            );
        }

        IntelligentMobsMod.logger.info("GetWoodOrder: Assignment complete - " + soldierAssignments.size() + " soldiers assigned");
    }

}
