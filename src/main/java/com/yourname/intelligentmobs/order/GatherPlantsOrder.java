package com.yourname.intelligentmobs.order;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockMushroom;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

/**
 * Order: Harvest plants in a 12x12 radius (6-block radius) around the leader.
 *
 * Plants (tall grass, flowers, double-plant lower half, mushrooms) → 1 herb each.
 * Fully grown crops (age == max) → 4 herbs each.
 * No item drops (world.setBlockToAir via EntityAIWorkTask.performWork).
 *
 * Assignment strategy:
 *   1. Build a greedy nearest-neighbor path over all found positions (starting from
 *      the leader) to minimise total walking distance.
 *   2. Divide that path into N contiguous segments — one per soldier.
 *   3. Each soldier's segment is re-ordered from their own position so they start
 *      at the nearest plant in their region.
 *
 * Give-up mechanic:
 *   If a soldier's current task target has not changed for GIVE_UP_UPDATES consecutive
 *   update cycles (~5 s), that plant is skipped and the remainder are re-queued.
 */
public class GatherPlantsOrder extends Order {
    private static final int SEARCH_RADIUS   = 6;  // 12x12 area
    private static final int GIVE_UP_UPDATES = 5;  // cycles before skipping a plant

    // Sorted lists per soldier (nearest-neighbor path segment, never cleared)
    private final Map<UUID, List<BlockPos>> soldierPlantAssignments = new HashMap<>();
    private final Map<UUID, List<BlockPos>> soldierCropAssignments  = new HashMap<>();

    // Next list index to hand off to the task queue
    private final Map<UUID, Integer> soldierPlantProgress = new HashMap<>();
    private final Map<UUID, Integer> soldierCropProgress  = new HashMap<>();

    // Phase: false = working on plants, true = working on crops
    private final Map<UUID, Boolean> soldierInCropPhase = new HashMap<>();

    // Give-up: track how many consecutive updates the task target has not changed
    private final Map<UUID, BlockPos> soldierLastTaskTarget = new HashMap<>();
    private final Map<UUID, Integer>  soldierStuckUpdates   = new HashMap<>();

    private boolean initialized = false;

    public GatherPlantsOrder(String orderID, Clan clan, int allottedSoldiers) {
        super(orderID, clan, allottedSoldiers, Order.PRIORITY_NORMAL);
    }

    // =========================================================================
    // Lifecycle
    // =========================================================================

    @Override
    public void initializeOrder(World world) {
        EntityLeaderBase leader = findLeader(world);
        if (leader == null) {
            IntelligentMobsMod.logger.warn("GatherPlantsOrder: Leader not found for " + clan.getClanName());
            completed = true;
            return;
        }

        BlockPos leaderPos = leader.getPosition();

        List<BlockPos> plants = new ArrayList<>();
        List<BlockPos> crops  = new ArrayList<>();
        scanArea(world, leaderPos, plants, crops);

        if (plants.isEmpty() && crops.isEmpty()) {
            IntelligentMobsMod.logger.info("GatherPlantsOrder: No plants found in radius");
            completed = true;
            return;
        }

        List<EntitySoldierBase> availableSoldiers = getAvailableSoldiers(world);
        if (availableSoldiers.size() > allottedSoldiers) {
            availableSoldiers = availableSoldiers.subList(0, allottedSoldiers);
        }
        if (availableSoldiers.isEmpty()) {
            IntelligentMobsMod.logger.warn("GatherPlantsOrder: No soldiers available");
            completed = true;
            return;
        }

        // Build optimised paths and distribute
        if (!plants.isEmpty()) {
            List<BlockPos> plantPath = buildNNPath(plants, leaderPos);
            divideAmongSoldiers(availableSoldiers, plantPath, soldierPlantAssignments);
        }
        if (!crops.isEmpty()) {
            List<BlockPos> cropPath = buildNNPath(crops, leaderPos);
            divideAmongSoldiers(availableSoldiers, cropPath, soldierCropAssignments);
        }

        for (EntitySoldierBase s : availableSoldiers) {
            UUID uuid = s.getUniqueID();
            assignedSoldiers.add(uuid);
            soldierPlantProgress.put(uuid, 0);
            soldierCropProgress.put(uuid, 0);
            soldierInCropPhase.put(uuid, false);
        }

        initialized = true;

        IntelligentMobsMod.logger.info(String.format(
            "GatherPlantsOrder: %d plants, %d crops, %d soldiers",
            plants.size(), crops.size(), availableSoldiers.size()
        ));

        announce(world,
            availableSoldiers.size() + " soldier" + (availableSoldiers.size() == 1 ? "" : "s") +
            " sent to gather herbs (" + (plants.size() + crops.size()) + " plants found).",
            net.minecraft.util.text.TextFormatting.GREEN);
    }

