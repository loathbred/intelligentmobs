package com.yourname.intelligentmobs.order;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.battle.LeaderAction;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.command.CommandOrder;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.task.ShaftDigTask;
import com.yourname.intelligentmobs.task.ShaftProject;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.util.*;

/**
 * Day-0 spawn plan: a reactive state machine the leader runs once on first spawn.
 *
 * X = soldiers.size() + 1  (includes the leader)
 *
 * Branch A – MINING  (clan wood >= 100)
 *   1. Craft wooden pickaxes for soldiers (5 wood each), distribute.
 *   2. Digshaft all soldiers depth 40 facing north.
 *   3. Watch stone accumulation:
 *      - stone >= X*3 → upgrade soldiers to stone pickaxes (3 stone + 2 wood each).
 *      - stone >= X*2 → craft stone swords for soldiers + leader (2 stone + 1 wood each).
 *
 * Branch B – WOOD  (clan wood < 100)
 *   1. Scout 80-block area.
 *   2. If no trees found → Explore (wander 50 blocks + scout) once, then proceed.
 *   3. Pathfind leader to scouted tree location.
 *   4. GetWoodOrder all soldiers, 90-second timer.
 *   5. ReturnOrder all soldiers.
 *
 * The leader announces each major step.
 */
public class Day0Plan {

    // =========================================================================
    // Static registry — one plan per clan, tracked for lifecycle
    // =========================================================================

    /** Plans currently running. */
    private static final Map<String, Day0Plan> ACTIVE_PLANS  = new HashMap<>();
    /** Clan names whose Day0Plan has finished (prevents re-running on day transitions). */
    private static final Set<String>           DONE_CLANS    = new HashSet<>();

    // Tool constants
    private static final String  WOODEN_PICKAXE  = "minecraft:wooden_pickaxe";
    private static final String  STONE_PICKAXE   = "minecraft:stone_pickaxe";
    private static final String  STONE_SWORD     = "minecraft:stone_sword";
    private static final int     WOODEN_PICK_DUR = 59;
    private static final int     STONE_PICK_DUR  = 131;
    private static final int     STONE_SWORD_DUR = 131;

    private static final int GETWOOD_TICKS      = 90 * 20;  // 90-second hard cap on wood gathering
    private static final int POST_COMPLETE_TICKS = 5  * 20;  // 5-second settle delay after task completes

    // Scout constants
    private static final int SCOUT_RADIUS  = 80;
    private static final int SCOUT_Y_RANGE = 10;

    // =========================================================================
    // State machine
    // =========================================================================

    private enum Phase {
        INIT,
        // Wood branch
        W_SCOUTING, W_EXPLORE_WAIT, W_GOTO_TREES, W_GETWOOD, W_RETURN,
        // Mining branch
        M_CRAFT_PICKS, M_DIGGING, M_CANCELLED_RETURN,
        DONE
    }

    private final String          clanName;
    private final Clan            clan;
    private       Phase           phase = Phase.INIT;

    // Timers (decremented every update call, each call = 20 ticks)
    private int timerTicks = 0;

    // Mining-branch upgrade flags
    private boolean stonePicsGiven  = false;
    private boolean swordsGiven     = false;
    private UUID    shaftProjectId  = null; // tracked so we can detect early cancellation

    // The captain the leader follows — set during INIT, used to delegate navigation
    private UUID effectiveCaptainUUID = null;

    // Destination stored for W_GOTO_TREES arrival check
    private BlockPos gotoTreesDest = null;

    // =========================================================================
    // Construction & static API
    // =========================================================================

    private Day0Plan(Clan clan) {
        this.clanName = clan.getClanName();
        this.clan     = clan;
    }

    /** Start a Day0Plan for this clan if one hasn't already run. */
    public static void startIfNeeded(Clan clan, World world) {
        String name = clan.getClanName();
        if (DONE_CLANS.contains(name) || ACTIVE_PLANS.containsKey(name)) return;

        Day0Plan plan = new Day0Plan(clan);
        ACTIVE_PLANS.put(name, plan);
        plan.update(world); // kick off INIT immediately
        IntelligentMobsMod.logger.info("Day0Plan started for " + name);
    }

