package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.block.Block;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.*;

/**
 * EntityAIGatherWood
 *
 * A single-soldier wood gathering task. The logic flows through five stages
 * each time the task runs:
 *
 *   STAGE 1 — SCAN   : Find all log blocks in range
 *   STAGE 2 — GROUP  : Connect face-touching logs into individual trees
 *   STAGE 3 — CLUSTER: Group nearby trees into groves; assign this soldier
 *                       to the nearest unoccupied grove so soldiers spread out
 *   STAGE 4 — ASSIGN : Pick the lowest reachable log inside the chosen grove
 *   STAGE 5 — CHOP   : Walk to that log and break it
 *
 * Edit each stage independently — they are clearly separated below.
 */
public class EntityAIGatherWood extends EntityAIBase {

    // =========================================================================
    // CONFIGURATION — edit these to tune behaviour
    // =========================================================================

    /** How far (in blocks) to search for logs. */
    private static final int SEARCH_RADIUS = 16;

    /** Ticks spent breaking one log (20 ticks = 1 second). */
    private static final int BREAK_TIME = 60;

    /**
     * Two trees whose base logs are within this many blocks of each other
     * are grouped into the same grove (work zone) in Stage 3.
     * Increase to merge more trees together; decrease to keep groves smaller.
     */
    private static final int GROVE_RADIUS = 12;


    // =========================================================================
    // STATE
    // =========================================================================

    private final EntitySoldierBase entity;
    private final World world;

    /** The specific log block this soldier is currently walking to / breaking. */
    private BlockPos targetLog;
    private int breakingProgress;

    /**
     * Computed once when the gather task is first initiated (stages 1–3).
     * Outer list = groves; middle list = trees within the grove;
     * inner list = logs within the tree, sorted bottom-up.
     * Never cleared — the assignment stage skips logs that are now air.
     */
    private List<List<List<BlockPos>>> cachedGroves = null;

    /**
     * The specific tree this soldier is committed to working right now.
     * Logs are consumed bottom-up from this list. Only replaced when the
     * tree is fully exhausted (all logs mined or failed).
     */
    private List<BlockPos> assignedTree = null;

    // Remembered across task restarts so failed logs are not retried immediately.
    private static final Map<UUID, Set<BlockPos>> failedLogsBySoldier = new HashMap<>();
    private static final Map<UUID, BlockPos>      currentTargetLogs   = new HashMap<>();

    // Stuck detection
    private static final int STUCK_THRESHOLD = 120; // 6 seconds
    private int       stuckTicks       = 0;
    private BlockPos  lastCheckedPos   = null;
    private int       lastBreakProgress = -1;


    // =========================================================================
    // CONSTRUCTOR
    // =========================================================================

    public EntityAIGatherWood(EntitySoldierBase entity) {
        this.entity = entity;
        this.world  = entity.world;
        this.setMutexBits(3); // locks movement + looking while active
    }


    // =========================================================================
    // STUCK-DETECTION HOOKS  (called externally by StuckProtocol)
    // =========================================================================

    public static void markLogAsFailed(UUID soldierUUID, BlockPos logPos) {
        failedLogsBySoldier.computeIfAbsent(soldierUUID, k -> new HashSet<>()).add(logPos);
    }

    public static void abandonCurrentTree(UUID soldierUUID) {
        BlockPos current = currentTargetLogs.get(soldierUUID);
        if (current != null) {
            markLogAsFailed(soldierUUID, current);
            currentTargetLogs.remove(soldierUUID);
        }
    }


    // =========================================================================
    // AI LIFECYCLE  (Minecraft hooks — orchestrates the four stages)
    // =========================================================================

    @Override
    public boolean shouldExecute() {
        if (entity.getClan() == null) return false;

        // Run all four stages to find a target log
        targetLog = findTargetLog();
        if (targetLog != null) {
            currentTargetLogs.put(entity.getUniqueID(), targetLog);
        }
        return targetLog != null;
    }