    @Override
    public void updateOrder(World world) {
        if (!initialized) return;

        boolean allComplete = true;

        for (UUID soldierUUID : assignedSoldiers) {
            SingleBlockTask activeTask = SingleBlockTask.getTaskForSoldier(soldierUUID);

            if (activeTask != null && !activeTask.isCompleted()) {
                BlockPos currentTarget = activeTask.getPosition();
                BlockPos lastTarget    = soldierLastTaskTarget.get(soldierUUID);

                if (currentTarget != null && currentTarget.equals(lastTarget)) {
                    // No progress since last check — increment stuck counter
                    int stuck = soldierStuckUpdates.merge(soldierUUID, 1, Integer::sum);
                    if (stuck >= GIVE_UP_UPDATES) {
                        IntelligentMobsMod.logger.info(
                            "GatherPlantsOrder: soldier " + soldierUUID +
                            " gave up on plant at " + currentTarget
                        );
                        advanceProgressPast(soldierUUID, currentTarget);
                        SingleBlockTask.removeTask(soldierUUID);
                        soldierStuckUpdates.put(soldierUUID, 0);
                        soldierLastTaskTarget.remove(soldierUUID);
                        // Fall through immediately to re-queue remaining plants
                    } else {
                        allComplete = false;
                        continue;
                    }
                } else {
                    // Making progress — reset stuck counter
                    soldierStuckUpdates.put(soldierUUID, 0);
                    soldierLastTaskTarget.put(soldierUUID, currentTarget);
                    allComplete = false;
                    continue;
                }
            }

            // No active task (finished normally or just cancelled by give-up)
            boolean inCropPhase = soldierInCropPhase.getOrDefault(soldierUUID, false);

            if (!inCropPhase) {
                List<BlockPos> plants  = soldierPlantAssignments.getOrDefault(soldierUUID, Collections.emptyList());
                int            progress = soldierPlantProgress.getOrDefault(soldierUUID, 0);

                SingleBlockTask task = buildTask(world, plants, progress, Clan.RESOURCE_HERBS, 1, true);
                soldierPlantProgress.put(soldierUUID, plants.size()); // entire list handed to task

                if (task != null) {
                    SingleBlockTask.assignTask(soldierUUID, task);
                    soldierLastTaskTarget.put(soldierUUID, task.getPosition());
                    allComplete = false;
                    continue;
                }
                // All plants gone or already processed — move to crop phase
                soldierInCropPhase.put(soldierUUID, true);
            }

            // Crop phase
            List<BlockPos> crops       = soldierCropAssignments.getOrDefault(soldierUUID, Collections.emptyList());
            int            cropProgress = soldierCropProgress.getOrDefault(soldierUUID, 0);

            SingleBlockTask cropTask = buildTask(world, crops, cropProgress, Clan.RESOURCE_HERBS, 4, false);
            soldierCropProgress.put(soldierUUID, crops.size());

            if (cropTask != null) {
                SingleBlockTask.assignTask(soldierUUID, cropTask);
                soldierLastTaskTarget.put(soldierUUID, cropTask.getPosition());
                allComplete = false;
            }
            // else: this soldier is truly done
        }

        if (allComplete) {
            completed = true;
            IntelligentMobsMod.logger.info("GatherPlantsOrder complete for " + clan.getClanName());
        }
    }

    @Override
    public boolean isComplete() { return completed; }

    @Override
    public void cancelOrder() {
        for (UUID soldierUUID : assignedSoldiers) {
            SingleBlockTask.removeTask(soldierUUID);
        }
        soldierPlantAssignments.clear();
        soldierCropAssignments.clear();
        assignedSoldiers.clear();
        completed = true;
        IntelligentMobsMod.logger.info("GatherPlantsOrder cancelled for " + clan.getClanName());
    }

    // =========================================================================
    // Path building and soldier assignment
    // =========================================================================

    /**
     * Greedy nearest-neighbour path starting from {@code start}.
     * O(n²) — acceptable for the small counts expected in a 12x12 area.
     */
    private List<BlockPos> buildNNPath(List<BlockPos> positions, BlockPos start) {
        List<BlockPos> result    = new ArrayList<>(positions.size());
        Set<BlockPos>  remaining = new LinkedHashSet<>(positions);
        BlockPos       current   = start;

        while (!remaining.isEmpty()) {
            BlockPos nearest    = null;
            long     nearestDist = Long.MAX_VALUE;
            for (BlockPos pos : remaining) {
                long d = distSq(current, pos);
                if (d < nearestDist) { nearestDist = d; nearest = pos; }
            }
            result.add(nearest);
            remaining.remove(nearest);
            current = nearest;
        }
        return result;
    }

    /**
     * Split the global NN path into contiguous segments — one per soldier.
     * Each segment is then locally re-sorted from the soldier's current position
     * so they walk the most efficient route through their assigned region.
     */
    private void divideAmongSoldiers(List<EntitySoldierBase> soldiers,
                                      List<BlockPos> path,
                                      Map<UUID, List<BlockPos>> assignments) {
        int n     = soldiers.size();
        int total = path.size();
        int base  = total / n;
        int extra = total % n;
        int idx   = 0;

        for (int s = 0; s < n; s++) {
            int count = base + (s < extra ? 1 : 0);
            if (count == 0) break;

            List<BlockPos> segment = new ArrayList<>(path.subList(idx, idx + count));
            if (segment.size() > 1) {
                // Re-sort within this segment from the soldier's own position
                segment = buildNNPath(segment, soldiers.get(s).getPosition());
            }
            assignments.put(soldiers.get(s).getUniqueID(), segment);
            idx += count;
        }
    }

