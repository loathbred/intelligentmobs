package com.yourname.intelligentmobs.task;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.block.BlockNavSolidGlass;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraft.block.Block;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.*;

/**
 * Pre-planned shaft digging project.
 *
 * Architecture: SCAN → MARK → DISTRIBUTE
 *
 * SCAN:  Compute the complete list of shaft columns to dig (geometry only).
 *        Normal steps: N columns side-by-side (1 per soldier).
 *        Turn steps:   N×N square (provides a proper staircase landing).
 *        A column starting directly above a hole/liquid is skipped.
 *
 * MARK:  Pre-scan the 6 faces of every planned shaft block for ores and gravel.
 *        Ore positions are stored per "exposing" shaft block so they are queued
 *        for the responsible soldier the moment that shaft block is broken.
 *
 * DISTRIBUTE: Round-robin columns to soldiers; each soldier gets a Deque<BlockPos>.
 *        Ores discovered at runtime (not pre-scanned) go into a separate per-soldier
 *        dynamic queue and are drained first.
 */
public class ShaftProject {

    private static final Map<UUID, ShaftProject> activeProjects = new HashMap<>();

    /** Steps before turning 90° clockwise. */
    private static final int TURN_INTERVAL = 10;

    private final UUID projectId;
    private final World world;
    private final Clan clan;
    private final BlockPos startPos;
    private final EnumFacing direction;
    private final int targetDepth;
    private final List<UUID> soldierUUIDs;

    // Pre-planned block queues per soldier (polled as blocks are broken)
    private final Map<UUID, Deque<BlockPos>> soldierQueues = new LinkedHashMap<>();

    // Dynamic ore/gravel discovered at runtime (drained before the pre-planned queue)
    private final Map<UUID, Deque<BlockPos>> dynamicOres = new LinkedHashMap<>();

    // All planned shaft positions (used to avoid ore-scanning back into shaft blocks)
    private final Set<BlockPos> plannedPositions = new HashSet<>();

    // Bottom block of each column — triggers hole-detection check in onBlockBroken
    private final Set<BlockPos> columnBases = new HashSet<>();

    // shaft block → list of pre-scanned adjacent ores/gravel to push when that block is broken
    private final Map<BlockPos, List<BlockPos>> shaftToOres = new HashMap<>();

    // All ores already queued (pre-scanned + dynamic), prevents double-queuing
    private final Set<BlockPos> queuedOres = new HashSet<>();

    // Ores below the shaft floor — need cobblestone backfill after mining
    private final Set<BlockPos> floorFillPositions = new HashSet<>();

    // Breadcrumb waypoint collection — one BlockPos per turn room, ordered top→bottom.
    // All waypoints for this project form a single named collection; call clearWaypoints()
    // to discard them all at once (e.g. when cancelling mid-shaft).
    private final List<BlockPos> waypoints = new ArrayList<>();

    private boolean isActive;

    // Whether the entrance has been sealed with nav-glass blocks
    private boolean entranceSealed = false;

    // For single-soldier projects: counts down (in tickCheck calls) after the soldier
    // is first detected outside. Cancels the project when it reaches zero.
    // -1 = not counting.
    private int abandonChecksRemaining = -1;

    // Y level of the first block actually broken — set on first onBlockBroken call
    private int firstBreakY = -1;

    // Resource tracking
    private int stoneCount;
    private final Map<String, Integer> oreCount = new HashMap<>();

    // =========================================================================
    // Constructor
    // =========================================================================

    public ShaftProject(World world, Clan clan, BlockPos startPos, EnumFacing direction,
                        int targetDepth, List<UUID> soldierUUIDs) {
        this.projectId    = UUID.randomUUID();
        this.world        = world;
        this.clan         = clan;
        this.startPos     = startPos;
        this.direction    = direction;
        this.targetDepth  = targetDepth;
        this.soldierUUIDs = new ArrayList<>(soldierUUIDs);
        this.isActive     = true;

        for (UUID uuid : this.soldierUUIDs) {
            soldierQueues.put(uuid, new ArrayDeque<>());
            dynamicOres.put(uuid, new ArrayDeque<>());
        }

        buildAndDistributePlan();

        activeProjects.put(projectId, this);
        IntelligentMobsMod.logger.info("Shaft project created: " + soldierUUIDs.size() +
            " soldiers, depth " + targetDepth + ", " + plannedPositions.size() + " blocks planned");
    }

    // =========================================================================
    // PLAN BUILDING  (SCAN → MARK → DISTRIBUTE)
    // =========================================================================

    private void buildAndDistributePlan() {
        int n = soldierUUIDs.size();

        // --- SCAN ---
        List<List<BlockPos>> allColumns = scanShaftColumns(world, startPos, direction, targetDepth, n);

        // Collect metadata used at runtime
        for (List<BlockPos> col : allColumns) {
            plannedPositions.addAll(col);
            if (!col.isEmpty()) {
                // Always use the lowest-Y block regardless of list order (room cols are reversed)
                col.stream().min(Comparator.comparingInt(BlockPos::getY)).ifPresent(columnBases::add);
            }
        }

        // Collect breadcrumb waypoints — shaft entrance first, then one per turn room, top→bottom
        waypoints.add(startPos); // Mine entrance — needed for surface→shaft navigation
        int n2 = soldierUUIDs.size();
        for (int step = 0; step < targetDepth; step++) {
            if (step > 0 && step % TURN_INTERVAL == 0) {
                waypoints.add(calculateStepPosition(startPos, direction, step, n2));
            }
        }

        // Seed queuedOres with any ore blocks that fall inside the shaft path so the
        // vein BFS never traverses through or counts them — they will be mined as shaft blocks.
        for (BlockPos shaftPos : plannedPositions) {
            IBlockState state = world.getBlockState(shaftPos);
            if (isOreBlock(state.getBlock())) {
                queuedOres.add(shaftPos);
            }
        }

        // --- MARK: pre-scan adjacent ores for each planned block ---
        for (int colIdx = 0; colIdx < allColumns.size(); colIdx++) {
            for (BlockPos shaftPos : allColumns.get(colIdx)) {
                for (EnumFacing face : EnumFacing.values()) {
                    BlockPos adj = shaftPos.offset(face);
                    if (plannedPositions.contains(adj)) continue;
                    if (queuedOres.contains(adj)) continue;

                    IBlockState adjState = world.getBlockState(adj);
                    Block adjBlock = adjState.getBlock();

                    if (isOreBlock(adjBlock)) {
                        queuedOres.add(adj);
                        shaftToOres.computeIfAbsent(shaftPos, k -> new ArrayList<>()).add(adj);
                        if (face == EnumFacing.DOWN) {
                            floorFillPositions.add(adj);
                        }
                    }
                }
            }
        }

        // --- DISTRIBUTE: round-robin columns to soldiers ---
        for (int colIdx = 0; colIdx < allColumns.size(); colIdx++) {
            UUID soldierUUID = soldierUUIDs.get(colIdx % n);
            soldierQueues.get(soldierUUID).addAll(allColumns.get(colIdx));
        }

        IntelligentMobsMod.logger.info("Shaft plan: " + allColumns.size() + " columns, " +
            plannedPositions.size() + " blocks, " + queuedOres.size() + " pre-scanned ores");
    }

