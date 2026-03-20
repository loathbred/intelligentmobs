package com.yourname.intelligentmobs.battle;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityGhoul;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.*;

/**
 * Leader battle brain. Runs every SCAN_INTERVAL ticks.
 *
 * Pipeline each tick:
 *   buildSquads()             — rebuild SquadInfo from loaded captains
 *   scanHordes()              — BFS-clump nearby ghouls into HordeInfo records
 *   consolidateNearbySquads() — merge squads within 10 blocks (weighted avg effectiveness)
 *   decideBattle()            — pick and issue orders based on horde count vs squad power
 *
 * Orders go to captain entities only; soldiers follow captains via EntityAISoldierFormation.
 * The leader is part of the "leader squad" and issues its own navigate calls.
 */
public class LeaderBattleManager {

    // =========================================================================
    // Data classes
    // =========================================================================

    public static class SquadInfo {
        /** UUID of the captain entity. Null means this is the leader's own squad. */
        public UUID captainUUID;
        /** Sum of 2 per loaded member (captain + soldiers). Leader contributes 2 to leader squad. */
        public int power;
        /** Threat-type → effectiveness multiplier. Effective power = power × effectiveness. */
        public Map<String, Float> effectiveness = new HashMap<>();
        public boolean isLeaderSquad = false;

        SquadInfo(UUID captainUUID, int power) {
            this.captainUUID = captainUUID;
            this.power = power;
            effectiveness.put(GHOUL_HORDE, DEFAULT_EFFECTIVENESS);
        }

        float getEffectiveness(String type) {
            return effectiveness.getOrDefault(type, DEFAULT_EFFECTIVENESS);
        }
    }

    public static class HordeInfo {
        /** Cheap center: average position of all ghouls in the clump. */
        public final BlockPos center;
        /** Risk = number of ghouls = their combined power. */
        public final int risk;
        public final String type;

        HordeInfo(BlockPos center, int risk, String type) {
            this.center = center;
            this.risk   = risk;
            this.type   = type;
        }
    }

    // =========================================================================
    // Constants
    // =========================================================================

    public static final String GHOUL_HORDE         = "ghoulhorde";
    private static final float DEFAULT_EFFECTIVENESS = 1.0f;
    private static final int   SOLDIER_POWER        = 1;
    private static final int   LEADER_POWER         = 1;
    /** Half-width of the ghoul scan box — gives a 60×60 footprint. */
    private static final int   SCAN_RADIUS          = 30;
    /** Max distance between ghouls to be considered part of the same clump. */
    private static final int   CLUMP_RANGE          = 4;
    /** Clumps of this size or smaller are ignored (≤2 = pairs/singles). */
    private static final int   MIN_HORDE_SIZE       = 3;
    /** Squads whose captains are within this many blocks are merged. */
    private static final int   CONSOLIDATE_RANGE    = 10;
    /** Ticks between full scan+decision cycles (20 = 1 second). */
    private static final int   SCAN_INTERVAL        = 20;
    /** Non-leader squad captains beyond this distance from the leader are leashed back. */
    private static final int   SQUAD_LEASH_RANGE    = 25;

    // =========================================================================
    // State
    // =========================================================================

    private final EntityLeaderBase leader;

    private final List<SquadInfo> squads = new ArrayList<>();
    private       SquadInfo       leaderSquad;

    private final List<HordeInfo> hordes           = new ArrayList<>();
    /** Positions of ghouls that didn't qualify for any horde (clump < MIN_HORDE_SIZE). */
    private final List<double[]>  loneGhoulPositions = new ArrayList<>();

    /** True once the first horde is detected; cleared when all hordes are gone. */
    private boolean  battleActive      = false;
    /** Last order string — prevents re-issuing the same announcement every tick. */
    private String   lastOrder         = "";
    /** Locked consolidation meeting point; null until consolidate is ordered. */
    private BlockPos consolidateTarget = null;

    // Breakthrough state — active while a single consolidated squad punches through a weak horde.
    // Planning is suspended during breakthrough; we only re-enable when the horde is gone
    // or the squad's dot-product to the horde center flips (they've crossed to the other side).
    private boolean  breakthroughActive      = false;
    private BlockPos breakthroughHordeCenter = null; // horde center at charge time
    private BlockPos breakthroughSquadOrigin = null; // squad position at charge time
    private UUID     breakthroughCaptainUUID = null; // null = leader squad

    private int scanCooldown = 0;

    // =========================================================================
    // Constructor
    // =========================================================================

    public LeaderBattleManager(EntityLeaderBase leader) {
        this.leader = leader;
    }

    // =========================================================================
    // Main update — called every tick from EntityLeaderBase.onEntityUpdate()
    // =========================================================================

    public void update(World world) {
        if (world.isRemote) return;
        if (scanCooldown > 0) { scanCooldown--; return; }
        scanCooldown = SCAN_INTERVAL;

        buildSquads(world);
        if (squads.isEmpty()) return;

        scanHordes(world);
        mergeNearbyHordes();
        absorbLoneGhouls();
        consolidateNearbySquads(world);
        leashDistantSquads(world);
        decideBattle(world);
        publishSnapshot(world);
    }

