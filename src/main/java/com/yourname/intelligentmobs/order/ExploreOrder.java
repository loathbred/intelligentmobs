package com.yourname.intelligentmobs.order;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.battle.LeaderAction;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Order: Leader wanders 50 blocks in a random direction, then performs a scout scan.
 *
 * Phase 1 – WANDERING: Assign a GOTO task to the leader pointing to a random position
 *   50 blocks away. Timeout after 30 seconds if the leader doesn't arrive.
 *
 * Phase 2 – SCOUTING: Run the standard 80-block scout scan and announce findings.
 *   Results are stored in the clan's location memory.
 */
public class ExploreOrder extends Order {

    private static final int WANDER_DISTANCE = 50;
    private static final int WANDER_TIMEOUT  = 30;  // update calls × 20 ticks = 600 ticks (~30 s)
    private static final int SCOUT_RADIUS    = 80;
    private static final int SCOUT_Y_RANGE   = 10;

    /** Coarse 32-block grid cells already scouted, keyed by clan name. */
    private static final Map<String, Set<Long>> EXPLORED_CELLS = new HashMap<>();
    private static final int CELL_SIZE = 32;

    private enum Phase { WANDERING }

    private Phase   phase = Phase.WANDERING;
    private int     wanderTicks = 0;
    private boolean initialized = false;
    private UUID    captainUUID = null; // captain the leader follows
    private BlockPos destPos    = null; // navigation destination

    public ExploreOrder(String orderID, Clan clan) {
        super(orderID, clan, 0, Order.PRIORITY_NORMAL);
    }

    // =========================================================================
    // Lifecycle
    // =========================================================================

    @Override
    public void initializeOrder(World world) {
        EntityLeaderBase leader = findLeader(world);
        if (leader == null) {
            IntelligentMobsMod.logger.warn("ExploreOrder: leader not found for " + clan.getClanName());
            completed = true;
            return;
        }

        BlockPos leaderPos = leader.getPosition();

        // Try to pick a direction toward unexplored, non-desolate terrain
        Set<Long> exploredCells = EXPLORED_CELLS.getOrDefault(clan.getClanName(), java.util.Collections.emptySet());
        boolean inDesolate = isDesolateBiome(world.getBiome(leaderPos));
        double escapeAngle = inDesolate ? getBiomeEscapeAngle(world, leaderPos) : -1.0;

        double chosenAngle = world.rand.nextDouble() * Math.PI * 2.0;
        int destX = 0, destZ = 0;
        boolean foundFresh = false;

        for (int attempt = 0; attempt < 8; attempt++) {
            double tryAngle;
            if (attempt == 0 && escapeAngle >= 0) {
                // First try: escape the desolate biome with slight variance
                tryAngle = escapeAngle + (world.rand.nextDouble() - 0.5) * (Math.PI / 4.0);
            } else {
                tryAngle = attempt == 0 ? chosenAngle : world.rand.nextDouble() * Math.PI * 2.0;
            }
            int tryX = leaderPos.getX() + (int) (Math.cos(tryAngle) * WANDER_DISTANCE);
            int tryZ = leaderPos.getZ() + (int) (Math.sin(tryAngle) * WANDER_DISTANCE);
            long cell = packCell(Math.floorDiv(tryX, CELL_SIZE), Math.floorDiv(tryZ, CELL_SIZE));
            if (!exploredCells.contains(cell)) {
                chosenAngle = tryAngle;
                destX = tryX;
                destZ = tryZ;
                foundFresh = true;
                break;
            }
            if (!foundFresh) { destX = tryX; destZ = tryZ; } // fallback: least-bad
        }

        // Find ground level at destination
        BlockPos destGround = world.getTopSolidOrLiquidBlock(new BlockPos(destX, 0, destZ));
        destPos = destGround;

        // Find the captain the leader follows and order them to navigate there.
        // The leader follows the captain via EntityAILeaderFormation, so the
        // whole group navigates to the destination without needing EntityAIWorkTask.
        EntitySoldierBase captain = findCaptainLeaderFollows(world, leader);
        if (captain != null) {
            captainUUID = captain.getUniqueID();
            captain.setLeaderAssignedPosition(destGround);
            captain.setLeaderAssignedAction(LeaderAction.FOLLOW);
        } else {
            // No captain found — mark complete so Day0Plan re-scouts immediately
            IntelligentMobsMod.logger.warn("ExploreOrder: no captain found for " + clan.getClanName() + ", skipping wander");
            completed = true;
            return;
        }

        phase        = Phase.WANDERING;
        wanderTicks  = 0;
        initialized  = true;

        String direction = getDirection(leaderPos.getX(), leaderPos.getZ(), destX, destZ);
        String msg;
        if (inDesolate && escapeAngle >= 0) {
            msg = "This land is barren. Moving toward " + direction + " to find better ground.";
        } else if (inDesolate) {
            msg = "Surrounded by desolate land. Scouting toward " + direction + " regardless.";
        } else if (!foundFresh) {
            msg = "All nearby ground has been scouted. Revisiting " + direction + ".";
        } else {
            msg = "Scouting unexplored terrain to " + direction + ".";
        }
        announce(world, msg, TextFormatting.AQUA);
        IntelligentMobsMod.logger.info("ExploreOrder: leader heading to " + destGround);
    }