    // =========================================================================
    // Task construction
    // =========================================================================

    /**
     * Build a queued SingleBlockTask from positions[fromIndex..end], skipping
     * positions that no longer contain a valid plant/crop.
     * Returns null if nothing valid remains.
     */
    private SingleBlockTask buildTask(World world, List<BlockPos> positions, int fromIndex,
                                       int resourceId, int resourceChange, boolean isPlant) {
        SingleBlockTask task = null;
        for (int i = fromIndex; i < positions.size(); i++) {
            BlockPos pos   = positions.get(i);
            boolean  valid = isPlant ? isPlantPresent(world, pos) : isFullGrownCrop(world, pos);
            if (!valid) continue;
            if (task == null) {
                task = new SingleBlockTask(pos, null, Blocks.AIR,
                    false, 0, 0, resourceId, resourceChange, SingleBlockTask.TASK_TYPE_NORMAL);
            } else {
                task.queueBlock(pos);
            }
        }
        return task;
    }

    // =========================================================================
    // Give-up support
    // =========================================================================

    /**
     * When a soldier gives up on {@code stuckPos}, advance their progress index
     * past that position so it will not be re-queued in subsequent batches.
     */
    private void advanceProgressPast(UUID soldierUUID, BlockPos stuckPos) {
        if (!soldierInCropPhase.getOrDefault(soldierUUID, false)) {
            List<BlockPos> plants = soldierPlantAssignments.getOrDefault(soldierUUID, Collections.emptyList());
            int idx = findIndex(plants, stuckPos);
            if (idx >= 0) soldierPlantProgress.put(soldierUUID, idx + 1);
        } else {
            List<BlockPos> crops = soldierCropAssignments.getOrDefault(soldierUUID, Collections.emptyList());
            int idx = findIndex(crops, stuckPos);
            if (idx >= 0) soldierCropProgress.put(soldierUUID, idx + 1);
        }
    }

    private int findIndex(List<BlockPos> list, BlockPos pos) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).equals(pos)) return i;
        }
        return -1;
    }

    // =========================================================================
    // Block detection
    // =========================================================================

    private void scanArea(World world, BlockPos center, List<BlockPos> plants, List<BlockPos> crops) {
        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    BlockPos   pos   = center.add(x, y, z);
                    IBlockState state = world.getBlockState(pos);
                    if (isHarvestablePlant(state)) {
                        plants.add(pos);
                    } else if (isFullGrownCrop(world, pos)) {
                        crops.add(pos);
                    }
                }
            }
        }
    }

    private boolean isHarvestablePlant(IBlockState state) {
        net.minecraft.block.Block block = state.getBlock();
        if (block instanceof BlockTallGrass) return true;
        if (block instanceof BlockFlower)   return true;
        if (block instanceof BlockMushroom) return true;
        if (block instanceof BlockDoublePlant) {
            try {
                return state.getValue(BlockDoublePlant.HALF) == BlockDoublePlant.EnumBlockHalf.LOWER;
            } catch (Exception ignored) { return false; }
        }
        return false;
    }

    private boolean isPlantPresent(World world, BlockPos pos) {
        net.minecraft.block.Block block = world.getBlockState(pos).getBlock();
        return block instanceof BlockTallGrass
            || block instanceof BlockFlower
            || block instanceof BlockMushroom
            || block instanceof BlockDoublePlant;
    }

    private boolean isFullGrownCrop(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        net.minecraft.block.Block block = state.getBlock();
        if (!(block instanceof BlockCrops)) return false;
        return state.getValue(BlockCrops.AGE) >= ((BlockCrops) block).getMaxAge();
    }

    // =========================================================================
    // Utilities
    // =========================================================================

    private long distSq(BlockPos a, BlockPos b) {
        long dx = a.getX() - b.getX();
        long dy = a.getY() - b.getY();
        long dz = a.getZ() - b.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private EntityLeaderBase findLeader(World world) {
        for (Entity e : world.loadedEntityList) {
            if (e.getUniqueID().equals(clan.getLeaderUUID()) && e instanceof EntityLeaderBase)
                return (EntityLeaderBase) e;
        }
        return null;
    }

    private List<EntitySoldierBase> getAvailableSoldiers(World world) {
        List<EntitySoldierBase> soldiers = new ArrayList<>();
        for (UUID soldierUUID : clan.getSoldiers()) {
            for (Entity e : world.loadedEntityList) {
                if (e.getUniqueID().equals(soldierUUID) && e instanceof EntitySoldierBase) {
                    soldiers.add((EntitySoldierBase) e);
                    break;
                }
            }
        }
        return soldiers;
    }
}