    // =========================================================================
    // 1. Build squads from loaded entities
    // =========================================================================

    private void buildSquads(World world) {
        Clan clan = getClan(world);
        if (clan == null) return;

        squads.clear();

        // Leader always heads its own squad
        SquadInfo ls = new SquadInfo(null, LEADER_POWER);
        ls.isLeaderSquad = true;
        squads.add(ls);
        leaderSquad = ls;

        // captainUUID → SquadInfo for captain-led squads
        Map<UUID, SquadInfo> captainMap = new LinkedHashMap<>();

        for (UUID soldierUUID : clan.getSoldiers()) {
            EntitySoldierBase s = findSoldier(soldierUUID, world);
            if (s == null) continue;

            if (s.isEatingDuringRetreat()) continue; // healing — don't count power

            if (s.isCaptain()) {
                if (s.isMergedCaptain() && s.getCaptainUUID() != null) {
                    // Soft-merged sub-captain: count their power toward the effective captain's squad
                    UUID effective = resolveEffectiveCaptain(s.getCaptainUUID(), world);
                    getOrCreateSquad(effective, captainMap).power += SOLDIER_POWER;
                } else {
                    // Normal independent captain
                    getOrCreateSquad(soldierUUID, captainMap).power += SOLDIER_POWER;
                }
            } else if (s.getCaptainUUID() != null) {
                // Soldier — resolve through any merged-captain chain to the effective captain
                UUID effective = resolveEffectiveCaptain(s.getCaptainUUID(), world);
                getOrCreateSquad(effective, captainMap).power += SOLDIER_POWER;
            } else {
                // Uncaptained soldier — falls under the leader
                ls.power += SOLDIER_POWER;
            }
        }
    }

    /**
     * Walk the captainUUID chain upward until we reach a non-merged captain.
     * Guards against cycles (max 8 hops).
     */
    private UUID resolveEffectiveCaptain(UUID captainUUID, World world) {
        UUID current = captainUUID;
        for (int hop = 0; hop < 8; hop++) {
            EntitySoldierBase cap = findSoldier(current, world);
            if (cap == null || !cap.isMergedCaptain() || cap.getCaptainUUID() == null) break;
            current = cap.getCaptainUUID();
        }
        return current;
    }

    private SquadInfo getOrCreateSquad(UUID captainUUID, Map<UUID, SquadInfo> captainMap) {
        return captainMap.computeIfAbsent(captainUUID, k -> {
            SquadInfo sq = new SquadInfo(k, 0);
            squads.add(sq);
            return sq;
        });
    }

    // =========================================================================
    // 2. Scan for ghoul hordes via BFS clumping
    // =========================================================================

    private void scanHordes(World world) {
        hordes.clear();
        loneGhoulPositions.clear();

        AxisAlignedBB bb = new AxisAlignedBB(
            leader.posX - SCAN_RADIUS, leader.posY - 10, leader.posZ - SCAN_RADIUS,
            leader.posX + SCAN_RADIUS, leader.posY + 10, leader.posZ + SCAN_RADIUS
        );
        List<EntityGhoul> allGhouls = world.getEntitiesWithinAABB(EntityGhoul.class, bb);

        if (allGhouls.isEmpty()) {
            if (battleActive) endBattle(world);
            return;
        }

        // Sort by distance to leader so we always seed from the closest ghoul first
        allGhouls.sort(Comparator.comparingDouble(g -> g.getDistanceSq(leader)));

        Set<EntityGhoul> unclustered = new LinkedHashSet<>(allGhouls);

        while (!unclustered.isEmpty()) {
            EntityGhoul seed = unclustered.iterator().next();
            unclustered.remove(seed);

            List<EntityGhoul> clump = new ArrayList<>();
            clump.add(seed);
            Queue<EntityGhoul> frontier = new ArrayDeque<>();
            frontier.add(seed);

            while (!frontier.isEmpty()) {
                EntityGhoul current = frontier.poll();
                // Iterate a snapshot to avoid ConcurrentModification
                for (EntityGhoul g : new ArrayList<>(unclustered)) {
                    if (current.getDistance(g) <= CLUMP_RANGE) {
                        clump.add(g);
                        unclustered.remove(g);
                        frontier.add(g);
                    }
                }
            }

            if (clump.size() < MIN_HORDE_SIZE) {
                // Track lone ghouls for the debug overlay (blue dots)
                for (EntityGhoul g : clump) loneGhoulPositions.add(new double[]{g.posX, g.posZ});
                continue;
            }

            // Cheap centre: average of all ghoul positions
            double cx = 0, cy = 0, cz = 0;
            for (EntityGhoul g : clump) { cx += g.posX; cy += g.posY; cz += g.posZ; }
            int n = clump.size();
            hordes.add(new HordeInfo(
                new BlockPos(cx / n, cy / n, cz / n),
                n,          // risk = count = power
                GHOUL_HORDE
            ));
        }

        // Battle start: assign leader to the highest-power squad and enable horde mode
        if (!battleActive && !hordes.isEmpty()) {
            battleActive       = true;
            lastOrder          = "";
            consolidateTarget  = null;
            reassignLeaderToStrongestSquad();
            activateBattleHordeMode(world);
        }
    }