    public static boolean isActive(String clanName) {
        return ACTIVE_PLANS.containsKey(clanName);
    }

    public static void cancel(String clanName, World world) {
        Day0Plan p = ACTIVE_PLANS.remove(clanName);
        if (p != null) {
            p.cancelActiveOrders();
            IntelligentMobsMod.logger.info("Day0Plan cancelled for " + clanName);
        }
    }

    public static void updateAll(World world) {
        for (Day0Plan p : new ArrayList<>(ACTIVE_PLANS.values())) {
            p.update(world);
        }
    }

    // =========================================================================
    // Main tick (called every 20 ticks via updateAll)
    // =========================================================================

    private void update(World world) {
        EntityLeaderBase leader = findLeader(world);

        // Night check — hand off to NightPlan once past INIT
        if (phase != Phase.INIT && !world.isDaytime()) {
            announce(world, leader, "Night falls. We must defend!", TextFormatting.RED);
            cancelActiveOrders();
            finish();
            NightPlan.startIfNeeded(clan, world);
            return;
        }

        switch (phase) {

            // ----------------------------------------------------------------
            case INIT: {
                if (leader == null) { finish(); break; }
                // Merge all captains under one and point the leader at them
                EntitySoldierBase effective = consolidateToOneCaptain(world, leader);
                if (effective != null) {
                    effectiveCaptainUUID = effective.getUniqueID();
                }
                if (clan.getResource(Clan.RESOURCE_WOOD) >= 100) {
                    announce(world, leader,
                        "We have sufficient lumber. I will arm our soldiers with pickaxes and order them underground.",
                        TextFormatting.YELLOW);
                    phase = Phase.M_CRAFT_PICKS;
                } else {
                    announce(world, leader,
                        "We lack wood. I will scout our surroundings and send soldiers to gather timber.",
                        TextFormatting.GREEN);
                    phase = Phase.W_SCOUTING;
                }
                break;
            }

            // ================================================================
            //  WOOD BRANCH
            // ================================================================

            case W_SCOUTING: {
                if (leader == null) { finish(); break; }
                performScout(world, leader);
                if (clan.getLocationMemory("trees") != null) {
                    announce(world, leader, "Trees spotted! I will lead us there.", TextFormatting.GREEN);
                    assignGotoTrees(world, leader);
                    timerTicks = 30 * 20; // 30-second navigation timeout
                    phase = Phase.W_GOTO_TREES;
                } else {
                    announce(world, leader, "No trees in sight. I will explore further.", TextFormatting.YELLOW);
                    startExplore(world);
                    phase = Phase.W_EXPLORE_WAIT;
                }
                break;
            }

            case W_EXPLORE_WAIT: {
                // Wait for the ExploreOrder to finish (no active orders = done)
                List<Order> activeOrders = CommandOrder.ACTIVE_ORDERS.get(clanName);
                if (activeOrders != null) activeOrders.removeIf(o -> o.isComplete());
                boolean exploreRunning = activeOrders != null && !activeOrders.isEmpty();
                if (!exploreRunning) {
                    // Explore finished — scout again immediately
                    phase = Phase.W_SCOUTING;
                }
                break;
            }

            case W_GOTO_TREES: {
                if (leader == null) { finish(); break; }
                // Check if the captain has arrived near the tree destination
                boolean captainArrived = false;
                if (gotoTreesDest != null) {
                    EntitySoldierBase captain = findCaptainLeaderFollows(world, leader);
                    if (captain != null) {
                        double dx = captain.posX - (gotoTreesDest.getX() + 0.5);
                        double dz = captain.posZ - (gotoTreesDest.getZ() + 0.5);
                        captainArrived = (dx * dx + dz * dz) <= 100.0; // within 10 blocks
                    }
                }
                timerTicks -= 20;
                if (captainArrived || timerTicks <= 0) {
                    startGetWood(world);
                    timerTicks = GETWOOD_TICKS;
                    phase = Phase.W_GETWOOD;
                }
                break;
            }

            case W_GETWOOD: {
                timerTicks -= 20;
                List<Order> woodOrders = CommandOrder.ACTIVE_ORDERS.get(clanName);
                if (woodOrders != null) woodOrders.removeIf(o -> o.isComplete());
                boolean woodDone = timerTicks <= 0 || woodOrders == null || woodOrders.isEmpty();
                if (woodDone) {
                    cancelActiveOrders();
                    announce(world, leader, "Enough lumber. Soldiers, return!", TextFormatting.AQUA);
                    startReturn(world);
                    timerTicks = POST_COMPLETE_TICKS;
                    phase = Phase.W_RETURN;
                }
                break;
            }

            case W_RETURN: {
                List<Order> returnOrders = CommandOrder.ACTIVE_ORDERS.get(clanName);
                if (returnOrders != null) returnOrders.removeIf(o -> o.isComplete());
                if (returnOrders != null && !returnOrders.isEmpty()) break; // still returning
                timerTicks -= 20;
                if (timerTicks <= 0) {
                    if (clan.getResource(Clan.RESOURCE_WOOD) >= 100) {
                        announce(world, leader, "Good work. We have enough lumber. Now we mine!", TextFormatting.GREEN);
                        phase = Phase.M_CRAFT_PICKS;
                    } else {
                        announce(world, leader, "Not enough wood yet. We search again.", TextFormatting.YELLOW);
                        clan.setLocationMemory("trees", null);
                        phase = Phase.W_SCOUTING;
                    }
                }
                break;
            }

            // ================================================================
            //  MINING BRANCH
            // ================================================================

            case M_CRAFT_PICKS: {
                if (leader == null) { finish(); break; }
                int soldierCount = clan.getSoldiers().size();
                int woodCost = soldierCount * 5;
                if (clan.getResource(Clan.RESOURCE_WOOD) >= woodCost) {
                    clan.addResource(Clan.RESOURCE_WOOD, -woodCost);
                    distributeToolToSoldiers(world, WOODEN_PICKAXE, WOODEN_PICK_DUR);
                    announce(world, leader,
                        "Soldiers, take your pickaxes. We mine for stone!", TextFormatting.YELLOW);
                } else {
                    announce(world, leader,
                        "Not enough wood for pickaxes. We mine bare-handed.", TextFormatting.RED);
                }
                startDigShaft(world, leader);
                phase = Phase.M_DIGGING;
                break;
            }

            case M_DIGGING: {
                // Detect early shaft cancellation (liquid hit, hole detected, etc.)
                if (shaftProjectId != null
                        && com.yourname.intelligentmobs.task.ShaftProject.getProject(shaftProjectId) == null) {
                    shaftProjectId = null;
                    if (!swordsGiven && clan.getResource(Clan.RESOURCE_STONE) < 200) {
                        announce(world, leader,
                            "The shaft collapsed too soon. We retreat and scout for more resources.",
                            TextFormatting.YELLOW);
                        timerTicks = 30 * 20; // 30-second timeout for return
                        phase = Phase.M_CANCELLED_RETURN;
                        break;
                    }
                }

                int x = clan.getSoldiers().size() + 1;
                int stone = clan.getResource(Clan.RESOURCE_STONE);
                int wood  = clan.getResource(Clan.RESOURCE_WOOD);

                if (!stonePicsGiven && stone >= x * 3) {
                    int stoneCost = clan.getSoldiers().size() * 3;
                    int woodCost  = clan.getSoldiers().size() * 2;
                    if (stone >= stoneCost && wood >= woodCost) {
                        clan.addResource(Clan.RESOURCE_STONE, -stoneCost);
                        clan.addResource(Clan.RESOURCE_WOOD,  -woodCost);
                        distributeToolToSoldiers(world, STONE_PICKAXE, STONE_PICK_DUR);
                        announce(world, leader,
                            "Soldiers, upgrade to stone pickaxes. Mine faster!", TextFormatting.AQUA);
                        stonePicsGiven = true;
                    }
                }

                if (stonePicsGiven && !swordsGiven && stone >= x * 2) {
                    int stoneCost = x * 2;
                    int woodCost  = x;
                    if (stone >= stoneCost && wood >= woodCost) {
                        clan.addResource(Clan.RESOURCE_STONE, -stoneCost);
                        clan.addResource(Clan.RESOURCE_WOOD,  -woodCost);
                        distributeWeaponToSoldiersAndLeader(world, leader, STONE_SWORD, STONE_SWORD_DUR);
                        announce(world, leader,
                            "Stone swords for everyone! We are ready for war.", TextFormatting.RED);
                        swordsGiven = true;
                        finish();
                    }
                }
                break;
            }

            case M_CANCELLED_RETURN: {
                // Wait for soldiers' GOTO return tasks to complete, then re-explore
                timerTicks -= 20;
                boolean allBack = allSoldiersReturned(world);
                if (allBack || timerTicks <= 0) {
                    // Reset mining flags so the next shaft attempt starts fresh
                    stonePicsGiven = false;
                    swordsGiven    = false;
                    shaftProjectId = null;
                    // Clear tree memory so scouting picks a fresh direction
                    clan.setLocationMemory("trees", null);
                    announce(world, leader,
                        "We regroup on the surface. Time to scout for more timber.",
                        TextFormatting.GREEN);
                    phase = Phase.W_SCOUTING;
                }
                break;
            }

            case DONE:
                finish();
                break;
        }
    }