    @Override
    public void startExecuting() {
        breakingProgress = 0;
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (targetLog == null) return false;

        // Stop if the log disappeared (broken by someone else, etc.)
        Block blockAtTarget = world.getBlockState(targetLog).getBlock();
        if (blockAtTarget != Blocks.LOG && blockAtTarget != Blocks.LOG2) return false;

        // If stuck detection marked this log as failed, try to find another
        Set<BlockPos> failed = failedLogsBySoldier.get(entity.getUniqueID());
        if (failed != null && failed.contains(targetLog)) {
            targetLog = findTargetLog();
            if (targetLog != null) {
                breakingProgress = 0;
                currentTargetLogs.put(entity.getUniqueID(), targetLog);
                return true;
            }
            currentTargetLogs.remove(entity.getUniqueID());
            return false;
        }

        return true;
    }

    @Override
    public void updateTask() {
        if (targetLog == null) return;

        // --- Stuck detection ---
        BlockPos curPos = entity.getPosition();
        if (curPos.equals(lastCheckedPos) && breakingProgress == lastBreakProgress) {
            stuckTicks++;
            if (stuckTicks >= STUCK_THRESHOLD) {
                abandonCurrentTreeWithAnnounce();
                return;
            }
        } else {
            stuckTicks = 0;
        }
        lastCheckedPos    = curPos;
        lastBreakProgress = breakingProgress;

        // Always look at the target log while working
        entity.getLookHelper().setLookPosition(
            targetLog.getX() + 0.5,
            targetLog.getY() + 0.5,
            targetLog.getZ() + 0.5,
            10.0F,
            (float) entity.getVerticalFaceSpeed()
        );

        chopLog();
    }

    private void abandonCurrentTreeWithAnnounce() {
        if (assignedTree != null) {
            for (BlockPos log : assignedTree) {
                markLogAsFailed(entity.getUniqueID(), log);
            }
            assignedTree = null;
        }

        String msg = TextFormatting.YELLOW + "[" + entity.getName() + "] I give up on this tree!";
        for (EntityPlayer player : world.playerEntities) {
            player.sendMessage(new TextComponentString(msg));
        }

        stuckTicks = 0;
        targetLog = null;
        currentTargetLogs.remove(entity.getUniqueID());
        entity.getNavigator().clearPath();
    }

    @Override
    public void resetTask() {
        targetLog         = null;
        breakingProgress  = 0;
        stuckTicks        = 0;
        lastCheckedPos    = null;
        lastBreakProgress = -1;
        entity.getNavigator().clearPath();
        currentTargetLogs.remove(entity.getUniqueID());

        // Periodically forget failed logs so remote trees can be retried
        Set<BlockPos> failed = failedLogsBySoldier.get(entity.getUniqueID());
        if (failed != null && failed.size() > 20) {
            failed.clear();
        }
    }


    // =========================================================================
    // STAGE 1 — SCAN: find every log block in range
    // =========================================================================