    private void reassignLeaderToStrongestSquad() {
        if (squads.isEmpty()) return;
        SquadInfo strongest = squads.stream()
            .max(Comparator.comparingInt(s -> s.power))
            .orElse(leaderSquad);
        for (SquadInfo s : squads) s.isLeaderSquad = false;
        strongest.isLeaderSquad = true;
        leaderSquad = strongest;
        // Tell the leader which captain to follow via EntityAILeaderFormation
        leader.setFormationCaptainUUID(strongest.captainUUID);
    }

    /**
     * Second-pass merge: if two horde centers are within max(A.risk, B.risk) blocks of
     * each other, combine them into one (weighted-average center, summed risk).
     * Repeats until stable, same pattern as consolidateNearbySquads.
     */
    private void mergeNearbyHordes() {
        boolean merged;
        do {
            merged = false;
            // Largest horde first so big hordes absorb smaller neighbours before smaller ones merge with each other
            hordes.sort((a, b) -> b.risk - a.risk);
            outer:
            for (int i = 0; i < hordes.size(); i++) {
                for (int j = i + 1; j < hordes.size(); j++) {
                    HordeInfo a = hordes.get(i);
                    HordeInfo b = hordes.get(j);
                    double dx = a.center.getX() - b.center.getX();
                    double dz = a.center.getZ() - b.center.getZ();
                    double distSq = dx * dx + dz * dz;
                    int bigger = Math.max(a.risk, b.risk);
                    if (distSq <= (double) bigger * bigger) {
                        int total = a.risk + b.risk;
                        int cx = (a.center.getX() * a.risk + b.center.getX() * b.risk) / total;
                        int cy = (a.center.getY() * a.risk + b.center.getY() * b.risk) / total;
                        int cz = (a.center.getZ() * a.risk + b.center.getZ() * b.risk) / total;
                        hordes.set(i, new HordeInfo(new BlockPos(cx, cy, cz), total, a.type));
                        hordes.remove(j);
                        merged = true;
                        break outer;
                    }
                }
            }
        } while (merged && hordes.size() > 1);
    }

    /**
     * For each lone ghoul, find the nearest horde whose risk >= distance to it
     * (same distSq <= risk² rule as mergeNearbyHordes). Absorb it: bump risk by 1
     * and update the weighted-average center.
     */
    private void absorbLoneGhouls() {
        if (loneGhoulPositions.isEmpty() || hordes.isEmpty()) return;
        for (double[] ghoul : loneGhoulPositions) {
            int bestIdx = -1;
            double bestDistSq = Double.MAX_VALUE;
            for (int i = 0; i < hordes.size(); i++) {
                HordeInfo h = hordes.get(i);
                double dx = h.center.getX() - ghoul[0];
                double dz = h.center.getZ() - ghoul[1];
                double distSq = dx * dx + dz * dz;
                if (distSq <= (double) h.risk * h.risk && distSq < bestDistSq) {
                    bestDistSq = distSq;
                    bestIdx = i;
                }
            }
            if (bestIdx >= 0) {
                HordeInfo h = hordes.get(bestIdx);
                int total = h.risk + 1;
                int cx = (int) ((h.center.getX() * h.risk + ghoul[0]) / total);
                int cy = h.center.getY();
                int cz = (int) ((h.center.getZ() * h.risk + ghoul[1]) / total);
                hordes.set(bestIdx, new HordeInfo(new BlockPos(cx, cy, cz), total, h.type));
            }
        }
    }

    private void endBattle(World world) {
        splitAllActiveMerges(world);
        battleActive           = false;
        lastOrder              = "";
        consolidateTarget      = null;
        breakthroughActive     = false;
        breakthroughHordeCenter = null;
        breakthroughSquadOrigin = null;
        breakthroughCaptainUUID = null;
    }

    // =========================================================================
    // 3. Merge squads whose captains are within CONSOLIDATE_RANGE
    // =========================================================================

    private void consolidateNearbySquads(World world) {
        boolean merged;
        do {
            merged = false;
            outer:
            for (int i = 0; i < squads.size(); i++) {
                for (int j = i + 1; j < squads.size(); j++) {
                    if (captainDistance(squads.get(i), squads.get(j), world) <= CONSOLIDATE_RANGE) {
                        mergeInto(squads.get(i), squads.get(j), world);
                        squads.remove(j);
                        merged = true;
                        break outer;
                    }
                }
            }
        } while (merged && squads.size() > 1);
    }