    /**
     * Compute all shaft columns for the given parameters.
     * Static so it can also be called by the debug command without constructing a project.
     *
     * @return ordered list of columns (each column: up to 4 blocks, stored top → bottom)
     */
    // =========================================================================
    // PATH SKELETON — SCAN PHASE
    // This method defines the entire geometric path of the shaft.
    // It is the single source of truth for which blocks get dug and in what order.
    // =========================================================================
    static List<List<BlockPos>> scanShaftColumns(World world, BlockPos startPos,
            EnumFacing direction, int targetDepth, int n) {
        List<List<BlockPos>> allColumns = new ArrayList<>();

        for (int step = 0; step < targetDepth; step++) {
            // PATH SKELETON: direction and base position for this step
            EnumFacing effectiveDir = getEffectiveDirection(direction, step);   // current travel direction
            BlockPos   stepBase     = calculateStepPosition(startPos, direction, step, n); // XYZ origin of this step
            EnumFacing perp         = effectiveDir.rotateY();                   // soldier-spread direction
            boolean    isTurnStep   = step > 0 && step % TURN_INTERVAL == 0;

            if (isTurnStep) {
                // PATH SKELETON — TURN: dig an N×N horizontal room instead of descending.
                // This is the corner landing between two staircase arms.
                // TODO: fix room placement so it aligns with both incoming and outgoing arms.
                EnumFacing cdDir = effectiveDir.getOpposite();
                for (int cd = n - 1; cd >= 0; cd--) {
                    for (int ci = 0; ci < n; ci++) {
                        BlockPos colBase = stepBase.offset(effectiveDir, n - 1).offset(perp, ci).offset(cdDir, cd);
                        List<BlockPos> col = buildColumn(world, colBase);
                        if (col != null) {
                            if (cd < n - 1) Collections.reverse(col); // bottom → top except first (entry) row
                            allColumns.add(col);
                        }
                    }
                }
            } else {
                // PATH SKELETON — STRAIGHT: N columns side-by-side, perpendicular to travel.
                for (int ci = 0; ci < n; ci++) {
                    BlockPos colBase = stepBase.offset(perp, ci);
                    List<BlockPos> col = buildColumn(world, colBase);
                    if (col != null) allColumns.add(col);
                }
            }
        }

        return allColumns;
    }

    /**
     * Build a single 4-block column at {@code colBase} (blocks stored top → bottom).
     * Returns {@code null} if the position below the column is air or liquid (hole / cave).
     */
    private static List<BlockPos> buildColumn(World world, BlockPos colBase) {
        BlockPos below = colBase.down();
        IBlockState belowState = world.getBlockState(below);
        if (belowState.getBlock().isAir(belowState, world, below) ||
                belowState.getMaterial().isLiquid()) {
            return null; // Hole or liquid directly below — skip
        }

        List<BlockPos> col = new ArrayList<>(4);
        for (int y = 3; y >= 0; y--) {
            col.add(colBase.up(y));
        }
        return col;
    }

    // =========================================================================
    // RUNTIME — GET NEXT BLOCK
    // =========================================================================

    /**
     * Returns the next block this soldier should dig.
     * Drains the dynamic ore queue first, then peeks the pre-planned queue.
     * Returns {@code null} when the soldier has nothing to do (waiting or done).
     *
     * <p>This method only <em>peeks</em> — it does not advance the queue.
     * Advancement happens in {@link #onBlockBroken}.
     */
    public BlockPos getNextBlock(UUID soldierUUID) {
        if (!isActive) return null;

        // 1. Drain dynamic ore queue (air blocks already broken get skipped)
        Deque<BlockPos> ores = dynamicOres.get(soldierUUID);
        if (ores != null) {
            while (!ores.isEmpty()) {
                BlockPos next = ores.peekFirst();
                IBlockState state = world.getBlockState(next);
                if (state.getBlock().isAir(state, world, next)) {
                    ores.pollFirst();
                    continue;
                }
                return next;
            }
        }

        // 2. Peek pre-planned queue (skip already-air blocks)
        Deque<BlockPos> queue = soldierQueues.get(soldierUUID);
        if (queue == null) return null;
        while (!queue.isEmpty()) {
            BlockPos next = queue.peekFirst();
            IBlockState state = world.getBlockState(next);
            if (state.getBlock().isAir(state, world, next)) {
                queue.pollFirst();
                continue;
            }
            return next;
        }

        return null; // Soldier's queue is exhausted
    }

    // =========================================================================
    // RUNTIME — ON BLOCK BROKEN
    // =========================================================================