    @Override
    public void updateOrder(World world) {
        if (!initialized) return;

        switch (phase) {
            case WANDERING: {
                wanderTicks++;
                EntityLeaderBase leader = findLeader(world);
                if (leader == null) { completed = true; return; }

                // Re-assert every update so the battle manager's assignFollowFormation
                // cannot override the captain's explore destination.
                EntitySoldierBase captain = findCaptain(world);
                if (captain != null && destPos != null) {
                    captain.setLeaderAssignedPosition(destPos);
                    captain.setLeaderAssignedAction(LeaderAction.FOLLOW);
                }

                // Check if the captain has arrived near the destination
                boolean arrived = false;
                if (destPos != null && captain != null) {
                    double dx = captain.posX - (destPos.getX() + 0.5);
                    double dz = captain.posZ - (destPos.getZ() + 0.5);
                    arrived = (dx * dx + dz * dz) <= 100.0; // within 10 blocks
                }

                if (arrived || wanderTicks >= WANDER_TIMEOUT) {
                    // Scout from the captain's actual position — the leader may not
                    // have kept up yet, so using leader.getPosition() would scan the
                    // wrong area.
                    BlockPos scoutCenter = captain != null ? captain.getPosition() : leader.getPosition();
                    performScout(world, scoutCenter, leader);
                    completed = true; // scout is synchronous — done immediately
                }
                break;
            }
            default:
                completed = true;
        }
    }

    @Override
    public boolean isComplete() { return completed; }

    @Override
    public void cancelOrder() {
        // Cancel leader GOTO if still wandering
        EntityLeaderBase leader = null;
        // We can't access world here; cancel is best-effort
        completed = true;
        IntelligentMobsMod.logger.info("ExploreOrder cancelled for " + clan.getClanName());
    }

    // =========================================================================
    // Scout logic (mirrors CommandOrder "scout" case)
    // =========================================================================