    /**
     * Merge b into a. a absorbs b's power and effectiveness (weighted average).
     * Also performs an entity-level soft-merge so b's captain follows a's captain.
     */
    private void mergeInto(SquadInfo a, SquadInfo b, World world) {
        int total = a.power + b.power;
        Set<String> keys = new HashSet<>();
        keys.addAll(a.effectiveness.keySet());
        keys.addAll(b.effectiveness.keySet());
        for (String key : keys) {
            float ea = a.effectiveness.getOrDefault(key, DEFAULT_EFFECTIVENESS);
            float eb = b.effectiveness.getOrDefault(key, DEFAULT_EFFECTIVENESS);
            a.effectiveness.put(key, (ea * a.power + eb * b.power) / total);
        }
        a.power = total;
        if (b.isLeaderSquad) { a.isLeaderSquad = true; leaderSquad = a; }
        if (a.captainUUID == null) a.captainUUID = b.captainUUID;

        // Entity-level soft-merge: b's captain follows a's captain while retaining their squad.
        // Skip if either side is the leader squad (leader is EntityLeaderBase, not a captain entity).
        if (a.captainUUID != null && b.captainUUID != null) {
            EntitySoldierBase aCaptain = findSoldier(a.captainUUID, world);
            EntitySoldierBase bCaptain = findSoldier(b.captainUUID, world);
            if (aCaptain != null && bCaptain != null && !bCaptain.isMergedCaptain()) {
                bCaptain.mergeSquadInto(aCaptain);
            }
        }
    }

    /**
     * Release all soft-merged squad relationships across the whole clan.
     * Called whenever the battle manager transitions away from a consolidate order.
     */
    private void splitAllActiveMerges(World world) {
        Clan clan = getClan(world);
        if (clan == null) return;
        for (UUID soldierUUID : clan.getSoldiers()) {
            EntitySoldierBase s = findSoldier(soldierUUID, world);
            if (s != null && s.isCaptain() && !s.getMergedSubCaptains().isEmpty()) {
                s.splitAllMergedSquads();
            }
        }
    }

    private double captainDistance(SquadInfo a, SquadInfo b, World world) {
        Entity ea = (a.captainUUID == null) ? leader : findSoldier(a.captainUUID, world);
        Entity eb = (b.captainUUID == null) ? leader : findSoldier(b.captainUUID, world);
        if (ea == null || eb == null) return Double.MAX_VALUE;
        return ea.getDistance(eb);
    }

    // =========================================================================
    // 4. Battle decision
    // =========================================================================

    private void decideBattle(World world) {
        // Suspend planning while a breakthrough is in progress
        if (breakthroughActive) {
            if (!checkBreakthrough(world)) return; // still breaking through
            // Breakthrough ended — fall through to re-evaluate
        }

        int numHordes = hordes.size();
        int numSquads = squads.size();
        int clanPower = squads.stream().mapToInt(s -> s.power).sum();

        if (numHordes == 0) {
            if (!"follow".equals(lastOrder)) {
                if ("consolidate".equals(lastOrder)) splitAllActiveMerges(world);
                lastOrder = "follow";
                assignFollowFormation(getActiveSoldiers(world));
            }
            return;
        }

        if (numHordes == 1) {
            HordeInfo horde = hordes.get(0);
            float eff = leaderSquad.getEffectiveness(horde.type);

            if (horde.risk > leaderSquad.power * eff) {
                if (horde.risk > clanPower * eff) {
                    // Overwhelmed — full retreat; refresh target every scan so captains keep moving
                    if (!"retreat".equals(lastOrder)) {
                        if ("consolidate".equals(lastOrder)) splitAllActiveMerges(world);
                        lastOrder = "retreat";
                        announce(world, "They are too many! All units, fall back!", TextFormatting.RED);
                    }
                    orderRetreat(world, horde);
                } else {
                    // Clan can handle it but leader squad alone cannot — consolidate
                    if (numSquads > 1 && !"consolidate".equals(lastOrder)) {
                        lastOrder = "consolidate";
                        announce(world, "Rally to me! We face a powerful foe!", TextFormatting.YELLOW);
                        orderConsolidate(world);
                    }
                }
            } else {
                // Leader squad can handle it — engage
                if (!"engage1".equals(lastOrder)) {
                    if ("consolidate".equals(lastOrder)) splitAllActiveMerges(world);
                    lastOrder = "engage1";
                    announce(world, "Forward! Engage the horde!", TextFormatting.GREEN);
                }
                orderSquadAttack(leaderSquad, horde, world);
            }

        } else {
            // Multiple hordes
            boolean success = organizeSquadsOptimally(world);
            if (success) {
                if (!"engage_multi".equals(lastOrder)) {
                    if ("consolidate".equals(lastOrder)) splitAllActiveMerges(world);
                    lastOrder = "engage_multi";
                    announce(world, "Squads, engage your assigned targets!", TextFormatting.GREEN);
                }
            } else {
                if (numSquads > 1) {
                    if (!"consolidate".equals(lastOrder)) {
                        lastOrder = "consolidate";
                        announce(world, "We are outmatched divided! Rally together!", TextFormatting.YELLOW);
                        orderConsolidate(world);
                    }
                } else {
                    // Already one squad — charge the weakest horde and suspend planning
                    HordeInfo weakest = hordes.stream()
                        .min(Comparator.comparingInt(h -> h.risk))
                        .orElse(hordes.get(0));
                    if (!"charge_weakest".equals(lastOrder)) {
                        lastOrder = "charge_weakest";
                        announce(world, "Charge the weakest flank! Break through!", TextFormatting.RED);
                        startBreakthrough(weakest, world);
                    }
                    orderSquadAttack(leaderSquad, weakest, world);
                }
            }
        }

        // Override any healing soldier's order to retreat from their nearest horde
        overrideHealingOrders(world);
    }