    /**
     * Called by {@link ShaftDigTask} once a block has been successfully broken.
     * Advances the soldier's queue, triggers ore scanning, and checks completion.
     */
    public void onBlockBroken(UUID soldierUUID, BlockPos pos, Block block, IBlockState state) {
        if (!isActive) return;

        // Record the Y of the very first block broken (actual dig-start depth)
        if (firstBreakY == -1) firstBreakY = pos.getY();

        // --- Was this a dynamic ore/gravel block? ---
        Deque<BlockPos> ores = dynamicOres.get(soldierUUID);
        if (ores != null && !ores.isEmpty() && ores.peekFirst().equals(pos)) {
            ores.pollFirst();
            trackResource(block, state);
            if (floorFillPositions.remove(pos)) {
                world.setBlockState(pos, Blocks.COBBLESTONE.getDefaultState());
            }
            scanDynamicOres(soldierUUID, pos);
            checkProjectComplete();
            return;
        }

        // --- Normal pre-planned shaft block ---
        Deque<BlockPos> queue = soldierQueues.get(soldierUUID);
        if (queue != null && !queue.isEmpty() && queue.peekFirst().equals(pos)) {
            queue.pollFirst();
        }

        trackResource(block, state);

        // Safety: abort if liquid was exposed
        BlockPos liquidPos = findLiquidAdjacent(pos);
        if (liquidPos != null) {
            IBlockState liquidState = world.getBlockState(liquidPos);
            String blockName = liquidState.getBlock().getRegistryName() + " (material=" + liquidState.getMaterial() + ")";
            IntelligentMobsMod.logger.warn("Shaft liquid check: broken=" + pos + " liquid=" + liquidPos + " block=" + blockName);
            // Mark with blue glass so you can see exactly which block triggered this
            world.setBlockState(liquidPos, Blocks.STAINED_GLASS.getDefaultState()
                .withProperty(net.minecraft.block.BlockStainedGlass.COLOR, net.minecraft.item.EnumDyeColor.BLUE));
            cancel("Liquid detected (" + blockName + ") at " + liquidPos.getX() + "," + liquidPos.getY() + "," + liquidPos.getZ());
            return;
        }

        // Safety: abort if there is a hole below this column's bottom block
        if (columnBases.contains(pos)) {
            BlockPos beneath = pos.down();
            IBlockState belowState = world.getBlockState(beneath);
            if (belowState.getBlock().isAir(belowState, world, beneath) ||
                    belowState.getMaterial().isLiquid()) {
                cancel("Hole or liquid beneath shaft at " + beneath);
                return;
            }
        }

        // Push pre-scanned ores that this shaft block exposes
        List<BlockPos> adjacentOres = shaftToOres.get(pos);
        if (adjacentOres != null && ores != null) {
            for (BlockPos ore : adjacentOres) {
                IBlockState oreState = world.getBlockState(ore);
                if (!oreState.getBlock().isAir(oreState, world, ore)) {
                    ores.add(ore);
                }
            }
        }

        // Scan for any additional ores not in the pre-plan (e.g. exposed by gravity blocks)
        scanDynamicOres(soldierUUID, pos);

        checkProjectComplete();
    }

    // =========================================================================
    // ORE / GRAVEL SCANNING (runtime)
    // =========================================================================

    private void scanDynamicOres(UUID soldierUUID, BlockPos brokenPos) {
        Deque<BlockPos> ores = dynamicOres.get(soldierUUID);
        if (ores == null) return;

        // BFS: discover full connected ore/gravel vein starting from brokenPos.
        // First level (directly adjacent to brokenPos) also checks for floor-fill.
        Queue<BlockPos> frontier = new LinkedList<>();

        for (EnumFacing face : EnumFacing.values()) {
            BlockPos adj = brokenPos.offset(face);
            if (plannedPositions.contains(adj) || queuedOres.contains(adj)) continue;
            IBlockState adjState = world.getBlockState(adj);
            Block adjBlock = adjState.getBlock();
            if (isOreBlock(adjBlock)) {
                ores.add(adj);
                queuedOres.add(adj);
                frontier.add(adj);
                if (face == EnumFacing.DOWN) floorFillPositions.add(adj); // floor-fill first level only
                IntelligentMobsMod.logger.info("Shaft: dynamic " + adjBlock.getRegistryName() + " at " + adj);
            }
        }

        // Expand through connected ore blocks
        while (!frontier.isEmpty()) {
            BlockPos current = frontier.poll();
            for (EnumFacing face : EnumFacing.values()) {
                BlockPos adj = current.offset(face);
                if (plannedPositions.contains(adj) || queuedOres.contains(adj)) continue;
                IBlockState adjState = world.getBlockState(adj);
                Block adjBlock = adjState.getBlock();
                if (isOreBlock(adjBlock)) {
                    ores.add(adj);
                    queuedOres.add(adj);
                    frontier.add(adj);
                    IntelligentMobsMod.logger.info("Shaft: vein chain " + adjBlock.getRegistryName() + " at " + adj);
                }
            }
        }

        // Detect falling gravel/sand entities settling into the shaft
        detectFallingBlocks(brokenPos, ores);
    }

    private void detectFallingBlocks(BlockPos brokenPos, Deque<BlockPos> queue) {
        AxisAlignedBB box = new AxisAlignedBB(
            brokenPos.getX() - 1, brokenPos.getY(),     brokenPos.getZ() - 1,
            brokenPos.getX() + 2, brokenPos.getY() + 8, brokenPos.getZ() + 2);

        for (EntityFallingBlock entity : world.getEntitiesWithinAABB(EntityFallingBlock.class, box)) {
            Block fallingBlock = entity.getBlock().getBlock();
            if (fallingBlock != Blocks.GRAVEL && fallingBlock != Blocks.SAND) continue;
            BlockPos landPos = new BlockPos((int) entity.posX, brokenPos.getY(), (int) entity.posZ);
            if (!queuedOres.contains(landPos) && !plannedPositions.contains(landPos)) {
                queue.addFirst(landPos); // High priority — will land very soon
                queuedOres.add(landPos);
                IntelligentMobsMod.logger.info("Shaft: falling " + fallingBlock.getRegistryName() + " detected, queuing land pos " + landPos);
            }
        }
    }

    private static boolean isOreBlock(Block block) {
        return block == Blocks.COAL_ORE
            || block == Blocks.IRON_ORE
            || block == Blocks.GOLD_ORE
            || block == Blocks.DIAMOND_ORE
            || block == Blocks.EMERALD_ORE
            || block == Blocks.REDSTONE_ORE
            || block == Blocks.LIT_REDSTONE_ORE
            || block == Blocks.LAPIS_ORE
            || block == Blocks.QUARTZ_ORE;
    }

    // =========================================================================
    // RESOURCE TRACKING
    // =========================================================================