    /**
     * Returns every log position within SEARCH_RADIUS.
     * No filtering here — the cache should be a complete world snapshot.
     * Failed/mined logs are filtered later in pickBestLog (Stage 4).
     */
    private List<BlockPos> scanForLogs() {
        BlockPos center = entity.getPosition();
        List<BlockPos> logs = new ArrayList<>();

        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int y = -4; y <= 4; y++) {
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    BlockPos pos   = center.add(x, y, z);
                    Block    block = world.getBlockState(pos).getBlock();

                    if (block == Blocks.LOG || block == Blocks.LOG2) {
                        logs.add(pos);
                    }
                }
            }
        }

        return logs;
    }


    // =========================================================================
    // STAGE 2 — GROUP: connect face-touching logs into individual trees
    //
    // Two log blocks belong to the same tree only if they share a face
    // (directly touching — no diagonals). BFS spreads outward through the
    // face-neighbour graph. Logs in each tree are sorted bottom-up so we
    // always chop from the ground up.
    // =========================================================================

    /**
     * Groups a flat list of logs into trees by face-adjacency.
     * Returns a list of trees; each tree is a list of logs sorted bottom-up.
     */
    private static List<List<BlockPos>> groupLogsIntoTrees(List<BlockPos> allLogs) {
        Set<BlockPos> logSet  = new HashSet<>(allLogs); // O(1) lookup
        Set<BlockPos> visited = new HashSet<>();
        List<List<BlockPos>> trees = new ArrayList<>();

        for (BlockPos start : allLogs) {
            if (visited.contains(start)) continue;

            // BFS through face-adjacent log blocks
            List<BlockPos> tree = new ArrayList<>();
            Queue<BlockPos> queue = new LinkedList<>();
            queue.add(start);
            visited.add(start);

            while (!queue.isEmpty()) {
                BlockPos current = queue.poll();
                tree.add(current);

                // Check all 6 face neighbours
                for (BlockPos neighbour : faceNeighbours(current)) {
                    if (!visited.contains(neighbour) && logSet.contains(neighbour)) {
                        visited.add(neighbour);
                        queue.add(neighbour);
                    }
                }
            }

            // Sort logs bottom-up so we always chop the lowest reachable log first
            tree.sort(Comparator.comparingInt(BlockPos::getY));
            trees.add(tree);
        }

        return trees;
    }

    /** Returns the 6 face-adjacent positions of a block (up/down/N/S/E/W). */
    private static BlockPos[] faceNeighbours(BlockPos pos) {
        return new BlockPos[] {
            pos.up(), pos.down(),
            pos.north(), pos.south(),
            pos.east(), pos.west()
        };
    }


    // =========================================================================
    // STAGE 3 — CLUSTER: group trees into groves and assign this soldier
    //
    // Two trees belong to the same grove if their base logs are within
    // GROVE_RADIUS blocks of each other (BFS on the tree graph).
    //
    // Assignment: sort groves by distance to this soldier and pick the
    // nearest one that no other soldier is currently working in. This
    // spreads soldiers across the forest with minimal walking. If every
    // grove is already occupied, fall back to the nearest one.
    // =========================================================================

    /**
     * Groups trees into groves (clusters of nearby trees).
     * Each grove is a list of trees; each tree is a list of logs.
     */
    private List<List<List<BlockPos>>> groupTreesIntoGroves(List<List<BlockPos>> trees) {
        Set<Integer>            visited = new HashSet<>();
        List<List<List<BlockPos>>> groves  = new ArrayList<>();

        for (int i = 0; i < trees.size(); i++) {
            if (visited.contains(i)) continue;

            List<List<BlockPos>> grove = new ArrayList<>();
            Queue<Integer>       queue = new LinkedList<>();
            queue.add(i);
            visited.add(i);

            while (!queue.isEmpty()) {
                int cur = queue.poll();
                grove.add(trees.get(cur));
                BlockPos baseA = trees.get(cur).get(0); // base log of this tree

                for (int j = 0; j < trees.size(); j++) {
                    if (!visited.contains(j)) {
                        BlockPos baseB = trees.get(j).get(0);
                        if (baseA.distanceSq(baseB) <= (double) GROVE_RADIUS * GROVE_RADIUS) {
                            visited.add(j);
                            queue.add(j);
                        }
                    }
                }
            }

            groves.add(grove);
        }

        return groves;
    }

    /**
     * Picks the grove this soldier should work in.
     * Nearest unoccupied grove wins; falls back to nearest if all are taken.
     * A grove is "occupied" when another soldier's current target log is
     * inside one of its trees.
     */
    private List<List<BlockPos>> pickGrove(List<List<List<BlockPos>>> groves) {
        BlockPos soldierPos = entity.getPosition();

        // Collect all log positions currently targeted by OTHER soldiers
        Set<BlockPos> otherTargets = new HashSet<>(currentTargetLogs.values());
        otherTargets.remove(currentTargetLogs.get(entity.getUniqueID())); // exclude self

        // Sort groves by distance to the nearest tree base within each grove
        groves.sort((gA, gB) -> {
            double dA = groveDistance(soldierPos, gA);
            double dB = groveDistance(soldierPos, gB);
            return Double.compare(dA, dB);
        });

        // First pass: prefer groves no other soldier is already working
        for (List<List<BlockPos>> grove : groves) {
            if (!isGroveOccupied(grove, otherTargets) && groveHasLogs(grove)) {
                return grove;
            }
        }

        // Fallback: nearest grove with any remaining logs
        for (List<List<BlockPos>> grove : groves) {
            if (groveHasLogs(grove)) return grove;
        }

        return null; // nothing left anywhere
    }

    /** Distance² from soldierPos to the nearest tree base in a grove. */
    private double groveDistance(BlockPos soldierPos, List<List<BlockPos>> grove) {
        double best = Double.MAX_VALUE;
        for (List<BlockPos> tree : grove) {
            double d = soldierPos.distanceSq(tree.get(0));
            if (d < best) best = d;
        }
        return best;
    }

    /** True if any of the other soldiers' target logs fall inside this grove. */
    private boolean isGroveOccupied(List<List<BlockPos>> grove, Set<BlockPos> otherTargets) {
        for (List<BlockPos> tree : grove) {
            for (BlockPos log : tree) {
                if (otherTargets.contains(log)) return true;
            }
        }
        return false;
    }

    /** True if the grove still contains at least one standing log block. */
    private boolean groveHasLogs(List<List<BlockPos>> grove) {
        for (List<BlockPos> tree : grove) {
            for (BlockPos log : tree) {
                Block b = world.getBlockState(log).getBlock();
                if (b == Blocks.LOG || b == Blocks.LOG2) return true;
            }
        }
        return false;
    }


    // =========================================================================
    // STAGE 4 — ASSIGN: commit to one tree, then pick its lowest available log
    //
    // A soldier is assigned to exactly one tree at a time (assignedTree).
    // Logs are consumed bottom-up (trees are pre-sorted by Y in Stage 2).
    // Only when every log in assignedTree is gone does the soldier move on.
    // =========================================================================

    /**
     * From the given grove, picks the nearest tree that still has logs.
     * Returns null if the grove is fully exhausted.
     */
    private List<BlockPos> pickTreeFromGrove(List<List<BlockPos>> grove) {
        BlockPos      soldierPos = entity.getPosition();
        Set<BlockPos> failed     = failedLogsBySoldier.getOrDefault(entity.getUniqueID(), Collections.emptySet());

        // Sort trees by distance to their base — closest first
        List<List<BlockPos>> sorted = new ArrayList<>(grove);
        sorted.sort((a, b) -> Double.compare(
            soldierPos.distanceSq(a.get(0)),
            soldierPos.distanceSq(b.get(0))));

        for (List<BlockPos> tree : sorted) {
            if (treeHasLogs(tree, failed)) return tree;
        }
        return null;
    }

    /**
     * Picks the next log to chop from the committed tree.
     * Iterates bottom-up (list is pre-sorted by Y), skipping already-broken
     * or failed logs. Returns null when the tree is fully exhausted.
     */
    private BlockPos pickNextLogFromTree(List<BlockPos> tree) {
        Set<BlockPos> failed = failedLogsBySoldier.getOrDefault(entity.getUniqueID(), Collections.emptySet());

        for (BlockPos log : tree) { // bottom-up order guaranteed by Stage 2 sort
            Block block = world.getBlockState(log).getBlock();
            if (block != Blocks.LOG && block != Blocks.LOG2) continue;
            if (failed.contains(log)) continue;
            if (entity.getNavigator().getPathToPos(log) != null) return log;
        }
        return null; // tree exhausted
    }

    /** True if the tree still has at least one standing, non-failed log. */
    private boolean treeHasLogs(List<BlockPos> tree, Set<BlockPos> failed) {
        for (BlockPos log : tree) {
            Block b = world.getBlockState(log).getBlock();
            if ((b == Blocks.LOG || b == Blocks.LOG2) && !failed.contains(log)) return true;
        }
        return false;
    }


    // =========================================================================
    // STAGE 5 — CHOP: walk to targetLog and break it
    // =========================================================================

    /**
     * Called every tick while the task is active.
     * Moves the soldier toward the log if far away, or breaks it if close.
     */
    private void chopLog() {
        double distanceSq = entity.getDistanceSq(targetLog);

        if (distanceSq > 4.0D) {
            // --- Too far: navigate toward the log ---
            entity.getNavigator().tryMoveToXYZ(
                targetLog.getX() + 0.5,
                targetLog.getY(),
                targetLog.getZ() + 0.5,
                1.0D
            );
            breakingProgress = 0; // reset progress if we had to move

        } else {
            // --- Close enough: stand still and swing ---
            entity.getNavigator().clearPath();
            breakingProgress++;

            // Crack animation every 10 ticks
            if (breakingProgress % 10 == 0) {
                world.playEvent(2001, targetLog, Block.getStateId(world.getBlockState(targetLog)));
            }

            // Done breaking — harvest and end task
            if (breakingProgress >= BREAK_TIME) {
                harvestLog(targetLog);
                resetTask();
            }
        }
    }

    /**
     * Remove the log from the world and credit the clan with its resources.
     */
    private void harvestLog(BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        Block       block = state.getBlock();

        // Give the clan the item drop and wood resource count
        Clan clan = entity.getClan();
        if (clan != null) {
            clan.addItem(new ItemStack(block, 1, block.damageDropped(state)));
            clan.addResource(Clan.RESOURCE_WOOD, 2); // 2 wood per log — edit here
        }

        // Mark as mined so pickBestLog skips it on future calls
        markLogAsFailed(entity.getUniqueID(), pos);

        world.setBlockToAir(pos);
        world.playEvent(2001, pos, Block.getStateId(state)); // break sound + particles
    }


    // =========================================================================
    // DEBUG — visualize tree grouping with stained glass
    //
    // Called by /debug marktrees. Each tree gets a unique cycling color.
    // All logs in the same tree → same color of stained glass.
    // =========================================================================

    /**
     * Scans for logs within SEARCH_RADIUS of {@code center}, groups them into
     * trees (stages 1–2), and replaces each tree's logs with a uniquely colored
     * stained glass block so you can visually verify the grouping.
     * Called directly by CommandDebug — no entity or AI task required.
     *
     * @return number of trees found and marked
     */
    public static int debugMarkTrees(World world, BlockPos center) {
        // Stage 1: scan
        List<BlockPos> allLogs = new ArrayList<>();
        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int y = -4; y <= 4; y++) {
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    BlockPos pos   = center.add(x, y, z);
                    Block    block = world.getBlockState(pos).getBlock();
                    if (block == Blocks.LOG || block == Blocks.LOG2) allLogs.add(pos);
                }
            }
        }
        if (allLogs.isEmpty()) return 0;

        // Stage 2: group
        List<List<BlockPos>> trees = groupLogsIntoTrees(allLogs);
        EnumDyeColor[]       colors = EnumDyeColor.values(); // 16 colors

        for (int i = 0; i < trees.size(); i++) {
            IBlockState glass = Blocks.STAINED_GLASS.getDefaultState()
                .withProperty(BlockStainedGlass.COLOR, colors[i % colors.length]);

            for (BlockPos log : trees.get(i)) {
                Block b = world.getBlockState(log).getBlock();
                if (b == Blocks.LOG || b == Blocks.LOG2) {
                    world.setBlockState(log, glass, 3);
                }
            }
        }
        return trees.size();
    }


    // =========================================================================
    // PIPELINE — ties the four stages together
    // =========================================================================

    /**
     * Runs stages 1–3 once (cached). Stage 4 commits this soldier to a single
     * tree and returns the next log bottom-up. The tree is only abandoned when
     * every one of its logs has been mined or marked failed.
     */
    private BlockPos findTargetLog() {
        // Stages 1–3: run only once per gather session
        if (cachedGroves == null) {
            List<BlockPos> allLogs = scanForLogs();
            if (allLogs.isEmpty()) return null;

            List<List<BlockPos>> trees = groupLogsIntoTrees(allLogs);
            if (trees.isEmpty()) return null;

            cachedGroves = groupTreesIntoGroves(trees);
            if (cachedGroves.isEmpty()) return null;
        }

        // Stage 4a: if already committed to a tree, continue it before doing anything else
        if (assignedTree != null) {
            BlockPos next = pickNextLogFromTree(assignedTree);
            if (next != null) return next;
            // Tree exhausted — fall through to pick a new one
            assignedTree = null;
        }

        // Stage 4b: pick a grove, then commit to the nearest tree inside it
        List<List<BlockPos>> grove = pickGrove(cachedGroves);
        if (grove == null) return null;

        assignedTree = pickTreeFromGrove(grove);
        if (assignedTree == null) return null;

        return pickNextLogFromTree(assignedTree);
    }
}