    // =========================================================================
    // Orders
    // =========================================================================

    /**
     * Greedy optimal assignment: match each horde (descending risk) to the weakest
     * squad still capable of handling it (effective power >= horde risk).
     * Returns false if any horde cannot be covered.
     */
    private boolean organizeSquadsOptimally(World world) {
        if (squads.size() < hordes.size()) return false;

        List<HordeInfo> sortedHordes = new ArrayList<>(hordes);
        sortedHordes.sort((a, b) -> b.risk - a.risk); // strongest horde first

        List<SquadInfo> available = new ArrayList<>(squads);
        Map<SquadInfo, HordeInfo> assignments = new LinkedHashMap<>();

        for (HordeInfo horde : sortedHordes) {
            SquadInfo best       = null;
            float     bestEffPow = Float.MAX_VALUE;
            for (SquadInfo squad : available) {
                float effPow = squad.power * squad.getEffectiveness(horde.type);
                if (effPow >= horde.risk && effPow < bestEffPow) {
                    best       = squad;
                    bestEffPow = effPow;
                }
            }
            if (best == null) return false;
            assignments.put(best, horde);
            available.remove(best);
        }

        for (Map.Entry<SquadInfo, HordeInfo> e : assignments.entrySet()) {
            orderSquadAttack(e.getKey(), e.getValue(), world);
        }
        return true;
    }

    private void orderSquadAttack(SquadInfo squad, HordeInfo horde, World world) {
        if (squad.isLeaderSquad) {
            if (squad.captainUUID != null) {
                EntitySoldierBase captain = findSoldier(squad.captainUUID, world);
                if (captain != null) {
                    captain.setLeaderAssignedPosition(horde.center);
                    captain.setLeaderAssignedAction(LeaderAction.ATTACK);
                    // Leader follows this captain via EntityAILeaderFormation
                    leader.setFormationCaptainUUID(captain.getUniqueID());
                }
            }
            // No captain → formation AI has nothing to follow; leader acts on lower-priority AI
        } else {
            EntitySoldierBase captain = findSoldier(squad.captainUUID, world);
            if (captain != null) {
                captain.setForceReturn(false, null); // attack order cancels any hard leash
                captain.setLeaderAssignedPosition(horde.center);
                captain.setLeaderAssignedAction(LeaderAction.ATTACK);
            }
        }
    }

    /** Consolidate: all squad captains path to the centroid; leader follows its captain via formation AI. */
    private void orderConsolidate(World world) {
        if (consolidateTarget == null) {
            consolidateTarget = calcConsolidatePoint(world);
        }
        if (consolidateTarget == null) return;

        for (SquadInfo squad : squads) {
            if (squad.captainUUID == null) continue;
            EntitySoldierBase captain = findSoldier(squad.captainUUID, world);
            if (captain != null) {
                captain.setLeaderAssignedPosition(consolidateTarget);
                captain.setLeaderAssignedAction(LeaderAction.FOLLOW);
            }
        }
    }

    private BlockPos calcConsolidatePoint(World world) {
        double cx = leader.posX, cy = leader.posY, cz = leader.posZ;
        int count = 1;
        for (SquadInfo squad : squads) {
            if (squad.captainUUID == null) continue;
            EntitySoldierBase captain = findSoldier(squad.captainUUID, world);
            if (captain != null) {
                cx += captain.posX; cy += captain.posY; cz += captain.posZ;
                count++;
            }
        }
        return new BlockPos(cx / count, cy / count, cz / count);
    }

    /**
     * Every squad retreats away from the threat.
     * Each captain gets a retreat target computed from *their own* position so squads
     * move in parallel rather than all converging on a single point.
     * All clan soldiers also receive the RETREAT action so EntityAIRetreat activates on them.
     */
    private void orderRetreat(World world, HordeInfo threat) {
        // Shared direction unit vector (away from horde)
        double dx = leader.posX - threat.center.getX();
        double dz = leader.posZ - threat.center.getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 0.1) { dx = 1; dz = 0; len = 1; }
        final double ndx = dx / len, ndz = dz / len;

        // Captains: each gets a target 30 blocks away in the shared direction from *their* position
        for (SquadInfo squad : squads) {
            if (squad.captainUUID == null) continue;
            EntitySoldierBase captain = findSoldier(squad.captainUUID, world);
            if (captain != null) {
                BlockPos retreatPos = new BlockPos(
                    captain.posX + ndx * 30, captain.posY, captain.posZ + ndz * 30);
                captain.setLeaderAssignedPosition(retreatPos);
                captain.setLeaderAssignedAction(LeaderAction.RETREAT);
            }
        }