    private void trackResource(Block block, IBlockState state) {
        if (block == Blocks.STONE || block == Blocks.COBBLESTONE) {
            stoneCount++;
            if (clan != null) clan.addResource(Clan.RESOURCE_STONE, 1);
        } else if (block == Blocks.IRON_ORE) {
            oreCount.merge("iron", 1, Integer::sum);
            if (clan != null) clan.addResource(Clan.RESOURCE_IRON, 1);
        } else if (block == Blocks.GOLD_ORE) {
            oreCount.merge("gold", 1, Integer::sum);
            if (clan != null) clan.addResource(Clan.RESOURCE_GOLD, 1);
        } else if (block == Blocks.COAL_ORE) {
            oreCount.merge("coal", 1, Integer::sum);
        } else if (block == Blocks.DIAMOND_ORE) {
            oreCount.merge("diamond", 1, Integer::sum);
        } else if (block == Blocks.EMERALD_ORE) {
            oreCount.merge("emerald", 1, Integer::sum);
        } else if (block == Blocks.REDSTONE_ORE || block == Blocks.LIT_REDSTONE_ORE) {
            oreCount.merge("redstone", 1, Integer::sum);
        } else if (block == Blocks.LAPIS_ORE) {
            oreCount.merge("lapis", 1, Integer::sum);
        }
    }

    // =========================================================================
    // PATH SKELETON — GEOMETRY HELPERS
    // These two static methods together define the complete path skeleton.
    //
    //   getEffectiveDirection  — what direction is the shaft traveling at step S?
    //   calculateStepPosition  — what is the XYZ origin (colBase anchor) at step S?
    //
    // Both are called once per step inside scanShaftColumns.
    // Fixing corner alignment = fixing these two methods + the turn-room block layout above.
    // =========================================================================

    // PATH SKELETON: direction at step S (rotates 90° CW every TURN_INTERVAL steps)
    static EnumFacing getEffectiveDirection(EnumFacing initial, int step) {
        EnumFacing dir = initial;
        for (int s = 0; s < step; s++) {
            if (s > 0 && s % TURN_INTERVAL == 0) dir = dir.rotateY();
        }
        return dir;
    }

    // PATH SKELETON: XYZ origin of the colBase anchor at step S
    // Normal steps descend 1 block and advance 1 block in the travel direction.
    // Turn steps advance flat (no descent) — currently only 1 block, needs fixing for N-wide rooms.
    static BlockPos calculateStepPosition(BlockPos startPos, EnumFacing initial, int step, int n) {
        BlockPos pos = startPos;
        EnumFacing dir = initial;
        for (int s = 0; s < step; s++) {
            if (s > 0 && s % TURN_INTERVAL == 0) {
                pos = pos.add(dir.getXOffset() * (n - 1), 0, dir.getZOffset() * (n - 1)); // step n-1 forward in old dir to match room offset
                dir = dir.rotateY();
                pos = pos.add(dir.getXOffset() * n, 0, dir.getZOffset() * n); // step n forward in new dir to clear room width
            } else {
                pos = pos.add(dir.getXOffset(), -1, dir.getZOffset());
            }
        }
        return pos;
    }

    // =========================================================================
    // SAFETY CHECKS
    // =========================================================================

    /** Returns the first adjacent position with WATER/LAVA material, or null if none. */
    private BlockPos findLiquidAdjacent(BlockPos pos) {
        for (EnumFacing face : EnumFacing.values()) {
            BlockPos adj = pos.offset(face);
            IBlockState state = world.getBlockState(adj);
            if (state.getMaterial() == Material.WATER || state.getMaterial() == Material.LAVA) {
                return adj;
            }
        }
        return null;
    }

    // =========================================================================
    // COMPLETION / CANCELLATION
    // =========================================================================

    private void checkProjectComplete() {
        if (!isActive) return;
        for (UUID uuid : soldierUUIDs) {
            if (!soldierQueues.get(uuid).isEmpty() || !dynamicOres.get(uuid).isEmpty()) {
                return; // At least one soldier still has work
            }
        }
        complete();
    }

    private void complete() {
        isActive = false;

        StringBuilder log = new StringBuilder("Shaft project completed! Resources: ")
            .append(stoneCount).append(" stone");
        for (Map.Entry<String, Integer> e : oreCount.entrySet()) {
            log.append(", ").append(e.getValue()).append(" ").append(e.getKey());
        }
        IntelligentMobsMod.logger.info(log.toString());

        removeSeal();
        announceToPlayers("Shaft digging completed! Reached target depth.", TextFormatting.GREEN);
        returnSoldiersToSurface();
        activeProjects.remove(projectId);
    }

    public void cancel(String reason) {
        if (!isActive) return;
        isActive = false;

        IntelligentMobsMod.logger.info("Shaft project cancelled: " + reason);
        removeSeal();
        announceToPlayers("Shaft digging stopped: " + reason, TextFormatting.YELLOW);
        returnSoldiersToSurface();
        activeProjects.remove(projectId);
    }

    /**
     * Removes all nav-glass blocks that were placed as the entrance seal.
     * Called on project completion and cancellation so soldiers can exit freely.
     */
    private void removeSeal() {
        if (!entranceSealed) return;
        EnumFacing perp = direction.rotateY();
        int sealY = startPos.getY();
        int n = soldierUUIDs.size();
        int removed = 0;

        for (int di = 0; di < 4; di++) {
            for (int ci = 0; ci < n; ci++) {
                BlockPos sealPos = new BlockPos(startPos.getX(), sealY, startPos.getZ())
                    .offset(direction, di)
                    .offset(perp, ci);
                if (world.getBlockState(sealPos).getBlock() == BlockNavSolidGlass.INSTANCE) {
                    world.setBlockState(sealPos,
                        net.minecraft.init.Blocks.AIR.getDefaultState());
                    removed++;
                }
            }
        }

        entranceSealed = false;
        IntelligentMobsMod.logger.info("Shaft entrance seal removed (" + removed + " blocks).");
    }