    private void performScout(World world, BlockPos center, EntityLeaderBase leader) {
        int cx = center.getX(), cy = center.getY(), cz = center.getZ();

        // Scan entities for villagers
        AxisAlignedBB scanBB = new AxisAlignedBB(
            cx - SCOUT_RADIUS, cy - SCOUT_Y_RANGE, cz - SCOUT_RADIUS,
            cx + SCOUT_RADIUS, cy + SCOUT_Y_RANGE, cz + SCOUT_RADIUS
        );
        List<EntityVillager> villagers    = world.getEntitiesWithinAABB(EntityVillager.class, scanBB);
        int                  villagerCount = villagers.size();
        long villageSumX = 0, villageSumZ = 0;
        for (EntityVillager v : villagers) {
            villageSumX += (int) v.posX;
            villageSumZ += (int) v.posZ;
        }

        // Block accumulators
        int treeCount = 0; long treeSumX = 0, treeSumZ = 0;
        int doorCount  = 0; long doorSumX  = 0, doorSumZ  = 0;
        int baseCount  = 0; long baseSumX  = 0, baseSumZ  = 0;

        int yMin   = Math.max(0,   cy - SCOUT_Y_RANGE);
        int yMax   = Math.min(255, cy + SCOUT_Y_RANGE);
        int secMin = yMin >> 4;
        int secMax = yMax >> 4;

        int chunkXMin = (cx - SCOUT_RADIUS) >> 4;
        int chunkXMax = (cx + SCOUT_RADIUS) >> 4;
        int chunkZMin = (cz - SCOUT_RADIUS) >> 4;
        int chunkZMax = (cz + SCOUT_RADIUS) >> 4;

        for (int chunkX = chunkXMin; chunkX <= chunkXMax; chunkX++) {
            for (int chunkZ = chunkZMin; chunkZ <= chunkZMax; chunkZ++) {
                Chunk chunk = world.getChunkProvider().getLoadedChunk(chunkX, chunkZ);
                if (chunk == null) continue;

                ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
                int xStart = Math.max(chunkX << 4, cx - SCOUT_RADIUS);
                int xEnd   = Math.min((chunkX << 4) + 15, cx + SCOUT_RADIUS);
                int zStart = Math.max(chunkZ << 4, cz - SCOUT_RADIUS);
                int zEnd   = Math.min((chunkZ << 4) + 15, cz + SCOUT_RADIUS);

                for (int x = xStart; x <= xEnd; x += 3) {
                    for (int z = zStart; z <= zEnd; z += 3) {
                        for (int sec = secMin; sec <= secMax; sec++) {
                            if (sec >= sections.length || sections[sec] == null) continue;
                            int ySecMin = Math.max(yMin, sec << 4);
                            int ySecMax = Math.min(yMax, (sec << 4) + 15);

                            for (int y = ySecMin; y <= ySecMax; y++) {
                                Block block = chunk.getBlockState(x, y, z).getBlock();

                                if (block == Blocks.LOG || block == Blocks.LOG2) {
                                    boolean hasLeaves = false;
                                    for (int ly = y + 1; ly <= Math.min(255, y + 10); ly++) {
                                        Block above = chunk.getBlockState(x, ly, z).getBlock();
                                        if (above == Blocks.LEAVES || above == Blocks.LEAVES2) {
                                            hasLeaves = true;
                                            break;
                                        }
                                    }
                                    if (hasLeaves) { treeCount++; treeSumX += x; treeSumZ += z; }
                                } else if (block instanceof BlockDoor) {
                                    doorCount++; doorSumX += x; doorSumZ += z;
                                } else if (block == Blocks.CHEST || block == Blocks.FURNACE
                                        || block == Blocks.LIT_FURNACE
                                        || block == Blocks.CRAFTING_TABLE
                                        || block == Blocks.BED) {
                                    baseCount++; baseSumX += x; baseSumZ += z;
                                }
                            }
                        }
                    }
                }
            }
        }

        boolean hasVillage = villagerCount >= 2 || doorCount >= 4;

        List<String> findings = new ArrayList<>();

        if (treeCount >= 3) {
            BlockPos treePos = new BlockPos((int)(treeSumX / treeCount), cy, (int)(treeSumZ / treeCount));
            clan.setLocationMemory("trees", treePos);
            findings.add("trees to the " + getDirection(cx, cz, treePos.getX(), treePos.getZ()));
        }
        if (hasVillage) {
            BlockPos villagePos = villagerCount >= 2
                ? new BlockPos((int)(villageSumX / villagerCount), cy, (int)(villageSumZ / villagerCount))
                : new BlockPos((int)(doorSumX / doorCount), cy, (int)(doorSumZ / doorCount));
            clan.setLocationMemory("village", villagePos);
            findings.add("a village to the " + getDirection(cx, cz, villagePos.getX(), villagePos.getZ()));
        }
        if (!hasVillage && baseCount >= 2) {
            BlockPos basePos = new BlockPos((int)(baseSumX / baseCount), cy, (int)(baseSumZ / baseCount));
            clan.setLocationMemory("base", basePos);
            findings.add("a settlement to the " + getDirection(cx, cz, basePos.getX(), basePos.getZ()));
        }

        String announcement = findings.isEmpty()
            ? "I see nothing of note nearby."
            : "I see: " + String.join(", ", findings) + ".";

        announce(world, announcement, TextFormatting.GOLD);

        IntelligentMobsMod.logger.info("ExploreOrder scout complete for " + clan.getClanName()
            + ": " + (findings.isEmpty() ? "nothing found" : String.join(", ", findings)));

        // Mark current cell as explored so future ExploreOrders avoid it
        int gridX = Math.floorDiv(center.getX(), CELL_SIZE);
        int gridZ = Math.floorDiv(center.getZ(), CELL_SIZE);
        EXPLORED_CELLS.computeIfAbsent(clan.getClanName(), k -> new HashSet<>()).add(packCell(gridX, gridZ));
    }