    // =========================================================================
    // Wood-branch actions
    // =========================================================================

    private void startExplore(World world) {
        cancelActiveOrders();
        String orderID = clanName + "_Day0_Explore";
        ExploreOrder exploreOrder = new ExploreOrder(orderID, clan);
        exploreOrder.initializeOrder(world);
        if (!CommandOrder.ACTIVE_ORDERS.containsKey(clanName)) {
            CommandOrder.ACTIVE_ORDERS.put(clanName, new ArrayList<>());
        }
        CommandOrder.ACTIVE_ORDERS.get(clanName).add(exploreOrder);
    }

    private void assignGotoTrees(World world, EntityLeaderBase leader) {
        BlockPos treesPos = clan.getLocationMemory("trees");
        if (treesPos == null || leader == null) return;
        BlockPos ground = world.getTopSolidOrLiquidBlock(new BlockPos(treesPos.getX(), 0, treesPos.getZ()));
        gotoTreesDest = ground;
        // Order the captain to navigate there; leader follows captain
        EntitySoldierBase captain = findCaptainLeaderFollows(world, leader);
        if (captain != null) {
            captain.setLeaderAssignedPosition(ground);
            captain.setLeaderAssignedAction(LeaderAction.FOLLOW);
        }
    }

    private void startGetWood(World world) {
        cancelActiveOrders();
        clearCaptainNavOrders(world); // captain must not wander between tree blocks
        int allSoldiers = clan.getSoldiers().size();
        if (allSoldiers == 0) return;
        String orderID = clanName + "_Day0_GetWood";
        GetWoodOrder woodOrder = new GetWoodOrder(orderID, clan, allSoldiers);
        woodOrder.initializeOrder(world);
        if (!CommandOrder.ACTIVE_ORDERS.containsKey(clanName)) {
            CommandOrder.ACTIVE_ORDERS.put(clanName, new ArrayList<>());
        }
        CommandOrder.ACTIVE_ORDERS.get(clanName).add(woodOrder);
    }