        // Propagate RETREAT to all non-captain soldiers so EntityAIRetreat activates.
        // Soldiers are oblivious to the battle plan — they just follow their captain.
        Clan clan = getClan(world);
        if (clan != null) {
            for (UUID soldierUUID : clan.getSoldiers()) {
                EntitySoldierBase soldier = findSoldier(soldierUUID, world);
                if (soldier != null && !soldier.isCaptain()) {
                    soldier.setLeaderAssignedAction(LeaderAction.RETREAT);
                }
            }
        }
    }

    // =========================================================================
    // Follow formation (idle — no hordes)
    // =========================================================================

    private void assignFollowFormation(List<EntitySoldierBase> soldiers) {
        // Only independent captains and orphaned soldiers (no captain assigned) receive
        // explicit positions. Soldiers with a captain follow them cheaply via
        // EntityAISoldierFormation and must not be given competing navigator targets.
        List<EntitySoldierBase> toAssign = new ArrayList<>();
        for (EntitySoldierBase s : soldiers) {
            if (s.getCaptainUUID() == null) toAssign.add(s);
        }
        if (toAssign.isEmpty()) return;

        float yawRad = leader.rotationYaw * (float) Math.PI / 180.0F;
        double fwdX  = -MathHelper.sin(yawRad);
        double fwdZ  =  MathHelper.cos(yawRad);
        double rightX =  fwdZ;
        double rightZ = -fwdX;

        for (int i = 0; i < toAssign.size(); i++) {
            int row     = i / 2;
            int col     = i % 2;
            double lat  = (col == 0) ? -1.5 : 1.5;
            double back = -(2.0 + row * 2.0);
            double posX = leader.posX + fwdX * back + rightX * lat;
            double posZ = leader.posZ + fwdZ * back + rightZ * lat;
            toAssign.get(i).setLeaderAssignedPosition(new BlockPos(posX, leader.posY, posZ));
            toAssign.get(i).setLeaderAssignedAction(LeaderAction.FOLLOW);
        }
    }

    // =========================================================================
    // Squad leash + horde-mode activation
    // =========================================================================

    /**
     * Pulls any non-leader squad captain back toward the leader when they drift too far.
     * Cheap horde avoidance: if the straight-line path crosses within 8 blocks of a horde
     * center, deflect the waypoint perpendicularly around it.
     */
    private static final int SOFT_LEASH_RANGE = 10; // blocks: pull back when idle and beyond this

    private void leashDistantSquads(World world) {
        if (!battleActive) return;
        for (SquadInfo squad : squads) {
            if (squad.isLeaderSquad || squad.captainUUID == null) continue;
            EntitySoldierBase captain = findSoldier(squad.captainUUID, world);
            if (captain == null) continue;

            double dist = captain.getDistance(leader);

            if (dist > SQUAD_LEASH_RANGE) {
                // Hard leash: force-return overrides chasing at priority 1
                BlockPos waypoint = calcLeashWaypoint(captain);
                captain.setForceReturn(true, waypoint);
                captain.setLeaderAssignedPosition(waypoint);
                captain.setLeaderAssignedAction(LeaderAction.FOLLOW);

            } else if (dist > SOFT_LEASH_RANGE
                    && captain.getLeaderAssignedAction() != LeaderAction.ATTACK) {
                // Soft leash: not engaging — drift back via low-priority order, no chase override
                captain.setForceReturn(false, null);
                captain.setLeaderAssignedPosition(leader.getPosition());
                captain.setLeaderAssignedAction(LeaderAction.FOLLOW);

            } else {
                // Within soft range, or actively attacking — clear hard leash
                captain.setForceReturn(false, null);
            }
        }
    }

    private BlockPos calcLeashWaypoint(EntitySoldierBase captain) {
        double tx = leader.posX, tz = leader.posZ;
        double dx = tx - captain.posX, dz = tz - captain.posZ;
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist < 0.1) return leader.getPosition();
        double ndx = dx / dist, ndz = dz / dist;

        for (HordeInfo horde : hordes) {
            // Project horde center onto the direct path
            double toHx = horde.center.getX() - captain.posX;
            double toHz = horde.center.getZ() - captain.posZ;
            double proj = toHx * ndx + toHz * ndz;
            if (proj <= 0 || proj >= dist) continue; // horde not between captain and leader

            double closestX = captain.posX + ndx * proj;
            double closestZ = captain.posZ + ndz * proj;
            double perpDist = Math.sqrt(
                (horde.center.getX() - closestX) * (horde.center.getX() - closestX) +
                (horde.center.getZ() - closestZ) * (horde.center.getZ() - closestZ)
            );
            if (perpDist > 8.0) continue; // path clears the horde

            // Deflect to the side opposite the horde
            double side = toHx * (-ndz) + toHz * ndx; // sign: which side of path the horde is on
            double perpX = (side > 0) ?  ndz : -ndz;
            double perpZ = (side > 0) ? -ndx :  ndx;
            double deflect = 8.0 - perpDist + Math.min(horde.risk, 8);
            return new BlockPos(
                closestX + perpX * deflect,
                captain.posY,
                closestZ + perpZ * deflect
            );
        }
        return leader.getPosition();
    }

    /** Ensure horde-mode target switching is on for all clan soldiers at battle start. */
    private void activateBattleHordeMode(World world) {
        Clan clan = getClan(world);
        if (clan == null) return;
        for (UUID soldierUUID : clan.getSoldiers()) {
            EntitySoldierBase soldier = findSoldier(soldierUUID, world);
            if (soldier != null) soldier.setHordeMode(true);
        }
    }

    // =========================================================================
    // Breakthrough logic
    // =========================================================================

    private void startBreakthrough(HordeInfo horde, World world) {
        breakthroughActive      = true;
        breakthroughHordeCenter = horde.center;
        breakthroughCaptainUUID = leaderSquad.captainUUID; // null = leader is the squad

        // Record squad's current position as the origin for the dot-product test
        Entity squadEntity = (breakthroughCaptainUUID == null)
            ? leader : findSoldier(breakthroughCaptainUUID, world);
        if (squadEntity != null) {
            breakthroughSquadOrigin = new BlockPos(squadEntity.posX, squadEntity.posY, squadEntity.posZ);
        } else {
            breakthroughSquadOrigin = leader.getPosition();
        }
    }

    /**
     * Returns true when the breakthrough is over (horde dead or squad passed through).
     * Clears breakthrough state when done.
     *
     * Completion criteria (checked cheaply each SCAN_INTERVAL):
     *   1. Target horde no longer appears in the latest scan (killed).
     *   2. The squad's dot-product to the horde center has flipped sign — the horde is
     *      now behind them, meaning they crossed to the other side.
     */
    private boolean checkBreakthrough(World world) {
        // --- Criterion 1: horde gone ---
        boolean hordeStillExists = false;
        for (HordeInfo h : hordes) {
            double dx = h.center.getX() - breakthroughHordeCenter.getX();
            double dz = h.center.getZ() - breakthroughHordeCenter.getZ();
            if (dx * dx + dz * dz <= CONSOLIDATE_RANGE * CONSOLIDATE_RANGE) {
                hordeStillExists = true;
                break;
            }
        }
        if (!hordeStillExists) {
            announce(world, "Horde broken! Regroup and assess!", TextFormatting.GREEN);
            breakthroughActive = false;
            lastOrder = "";
            return true;
        }

        // --- Criterion 2: squad passed through (dot-product sign flip) ---
        Entity squadEntity = (breakthroughCaptainUUID == null)
            ? leader : findSoldier(breakthroughCaptainUUID, world);
        if (squadEntity != null && breakthroughSquadOrigin != null) {
            // initialDir = horde - origin  (points from start toward horde)
            double iDx = breakthroughHordeCenter.getX() - breakthroughSquadOrigin.getX();
            double iDz = breakthroughHordeCenter.getZ() - breakthroughSquadOrigin.getZ();
            // currentDir = horde - squadNow  (points from current pos toward horde)
            double cDx = breakthroughHordeCenter.getX() - squadEntity.posX;
            double cDz = breakthroughHordeCenter.getZ() - squadEntity.posZ;
            // Negative dot product means squad is now on the far side
            if (iDx * cDx + iDz * cDz < 0) {
                announce(world, "We broke through! Secure the flank!", TextFormatting.YELLOW);
                breakthroughActive = false;
                lastOrder = "";
                return true;
            }
        }

        return false; // still breaking through
    }

    // =========================================================================
    // Healing integration
    // =========================================================================

    /**
     * For every loaded clan soldier currently eating during retreat,
     * override their leader-assigned action to RETREAT away from their nearest horde.
     * EntityAICombatHeal already handles navigation; this keeps the LeaderAction
     * consistent so other AIs (e.g. EntityAIExecuteLeaderOrder) don't fight it.
     */
    private void overrideHealingOrders(World world) {
        if (hordes.isEmpty()) return;
        Clan clan = getClan(world);
        if (clan == null) return;

        for (UUID soldierUUID : clan.getSoldiers()) {
            EntitySoldierBase soldier = findSoldier(soldierUUID, world);
            if (soldier == null || !soldier.isEatingDuringRetreat()) continue;

            // Find nearest horde to flee from
            HordeInfo nearest = null;
            double minDist = Double.MAX_VALUE;
            for (HordeInfo h : hordes) {
                double d = soldier.getDistanceSq(h.center.getX(), h.center.getY(), h.center.getZ());
                if (d < minDist) { minDist = d; nearest = h; }
            }
            if (nearest == null) continue;

            // Compute a point 15 blocks directly away from that horde
            double dx = soldier.posX - nearest.center.getX();
            double dz = soldier.posZ - nearest.center.getZ();
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len < 0.1) continue;

            BlockPos retreatPos = new BlockPos(
                soldier.posX + (dx / len) * 15,
                soldier.posY,
                soldier.posZ + (dz / len) * 15
            );
            soldier.setLeaderAssignedPosition(retreatPos);
            soldier.setLeaderAssignedAction(LeaderAction.RETREAT);
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void announce(World world, String message, TextFormatting color) {
        String full = color + "[" + leader.getClanName() + " Leader]: "
            + TextFormatting.WHITE + message;
        TextComponentString text = new TextComponentString(full);
        for (EntityPlayer player : world.playerEntities) {
            if (player.getDistance(leader) <= 64.0) player.sendMessage(text);
        }
    }

    private Clan getClan(World world) {
        return ClanManager.get(world).getClan(leader.getClanName());
    }

    private EntitySoldierBase findSoldier(UUID uuid, World world) {
        if (uuid == null) return null;
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase && e.getUniqueID().equals(uuid))
                return (EntitySoldierBase) e;
        }
        return null;
    }

    // =========================================================================
    // Public API (used by orders / commands / debug)
    // =========================================================================

    public List<EntitySoldierBase> getActiveSoldiers(World world) {
        Clan clan = getClan(world);
        if (clan == null) return Collections.emptyList();
        List<EntitySoldierBase> result = new ArrayList<>();
        for (UUID uuid : clan.getSoldiers()) {
            EntitySoldierBase s = findSoldier(uuid, world);
            if (s != null) result.add(s);
        }
        return result;
    }

    public void assignToAll(List<EntitySoldierBase> soldiers, BlockPos position, LeaderAction action) {
        for (EntitySoldierBase s : soldiers) {
            s.setLeaderAssignedPosition(position);
            s.setLeaderAssignedAction(action);
        }
    }

    public void assignToSoldier(UUID soldierUUID, BlockPos position, LeaderAction action, World world) {
        EntitySoldierBase s = findSoldier(soldierUUID, world);
        if (s != null) {
            s.setLeaderAssignedPosition(position);
            s.setLeaderAssignedAction(action);
        }
    }

    public void clearAllAssignments(World world) {
        for (EntitySoldierBase s : getActiveSoldiers(world)) {
            s.setLeaderAssignedPosition(null);
            s.setLeaderAssignedAction(null);
        }
    }

    /**
     * Called immediately when a clan soldier dies so squad power reflects the loss
     * before the next buildSquads() rebuild.
     */
    public void onSoldierDied(EntitySoldierBase soldier) {
        UUID uuid = soldier.getUniqueID();
        if (soldier.isCaptain()) {
            for (SquadInfo squad : squads) {
                if (uuid.equals(squad.captainUUID)) {
                    squad.power = Math.max(0, squad.power - SOLDIER_POWER);
                    return;
                }
            }
        }
        // Regular soldier — subtract from the squad whose captain they follow
        UUID captainUUID = soldier.getCaptainUUID();
        for (SquadInfo squad : squads) {
            boolean match = captainUUID != null
                ? captainUUID.equals(squad.captainUUID)
                : squad.captainUUID == null && squad.isLeaderSquad;
            if (match) {
                squad.power = Math.max(0, squad.power - SOLDIER_POWER);
                return;
            }
        }
        // Fallback: leader squad
        if (leaderSquad != null) leaderSquad.power = Math.max(0, leaderSquad.power - SOLDIER_POWER);
    }

    public List<SquadInfo> getSquads()      { return Collections.unmodifiableList(squads); }
    public List<HordeInfo> getHordes()      { return Collections.unmodifiableList(hordes); }
    public SquadInfo       getLeaderSquad() { return leaderSquad; }
    public boolean         isBattleActive() { return battleActive; }

    // =========================================================================
    // Debug snapshot — published after every scan for BattleMapOverlay
    // =========================================================================

    private void publishSnapshot(World world) {
        String clanName = leader.getClanName();
        if (clanName == null) return;

        List<BattleSnapshot.HordeSnap> hordeSnaps = new ArrayList<>(hordes.size());
        for (HordeInfo h : hordes)
            hordeSnaps.add(new BattleSnapshot.HordeSnap(h.center.getX(), h.center.getZ(), h.risk));

        List<BattleSnapshot.SquadSnap> squadSnaps = new ArrayList<>(squads.size());
        for (SquadInfo sq : squads) {
            double cx, cz;
            if (sq.captainUUID == null) {
                cx = leader.posX; cz = leader.posZ;
            } else {
                EntitySoldierBase cap = findSoldier(sq.captainUUID, world);
                cx = (cap != null) ? cap.posX : leader.posX;
                cz = (cap != null) ? cap.posZ : leader.posZ;
            }
            squadSnaps.add(new BattleSnapshot.SquadSnap(cx, cz, sq.power, sq.isLeaderSquad));
        }

        List<BattleSnapshot.GhoulSnap> ghoulSnaps = new ArrayList<>(loneGhoulPositions.size());
        for (double[] pos : loneGhoulPositions)
            ghoulSnaps.add(new BattleSnapshot.GhoulSnap(pos[0], pos[1]));

        BattleSnapshot.SNAPSHOTS.put(clanName, new BattleSnapshot(
            clanName, leader.posX, leader.posZ,
            hordeSnaps, squadSnaps, ghoulSnaps,
            battleActive, lastOrder
        ));
    }
}