    private void returnSoldiersToSurface() {
        for (UUID soldierUUID : soldierUUIDs) {
            SingleBlockTask.removeTask(soldierUUID);
            SingleBlockTask returnTask = new SingleBlockTask(
                startPos, null, null, false, 0, 0, -1, 0, SingleBlockTask.TASK_TYPE_GOTO);
            SingleBlockTask.assignTask(soldierUUID, returnTask);
        }
    }

    // =========================================================================
    // ANNOUNCEMENTS
    // =========================================================================

    private void announceToPlayers(String message, TextFormatting color) {
        String full = color + "[" + clan.getClanName() + " Miners] " + TextFormatting.WHITE + message;
        TextComponentString component = new TextComponentString(full);

        Set<net.minecraft.entity.player.EntityPlayer> notified = new HashSet<>();
        for (UUID soldierUUID : soldierUUIDs) {
            for (net.minecraft.entity.Entity entity : world.loadedEntityList) {
                if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                    for (net.minecraft.entity.player.EntityPlayer player : world.playerEntities) {
                        if (!notified.contains(player) && player.getDistance(entity) <= 64.0) {
                            player.sendMessage(component);
                            notified.add(player);
                        }
                    }
                    break;
                }
            }
        }
    }

    // =========================================================================
    // DEBUG MARKING (static — called by /debug digshaft)
    // =========================================================================

    /**
     * Replace all planned shaft blocks with stained glass coloured per soldier index.
     * Does not start a project or assign any tasks.
     *
     * @return number of blocks marked
     */
    public static int debugMarkShaft(World world, BlockPos startPos, EnumFacing direction,
                                     int targetDepth, int n) {
        List<List<BlockPos>> allColumns = scanShaftColumns(world, startPos, direction, targetDepth, n);

        // Distribute columns to soldier slots (same round-robin as the real plan)
        List<List<BlockPos>> soldierBlocks = new ArrayList<>();
        for (int i = 0; i < n; i++) soldierBlocks.add(new ArrayList<>());
        for (int colIdx = 0; colIdx < allColumns.size(); colIdx++) {
            soldierBlocks.get(colIdx % n).addAll(allColumns.get(colIdx));
        }

        // Build a set of all planned positions for ore-exclusion check
        Set<BlockPos> allPlanned = new HashSet<>();
        for (List<BlockPos> blocks : soldierBlocks) allPlanned.addAll(blocks);

        // Pre-seed markedOres with any ore blocks inside the shaft path so the vein
        // BFS never traverses through them (they are mined as shaft blocks, not side-ores).
        Set<BlockPos> markedOres = new HashSet<>();
        for (BlockPos shaftPos : allPlanned) {
            IBlockState state = world.getBlockState(shaftPos);
            if (isOreBlock(state.getBlock())) {
                markedOres.add(shaftPos);
            }
        }

        EnumDyeColor[] colors = EnumDyeColor.values();
        int totalMarked = 0;
        int totalOres = 0;

        for (int i = 0; i < soldierBlocks.size(); i++) {
            EnumDyeColor color = colors[i % colors.length];
            // Shaft blocks → solid stained glass
            IBlockState glass = Blocks.STAINED_GLASS.getDefaultState()
                .withProperty(BlockStainedGlass.COLOR, color);
            // Pre-scanned ores → stained glass pane (same color, visually distinct)
            // getStateFromMeta maps colour metadata directly for both glass block types
            IBlockState pane = Blocks.STAINED_GLASS_PANE.getStateFromMeta(color.getMetadata());

            for (BlockPos pos : soldierBlocks.get(i)) {
                world.setBlockState(pos, glass);
                totalMarked++;

                // BFS-expand through connected ore/gravel veins adjacent to this shaft block
                Queue<BlockPos> frontier = new LinkedList<>();
                for (EnumFacing face : EnumFacing.values()) {
                    BlockPos adj = pos.offset(face);
                    if (allPlanned.contains(adj) || markedOres.contains(adj)) continue;
                    IBlockState adjState = world.getBlockState(adj);
                    Block adjBlock = adjState.getBlock();
                    if (isOreBlock(adjBlock)) {
                        world.setBlockState(adj, pane);
                        markedOres.add(adj);
                        frontier.add(adj);
                        totalOres++;
                    }
                }
                while (!frontier.isEmpty()) {
                    BlockPos current = frontier.poll();
                    for (EnumFacing face : EnumFacing.values()) {
                        BlockPos adj = current.offset(face);
                        if (allPlanned.contains(adj) || markedOres.contains(adj)) continue;
                        IBlockState adjState = world.getBlockState(adj);
                        Block adjBlock = adjState.getBlock();
                        if (isOreBlock(adjBlock)) {
                            world.setBlockState(adj, pane);
                            markedOres.add(adj);
                            frontier.add(adj);
                            totalOres++;
                        }
                    }
                }
            }
        }

        IntelligentMobsMod.logger.info("Debug: marked " + totalMarked + " shaft blocks and " +
            totalOres + " ore/gravel blocks for " + n + " soldiers");
        return totalMarked;
    }

    // =========================================================================
    // ACCESSORS
    // =========================================================================

    public boolean isActive()       { return isActive; }
    public UUID    getProjectId()   { return projectId; }
    /** Y level of the first block actually broken, or -1 if no block has been broken yet. */
    public int     getFirstBreakY() { return firstBreakY; }
    public World   getWorld()       { return world; }
    public int     getTargetDepth() { return targetDepth; }
    public Clan    getClan()        { return clan; }
    public List<UUID>    getSoldierUUIDs() { return Collections.unmodifiableList(soldierUUIDs); }
    public List<BlockPos> getWaypoints()  { return Collections.unmodifiableList(waypoints); }
    /** Clears the entire waypoint collection for this project at once. */
    public void clearWaypoints()          { waypoints.clear(); }

    /**
     * Returns the highest waypoint that lies strictly between {@code entityY} and {@code targetY}.
     * Used to redirect pathfinding into the shaft instead of allowing surface-escape routes.
     */
    public BlockPos getWaypointFor(double entityY, double targetY) {
        BlockPos best = null;
        for (BlockPos wp : waypoints) {
            if (wp.getY() < entityY && wp.getY() >= targetY) {
                if (best == null || wp.getY() > best.getY()) best = wp;
            }
        }
        return best;
    }

    /**
     * Returns the next waypoint to step through when traveling from {@code entityY} to
     * {@code targetY}, working in both directions:
     *   Going down (targetY &lt; entityY): highest waypoint strictly between the two.
     *   Going up   (targetY &gt; entityY): lowest  waypoint strictly between the two.
     * Returns {@code null} when no intermediate waypoint exists (navigate directly).
     */
    public BlockPos getNextWaypointToward(double entityY, double targetY) {
        BlockPos best = null;
        if (targetY < entityY) {
            // Descending — pick the highest waypoint that is still above the target
            for (BlockPos wp : waypoints) {
                if (wp.getY() < entityY && wp.getY() > targetY) {
                    if (best == null || wp.getY() > best.getY()) best = wp;
                }
            }
        } else if (targetY > entityY) {
            // Ascending — pick the lowest waypoint that is still below the target
            for (BlockPos wp : waypoints) {
                if (wp.getY() > entityY && wp.getY() < targetY) {
                    if (best == null || wp.getY() < best.getY()) best = wp;
                }
            }
        }
        return best;
    }

    public static ShaftProject getProject(UUID projectId) {
        return activeProjects.get(projectId);
    }

    public static Collection<ShaftProject> getAllProjects() {
        return Collections.unmodifiableCollection(activeProjects.values());
    }

    // =========================================================================
    // SHAFT POSITION CHECK  (called every 5 seconds from world tick)
    // =========================================================================

    /**
     * Ticks all active projects that belong to the given world.
     * Called every 100 ticks (5 seconds) from IntelligentMobsMod.
     */
    public static void tickAllProjects(net.minecraft.world.World world) {
        for (ShaftProject project : new ArrayList<>(activeProjects.values())) {
            if (project.world == world) {
                project.tickCheck();
            }
        }
    }

    /**
     * Per-project 5-second check:
     *  1. Verify each soldier is inside plannedPositions.
     *     If not: broadcast a debug chat message from that soldier and nudge their
     *     navigator toward the nearest already-dug shaft block.
     *  2. Once every soldier is at least 5 blocks below startPos, seal the entrance
     *     with a horizontal sheet of BlockNavSolidGlass (one-time, at the top row of
     *     the step-0 columns).
     */
    private void tickCheck() {
        if (!isActive) return;

        // Collect soldiers whose block position is inside plannedPositions
        List<UUID> soldiersInside = new ArrayList<>();
        for (UUID soldierUUID : soldierUUIDs) {
            EntitySoldierBase soldier = findSoldierEntity(soldierUUID);
            if (soldier != null && plannedPositions.contains(new BlockPos(soldier))) {
                soldiersInside.add(soldierUUID);
            }
        }

        boolean allDeep = !soldierUUIDs.isEmpty();

        for (UUID soldierUUID : soldierUUIDs) {
            EntitySoldierBase soldier = findSoldierEntity(soldierUUID);
            if (soldier == null) continue;

            BlockPos soldierPos = new BlockPos(soldier);

            if (!plannedPositions.contains(soldierPos)) {
                // --- Debug chat ---
                broadcastSoldierDebugMessage(soldierUUID,
                    "I'm outside the shaft! Holding mining job and navigating back...");

                if (soldierUUIDs.size() == 1) {
                    // Only soldier — count down to abandonment (2 checks × 100 ticks = ~10 s)
                    if (abandonChecksRemaining < 0) {
                        abandonChecksRemaining = 2;
                        IntelligentMobsMod.logger.info(
                            "Shaft: sole soldier outside — abandoning in ~10 s");
                    } else {
                        abandonChecksRemaining--;
                        if (abandonChecksRemaining <= 0) {
                            cancel("Sole soldier lost outside shaft");
                            return;
                        }
                    }
                } else {
                    // Multiple soldiers — hold mining task and redirect toward an inside soldier
                    SingleBlockTask current = SingleBlockTask.getTaskForSoldier(soldierUUID);
                    if (current instanceof ShaftDigTask) {
                        // Replace with GOTO; project queues are untouched so a new
                        // ShaftDigTask picks up exactly where they left off on return.
                        SingleBlockTask.removeTask(soldierUUID);
                    }

                    if (!soldiersInside.isEmpty()) {
                        // Pick a random soldier inside to navigate toward
                        UUID targetUUID = soldiersInside.get(
                            world.rand.nextInt(soldiersInside.size()));
                        EntitySoldierBase targetSoldier = findSoldierEntity(targetUUID);
                        if (targetSoldier != null) {
                            BlockPos dest = new BlockPos(targetSoldier);
                            SingleBlockTask gotoTask = new SingleBlockTask(
                                dest, null, null, false, 0, 0, -1, 0,
                                SingleBlockTask.TASK_TYPE_GOTO);
                            SingleBlockTask.assignTask(soldierUUID, gotoTask);
                            IntelligentMobsMod.logger.info("Shaft: redirecting " +
                                soldier.getName() + " toward inside soldier at " + dest);
                        }
                    }
                }
            } else {
                // Soldier is inside — reset abandon countdown and restore dig task if needed
                abandonChecksRemaining = -1;
                SingleBlockTask current = SingleBlockTask.getTaskForSoldier(soldierUUID);
                if (current == null || (!(current instanceof ShaftDigTask)
                        && current.getTaskType() == SingleBlockTask.TASK_TYPE_GOTO)) {
                    // They were redirected and have now arrived — hand back their dig task
                    SingleBlockTask.assignTask(soldierUUID,
                        new ShaftDigTask(projectId, soldierUUID));
                }
            }

            if (soldierPos.getY() > startPos.getY() - 5) {
                allDeep = false;
            }
        }

        if (allDeep && !entranceSealed) {
            sealEntrance();
            entranceSealed = true;
        }
    }


    /**
     * Places a horizontal sheet of BlockNavSolidGlass across the shaft entrance.
     * The sheet sits at Y = startPos.getY() + 3 (top row of the step-0 columns),
     * spanning all n soldier-column positions in the perpendicular direction.
     * Only air blocks are replaced — solid blocks are left untouched.
     */
    private void sealEntrance() {
        EnumFacing perp = direction.rotateY();
        int sealY = startPos.getY();  // Bottom row of step-0 columns
        int n = soldierUUIDs.size();
        int placed = 0;

        // n blocks wide (perp) × 4 blocks deep (travel direction) = full entrance sheet
        for (int di = 0; di < 4; di++) {
            for (int ci = 0; ci < n; ci++) {
                BlockPos sealPos = new BlockPos(startPos.getX(), sealY, startPos.getZ())
                    .offset(direction, di)
                    .offset(perp, ci);
                IBlockState current = world.getBlockState(sealPos);
                if (current.getBlock().isAir(current, world, sealPos)) {
                    world.setBlockState(sealPos, BlockNavSolidGlass.INSTANCE.getDefaultState());
                    placed++;
                }
            }
        }

        IntelligentMobsMod.logger.info("Shaft entrance sealed: " + placed +
            " nav-glass blocks at Y=" + sealY);
        announceToPlayers("Shaft entrance sealed.", TextFormatting.AQUA);
    }

    /**
     * Sends a yellow debug message attributed to a specific soldier to all nearby players.
     * Format: [Shaft Debug] <SoldierName>: <message>
     */
    private void broadcastSoldierDebugMessage(UUID soldierUUID, String message) {
        for (net.minecraft.entity.Entity entity : world.loadedEntityList) {
            if (!entity.getUniqueID().equals(soldierUUID)) continue;
            if (!(entity instanceof EntitySoldierBase)) continue;

            String full = TextFormatting.YELLOW + "[Shaft Debug] " +
                TextFormatting.WHITE + entity.getName() + ": " + message;
            net.minecraft.util.text.TextComponentString component =
                new net.minecraft.util.text.TextComponentString(full);

            for (net.minecraft.entity.player.EntityPlayer player : world.playerEntities) {
                if (player.getDistance(entity) <= 64.0) {
                    player.sendMessage(component);
                }
            }
            break;
        }
    }

    /** Finds a loaded soldier entity by UUID, or null if not loaded. */
    private EntitySoldierBase findSoldierEntity(UUID uuid) {
        for (net.minecraft.entity.Entity entity : world.loadedEntityList) {
            if (entity.getUniqueID().equals(uuid) && entity instanceof EntitySoldierBase) {
                return (EntitySoldierBase) entity;
            }
        }
        return null;
    }

    // =========================================================================
    // Accessor for persistence
    // =========================================================================

    public static Map<UUID, ShaftProject> getActiveProjects() {
        return activeProjects;
    }

    // =========================================================================
    // NBT Persistence
    // =========================================================================

    /**
     * Deserialization-only constructor.
     * Does NOT call buildAndDistributePlan() or register in activeProjects.
     * The caller (readFromNBT) populates all collections and registers the project.
     */
    private ShaftProject(UUID projectId, World world, Clan clan, BlockPos startPos,
                         EnumFacing direction, int targetDepth, List<UUID> soldierUUIDs) {
        this.projectId    = projectId;
        this.world        = world;
        this.clan         = clan;
        this.startPos     = startPos;
        this.direction    = direction;
        this.targetDepth  = targetDepth;
        this.soldierUUIDs = new ArrayList<>(soldierUUIDs);
        // Pre-create deque entries so populate calls in readFromNBT don't NPE
        for (UUID uuid : this.soldierUUIDs) {
            soldierQueues.put(uuid, new ArrayDeque<>());
            dynamicOres.put(uuid, new ArrayDeque<>());
        }
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();

        tag.setUniqueId("ProjectId", projectId);
        tag.setString("ClanName", clan != null ? clan.getClanName() : "");
        tag.setInteger("StartX", startPos.getX());
        tag.setInteger("StartY", startPos.getY());
        tag.setInteger("StartZ", startPos.getZ());
        tag.setString("Direction", direction.getName());
        tag.setInteger("TargetDepth", targetDepth);
        tag.setBoolean("IsActive", isActive);
        tag.setBoolean("EntranceSealed", entranceSealed);
        tag.setInteger("AbandonChecks", abandonChecksRemaining);
        tag.setInteger("FirstBreakY", firstBreakY);
        tag.setInteger("StoneCount", stoneCount);
        tag.setIntArray("SoldierUUIDs", uuidsToIntArray(soldierUUIDs));

        // soldierQueues
        NBTTagList queuesTag = new NBTTagList();
        for (Map.Entry<UUID, Deque<BlockPos>> e : soldierQueues.entrySet()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setLong("UuidMost",  e.getKey().getMostSignificantBits());
            entry.setLong("UuidLeast", e.getKey().getLeastSignificantBits());
            entry.setIntArray("Positions", blockPosCollectionToIntArray(e.getValue()));
            queuesTag.appendTag(entry);
        }
        tag.setTag("SoldierQueues", queuesTag);

        // dynamicOres
        NBTTagList dynTag = new NBTTagList();
        for (Map.Entry<UUID, Deque<BlockPos>> e : dynamicOres.entrySet()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setLong("UuidMost",  e.getKey().getMostSignificantBits());
            entry.setLong("UuidLeast", e.getKey().getLeastSignificantBits());
            entry.setIntArray("Positions", blockPosCollectionToIntArray(e.getValue()));
            dynTag.appendTag(entry);
        }
        tag.setTag("DynamicOres", dynTag);

        tag.setIntArray("PlannedPositions",    blockPosCollectionToIntArray(plannedPositions));
        tag.setIntArray("ColumnBases",         blockPosCollectionToIntArray(columnBases));
        tag.setIntArray("QueuedOres",          blockPosCollectionToIntArray(queuedOres));
        tag.setIntArray("FloorFillPositions",  blockPosCollectionToIntArray(floorFillPositions));
        tag.setIntArray("Waypoints",           blockPosCollectionToIntArray(waypoints));

        // shaftToOres
        NBTTagList s2oTag = new NBTTagList();
        for (Map.Entry<BlockPos, List<BlockPos>> e : shaftToOres.entrySet()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("KeyX", e.getKey().getX());
            entry.setInteger("KeyY", e.getKey().getY());
            entry.setInteger("KeyZ", e.getKey().getZ());
            entry.setIntArray("Values", blockPosCollectionToIntArray(e.getValue()));
            s2oTag.appendTag(entry);
        }
        tag.setTag("ShaftToOres", s2oTag);

        // oreCount
        NBTTagList oreTag = new NBTTagList();
        for (Map.Entry<String, Integer> e : oreCount.entrySet()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("OreType", e.getKey());
            entry.setInteger("Count",  e.getValue());
            oreTag.appendTag(entry);
        }
        tag.setTag("OreCounts", oreTag);

        return tag;
    }

    /**
     * Deserialize a ShaftProject from NBT and register it in activeProjects.
     * Returns null if the clan is missing or the tag is malformed.
     */
    public static ShaftProject readFromNBT(NBTTagCompound tag, World world) {
        try {
            UUID projectId = tag.getUniqueId("ProjectId");
            String clanName = tag.getString("ClanName");
            Clan clan = ClanManager.get(world).getClan(clanName);
            if (clan == null) {
                IntelligentMobsMod.logger.warn("[ShaftProject] Clan '" + clanName + "' not found during load, skipping project");
                return null;
            }

            BlockPos startPos = new BlockPos(tag.getInteger("StartX"), tag.getInteger("StartY"), tag.getInteger("StartZ"));
            EnumFacing direction = EnumFacing.byName(tag.getString("Direction"));
            if (direction == null) direction = EnumFacing.NORTH;
            int targetDepth = tag.getInteger("TargetDepth");
            List<UUID> soldierUUIDs = intArrayToUuids(tag.getIntArray("SoldierUUIDs"));

            ShaftProject p = new ShaftProject(projectId, world, clan, startPos, direction, targetDepth, soldierUUIDs);

            p.isActive               = tag.getBoolean("IsActive");
            p.entranceSealed         = tag.getBoolean("EntranceSealed");
            p.abandonChecksRemaining = tag.getInteger("AbandonChecks");
            p.firstBreakY            = tag.getInteger("FirstBreakY");
            p.stoneCount             = tag.getInteger("StoneCount");

            // soldierQueues
            NBTTagList queuesTag = tag.getTagList("SoldierQueues", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < queuesTag.tagCount(); i++) {
                NBTTagCompound e = queuesTag.getCompoundTagAt(i);
                UUID uuid = new UUID(e.getLong("UuidMost"), e.getLong("UuidLeast"));
                Deque<BlockPos> deque = p.soldierQueues.computeIfAbsent(uuid, k -> new ArrayDeque<>());
                deque.clear();
                deque.addAll(intArrayToBlockPosList(e.getIntArray("Positions")));
            }

            // dynamicOres
            NBTTagList dynTag = tag.getTagList("DynamicOres", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < dynTag.tagCount(); i++) {
                NBTTagCompound e = dynTag.getCompoundTagAt(i);
                UUID uuid = new UUID(e.getLong("UuidMost"), e.getLong("UuidLeast"));
                Deque<BlockPos> deque = p.dynamicOres.computeIfAbsent(uuid, k -> new ArrayDeque<>());
                deque.clear();
                deque.addAll(intArrayToBlockPosList(e.getIntArray("Positions")));
            }

            p.plannedPositions  .addAll(intArrayToBlockPosList(tag.getIntArray("PlannedPositions")));
            p.columnBases       .addAll(intArrayToBlockPosList(tag.getIntArray("ColumnBases")));
            p.queuedOres        .addAll(intArrayToBlockPosList(tag.getIntArray("QueuedOres")));
            p.floorFillPositions.addAll(intArrayToBlockPosList(tag.getIntArray("FloorFillPositions")));
            p.waypoints         .addAll(intArrayToBlockPosList(tag.getIntArray("Waypoints")));

            // shaftToOres
            NBTTagList s2oTag = tag.getTagList("ShaftToOres", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < s2oTag.tagCount(); i++) {
                NBTTagCompound e = s2oTag.getCompoundTagAt(i);
                BlockPos key = new BlockPos(e.getInteger("KeyX"), e.getInteger("KeyY"), e.getInteger("KeyZ"));
                p.shaftToOres.put(key, intArrayToBlockPosList(e.getIntArray("Values")));
            }

            // oreCount
            NBTTagList oreTag = tag.getTagList("OreCounts", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < oreTag.tagCount(); i++) {
                NBTTagCompound e = oreTag.getCompoundTagAt(i);
                p.oreCount.put(e.getString("OreType"), e.getInteger("Count"));
            }

            activeProjects.put(projectId, p);
            return p;

        } catch (Exception e) {
            IntelligentMobsMod.logger.error("[ShaftProject] Failed to load project: " + e.getMessage());
            return null;
        }
    }

    // ---- helpers ----

    private static int[] blockPosCollectionToIntArray(Collection<BlockPos> col) {
        int[] arr = new int[col.size() * 3];
        int i = 0;
        for (BlockPos p : col) { arr[i++] = p.getX(); arr[i++] = p.getY(); arr[i++] = p.getZ(); }
        return arr;
    }

    private static List<BlockPos> intArrayToBlockPosList(int[] arr) {
        List<BlockPos> list = new ArrayList<>(arr.length / 3);
        for (int i = 0; i + 2 < arr.length; i += 3)
            list.add(new BlockPos(arr[i], arr[i + 1], arr[i + 2]));
        return list;
    }

    private static int[] uuidsToIntArray(List<UUID> uuids) {
        int[] arr = new int[uuids.size() * 4];
        for (int i = 0; i < uuids.size(); i++) {
            UUID u = uuids.get(i);
            arr[i*4]   = (int)(u.getMostSignificantBits()  >> 32);
            arr[i*4+1] = (int) u.getMostSignificantBits();
            arr[i*4+2] = (int)(u.getLeastSignificantBits() >> 32);
            arr[i*4+3] = (int) u.getLeastSignificantBits();
        }
        return arr;
    }

    private static List<UUID> intArrayToUuids(int[] arr) {
        List<UUID> list = new ArrayList<>(arr.length / 4);
        for (int i = 0; i + 3 < arr.length; i += 4) {
            long most  = ((long) arr[i]   << 32) | (arr[i+1] & 0xFFFFFFFFL);
            long least = ((long) arr[i+2] << 32) | (arr[i+3] & 0xFFFFFFFFL);
            list.add(new UUID(most, least));
        }
        return list;
    }
}