    private void startReturn(World world) {
        cancelActiveOrders();
        List<Integer> allIDs = new ArrayList<>();
        for (UUID soldierUUID : clan.getSoldiers()) {
            for (Entity e : world.loadedEntityList) {
                if (e.getUniqueID().equals(soldierUUID) && e instanceof EntitySoldierBase) {
                    allIDs.add(((EntitySoldierBase) e).getSoldierID());
                    break;
                }
            }
        }
        if (allIDs.isEmpty()) return;
        String orderID = clanName + "_Day0_Return";
        ReturnOrder returnOrder = new ReturnOrder(orderID, clan, allIDs);
        returnOrder.initializeOrder(world);
        if (!CommandOrder.ACTIVE_ORDERS.containsKey(clanName)) {
            CommandOrder.ACTIVE_ORDERS.put(clanName, new ArrayList<>());
        }
        CommandOrder.ACTIVE_ORDERS.get(clanName).add(returnOrder);
    }

    // =========================================================================
    // Mining-branch actions
    // =========================================================================

    private void startDigShaft(World world, EntityLeaderBase leader) {
        if (leader == null) return;
        clearCaptainNavOrders(world); // captain must not navigate away between shaft blocks
        BlockPos startPos = leader.getPosition();
        List<UUID> shaftSoldiers = new ArrayList<>(clan.getSoldiers());

        if (shaftSoldiers.isEmpty()) return;

        ShaftProject project = new ShaftProject(
            world, clan, startPos, EnumFacing.NORTH, 40, shaftSoldiers
        );
        shaftProjectId = project.getProjectId();
        for (UUID soldierUUID : shaftSoldiers) {
            ShaftDigTask task = new ShaftDigTask(project.getProjectId(), soldierUUID);
            SingleBlockTask.assignTask(soldierUUID, task);
        }
        IntelligentMobsMod.logger.info(
            "Day0Plan: digshaft started for " + clanName +
            " with " + shaftSoldiers.size() + " soldiers at " + startPos
        );
    }