    // =========================================================================
    // Utilities
    // =========================================================================

    private EntityLeaderBase findLeader(World world) {
        for (Entity e : world.loadedEntityList) {
            if (e.getUniqueID().equals(clan.getLeaderUUID()) && e instanceof EntityLeaderBase)
                return (EntityLeaderBase) e;
        }
        return null;
    }

    /** Returns the captain entity stored in {@code captainUUID}. */
    private EntitySoldierBase findCaptain(World world) {
        if (captainUUID == null) return null;
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase && e.getUniqueID().equals(captainUUID))
                return (EntitySoldierBase) e;
        }
        return null;
    }

    /** Returns the captain the leader is currently following via formation AI. */
    private EntitySoldierBase findCaptainLeaderFollows(World world, EntityLeaderBase leader) {
        UUID captUUID = leader.getFormationCaptainUUID();
        if (captUUID == null) return null;
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase && e.getUniqueID().equals(captUUID))
                return (EntitySoldierBase) e;
        }
        return null;
    }

    /** Packs a coarse grid cell coordinate into a long for the explored-cells set. */
    private static long packCell(int gridX, int gridZ) {
        return ((long) (gridX + 100000) << 32) | ((gridZ + 100000) & 0xFFFFFFFFL);
    }

    /**
     * Returns true for biomes that typically have no trees.
     * Uses name-based matching to avoid dependency on exact field names.
     */
    private static boolean isDesolateBiome(net.minecraft.world.biome.Biome biome) {
        if (biome == null) return false;
        String name = biome.getBiomeName().toLowerCase();
        return name.contains("ocean")   || name.contains("desert")
            || name.contains("river")   || name.contains("beach")
            || name.contains("mesa")    || name.contains("badlands")
            || name.contains("ice")     || name.contains("frozen")
            || name.contains("mushroom")|| name.equals("sky")
            || name.equals("hell")      || name.equals("void");
    }

    /**
     * Samples 8 compass directions at 25 blocks and returns the angle of the
     * first direction whose destination biome is not desolate. Returns -1 if all
     * directions are desolate (leader completely surrounded).
     */
    private static double getBiomeEscapeAngle(World world, BlockPos leaderPos) {
        for (int i = 0; i < 8; i++) {
            double angle = (i / 8.0) * Math.PI * 2.0;
            int tx = leaderPos.getX() + (int) (Math.cos(angle) * 25);
            int tz = leaderPos.getZ() + (int) (Math.sin(angle) * 25);
            if (!isDesolateBiome(world.getBiome(new BlockPos(tx, 64, tz)))) {
                return angle;
            }
        }
        return -1.0;
    }

    /** Returns a compass direction string from (fromX,fromZ) toward (toX,toZ). */
    private static String getDirection(int fromX, int fromZ, int toX, int toZ) {
        int dx = toX - fromX;
        int dz = toZ - fromZ;
        if (Math.abs(dx) < 5 && Math.abs(dz) < 5) return "here";
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        if (angle < 0) angle += 360.0;
        if (angle < 22.5 || angle >= 337.5) return "the north";
        if (angle < 67.5)  return "the northeast";
        if (angle < 112.5) return "the east";
        if (angle < 157.5) return "the southeast";
        if (angle < 202.5) return "the south";
        if (angle < 247.5) return "the southwest";
        if (angle < 292.5) return "the west";
        return "the northwest";
    }
}