    private void distributeToolToSoldiers(World world, String toolId, int durability) {
        for (UUID soldierUUID : clan.getSoldiers()) {
            for (Entity e : world.loadedEntityList) {
                if (e.getUniqueID().equals(soldierUUID) && e instanceof EntitySoldierBase) {
                    EntitySoldierBase s = (EntitySoldierBase) e;
                    s.setTool(toolId);
                    s.setToolDurability(durability);
                    break;
                }
            }
        }
        IntelligentMobsMod.logger.info(
            "Day0Plan: distributed " + toolId + " (dur=" + durability +
            ") to " + clan.getSoldiers().size() + " soldiers of " + clanName
        );
    }

    private void distributeWeaponToSoldiersAndLeader(World world, EntityLeaderBase leader,
                                                      String weaponId, int durability) {
        // Soldiers
        for (UUID soldierUUID : clan.getSoldiers()) {
            for (Entity e : world.loadedEntityList) {
                if (e.getUniqueID().equals(soldierUUID) && e instanceof EntitySoldierBase) {
                    EntitySoldierBase s = (EntitySoldierBase) e;
                    s.setWeapon(weaponId);
                    s.setWeaponDurability(durability);
                    break;
                }
            }
        }
        // Leader
        if (leader != null) {
            leader.setWeapon(weaponId);
            leader.setWeaponDurability(durability);
        }
        IntelligentMobsMod.logger.info(
            "Day0Plan: distributed " + weaponId + " to all of " + clanName
        );
    }

    // =========================================================================
    // Scout logic (mirrors CommandOrder "scout" case)
    // =========================================================================

    private void performScout(World world, EntityLeaderBase leader) {
        if (leader == null) return;
        BlockPos center = leader.getPosition();
        int cx = center.getX(), cy = center.getY(), cz = center.getZ();

        AxisAlignedBB scanBB = new AxisAlignedBB(
            cx - SCOUT_RADIUS, cy - SCOUT_Y_RANGE, cz - SCOUT_RADIUS,
            cx + SCOUT_RADIUS, cy + SCOUT_Y_RANGE, cz + SCOUT_RADIUS
        );
        List<EntityVillager> villagers     = world.getEntitiesWithinAABB(EntityVillager.class, scanBB);
        int                  villagerCount = villagers.size();
        long vSumX = 0, vSumZ = 0;
        for (EntityVillager v : villagers) { vSumX += (int) v.posX; vSumZ += (int) v.posZ; }

        int treeCount = 0; long treeSumX = 0, treeSumZ = 0;
        int doorCount  = 0; long doorSumX = 0, doorSumZ = 0;
        int baseCount  = 0; long baseSumX = 0, baseSumZ = 0;

        int yMin = Math.max(0,   cy - SCOUT_Y_RANGE);
        int yMax = Math.min(255, cy + SCOUT_Y_RANGE);
        for (int chunkX = (cx - SCOUT_RADIUS) >> 4; chunkX <= (cx + SCOUT_RADIUS) >> 4; chunkX++) {
            for (int chunkZ = (cz - SCOUT_RADIUS) >> 4; chunkZ <= (cz + SCOUT_RADIUS) >> 4; chunkZ++) {
                Chunk chunk = world.getChunkProvider().getLoadedChunk(chunkX, chunkZ);
                if (chunk == null) continue;
                ExtendedBlockStorage[] secs = chunk.getBlockStorageArray();
                int xStart = Math.max(chunkX << 4, cx - SCOUT_RADIUS);
                int xEnd   = Math.min((chunkX << 4) + 15, cx + SCOUT_RADIUS);
                int zStart = Math.max(chunkZ << 4, cz - SCOUT_RADIUS);
                int zEnd   = Math.min((chunkZ << 4) + 15, cz + SCOUT_RADIUS);
                for (int x = xStart; x <= xEnd; x += 3) {
                    for (int z = zStart; z <= zEnd; z += 3) {
                        for (int sec = yMin >> 4; sec <= yMax >> 4; sec++) {
                            if (sec >= secs.length || secs[sec] == null) continue;
                            int ysMin = Math.max(yMin, sec << 4);
                            int ysMax = Math.min(yMax, (sec << 4) + 15);
                            for (int y = ysMin; y <= ysMax; y++) {
                                Block block = chunk.getBlockState(x, y, z).getBlock();
                                if (block == Blocks.LOG || block == Blocks.LOG2) {
                                    boolean leaves = false;
                                    for (int ly = y + 1; ly <= Math.min(255, y + 10); ly++) {
                                        Block ab = chunk.getBlockState(x, ly, z).getBlock();
                                        if (ab == Blocks.LEAVES || ab == Blocks.LEAVES2) { leaves = true; break; }
                                    }
                                    if (leaves) { treeCount++; treeSumX += x; treeSumZ += z; }
                                } else if (block instanceof BlockDoor) {
                                    doorCount++; doorSumX += x; doorSumZ += z;
                                } else if (block == Blocks.CHEST || block == Blocks.FURNACE
                                        || block == Blocks.LIT_FURNACE
                                        || block == Blocks.CRAFTING_TABLE || block == Blocks.BED) {
                                    baseCount++; baseSumX += x; baseSumZ += z;
                                }
                            }
                        }
                    }
                }
            }
        }

        boolean hasVillage = villagerCount >= 2 || doorCount >= 4;
        if (treeCount >= 3) {
            clan.setLocationMemory("trees",
                new BlockPos((int)(treeSumX / treeCount), cy, (int)(treeSumZ / treeCount)));
        }
        if (hasVillage) {
            clan.setLocationMemory("village", villagerCount >= 2
                ? new BlockPos((int)(vSumX / villagerCount), cy, (int)(vSumZ / villagerCount))
                : new BlockPos((int)(doorSumX / doorCount), cy, (int)(doorSumZ / doorCount)));
        }
        if (!hasVillage && baseCount >= 2) {
            clan.setLocationMemory("base",
                new BlockPos((int)(baseSumX / baseCount), cy, (int)(baseSumZ / baseCount)));
        }
        IntelligentMobsMod.logger.info(
            "Day0Plan scout: " + clanName + " found " + treeCount + " trees, village=" + hasVillage
        );
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void cancelActiveOrders() {
        List<Order> orders = CommandOrder.ACTIVE_ORDERS.get(clanName);
        if (orders != null) {
            for (Order o : orders) o.cancelOrder();
            orders.clear();
        }
        for (UUID soldierUUID : clan.getSoldiers()) {
            SingleBlockTask.removeTask(soldierUUID);
        }
    }

    private void finish() {
        ACTIVE_PLANS.remove(clanName);
        DONE_CLANS.add(clanName);
        IntelligentMobsMod.logger.info("Day0Plan finished for " + clanName);
    }

    private EntityLeaderBase findLeader(World world) {
        for (Entity e : world.loadedEntityList) {
            if (e.getUniqueID().equals(clan.getLeaderUUID()) && e instanceof EntityLeaderBase)
                return (EntityLeaderBase) e;
        }
        return null;
    }

    /**
     * Finds all un-merged captains in the clan, merges all but the largest under
     * the captain with the most soldiers, and points the leader's formation at them.
     * Returns the effective captain, or null if none found.
     */
    private EntitySoldierBase consolidateToOneCaptain(World world, EntityLeaderBase leader) {
        List<EntitySoldierBase> captains = new ArrayList<>();
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase) {
                EntitySoldierBase s = (EntitySoldierBase) e;
                if (s.isCaptain() && clanName.equals(s.getClanName()) && !s.isMergedCaptain()) {
                    captains.add(s);
                }
            }
        }
        if (captains.isEmpty()) return null;
        if (captains.size() == 1) {
            EntitySoldierBase cap = captains.get(0);
            leader.setFormationCaptainUUID(cap.getUniqueID());
            return cap;
        }
        // Pick captain with the most soldiers
        EntitySoldierBase best = null;
        int bestCount = -1;
        for (EntitySoldierBase cap : captains) {
            int count = countSoldiersUnder(world, cap.getUniqueID());
            if (count > bestCount) { bestCount = count; best = cap; }
        }
        if (best == null) best = captains.get(0);
        for (EntitySoldierBase cap : captains) {
            if (cap != best) cap.mergeSquadInto(best);
        }
        leader.setFormationCaptainUUID(best.getUniqueID());
        return best;
    }

    private int countSoldiersUnder(World world, UUID captainUUID) {
        int count = 0;
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase) {
                EntitySoldierBase s = (EntitySoldierBase) e;
                if (!s.isCaptain() && captainUUID.equals(s.getCaptainUUID())) count++;
            }
        }
        return count;
    }

    /** Returns the captain entity the leader is currently following. */
    private EntitySoldierBase findCaptainLeaderFollows(World world, EntityLeaderBase leader) {
        UUID captUUID = leader != null ? leader.getFormationCaptainUUID() : null;
        if (captUUID == null) captUUID = effectiveCaptainUUID;
        if (captUUID == null) return null;
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase && e.getUniqueID().equals(captUUID))
                return (EntitySoldierBase) e;
        }
        return null;
    }

    /**
     * Clears leaderAssignedPosition/Action for every un-merged clan captain so
     * EntityAIExecuteLeaderOrder doesn't fire between work-task completions.
     */
    private void clearCaptainNavOrders(World world) {
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase) {
                EntitySoldierBase s = (EntitySoldierBase) e;
                if (s.isCaptain() && clanName.equals(s.getClanName()) && s.getCaptainUUID() == null) {
                    s.setLeaderAssignedPosition(null);
                    s.setLeaderAssignedAction(null);
                }
            }
        }
    }

    /** Returns true once every soldier has finished their return GOTO task. */
    private boolean allSoldiersReturned(World world) {
        for (UUID uuid : clan.getSoldiers()) {
            if (SingleBlockTask.getTaskForSoldier(uuid) != null) return false;
        }
        return true;
    }

    private void announce(World world, EntityLeaderBase leader, String message, TextFormatting color) {
        String full = color + "[" + clanName + " Leader]: " + TextFormatting.WHITE + message;
        net.minecraft.util.text.TextComponentString text =
            new net.minecraft.util.text.TextComponentString(full);
        for (EntityPlayer player : world.playerEntities) {
            if (leader == null || player.getDistance(leader) <= 64.0) {
                player.sendMessage(text);
            }
        }
    }
}
