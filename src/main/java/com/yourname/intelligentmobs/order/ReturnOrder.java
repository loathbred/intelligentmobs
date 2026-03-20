package com.yourname.intelligentmobs.order;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.battle.LeaderAction;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Order: Soldiers pathfind back to leader within 10x10 radius
 */
public class ReturnOrder extends Order {
    private List<Integer> soldierIDs; // Soldier IDs (integers)

    public ReturnOrder(String orderID, Clan clan, List<Integer> soldierIDs) {
        super(orderID, clan, soldierIDs.size(), Order.PRIORITY_CRITICAL);
        this.soldierIDs = new ArrayList<>(soldierIDs);
    }

    private static final double ARRIVAL_DISTANCE  = 12.0;
    /** Ticks between progress checks (every 30 s). */
    private static final int    PROGRESS_INTERVAL = 30 * 20;
    /** Give up if a captain hasn't halved its distance to the leader in one interval. */
    private static final double PROGRESS_RATIO    = 0.75;

    // UUID → distance-to-leader recorded at the last progress check
    private final java.util.Map<UUID, Double> lastDistances = new java.util.HashMap<>();
    private int progressCooldown = PROGRESS_INTERVAL;

    @Override
    public void initializeOrder(World world) {
        EntityLeaderBase leader = findLeader(world);
        if (leader == null) {
            IntelligentMobsMod.logger.warn("ReturnOrder: Leader not found for " + clan.getClanName());
            completed = true;
            return;
        }

        // Cancel all active tasks for every clan soldier so nothing competes with return
        for (UUID uuid : clan.getSoldiers()) {
            SingleBlockTask.removeTask(uuid);
        }

        // Register soldiers for arrival tracking
        for (Integer soldierID : soldierIDs) {
            EntitySoldierBase soldier = findSoldierByID(world, soldierID);
            if (soldier != null) assignedSoldiers.add(soldier.getUniqueID());
        }

        // Point all un-merged captains at the leader via the formation system.
        // Soldiers follow their captain via EntityAISoldierFormation; captains
        // checkpoint-navigate via EntityAIExecuteLeaderOrder.
        BlockPos leaderPos = leader.getPosition();
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase) {
                EntitySoldierBase s = (EntitySoldierBase) e;
                if (s.isCaptain() && clan.getClanName().equals(s.getClanName())
                        && s.getCaptainUUID() == null) {
                    s.setLeaderAssignedPosition(leaderPos);
                    s.setLeaderAssignedAction(LeaderAction.FOLLOW);
                }
            }
        }

        IntelligentMobsMod.logger.info(
            "ReturnOrder initialised for " + clan.getClanName() +
            " — " + assignedSoldiers.size() + " soldiers returning to leader at " + leaderPos
        );
    }

    private EntitySoldierBase findSoldierByID(World world, int soldierID) {
        for (UUID soldierUUID : clan.getSoldiers()) {
            for (Entity entity : world.loadedEntityList) {
                if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                    EntitySoldierBase soldier = (EntitySoldierBase) entity;
                    if (soldier.getSoldierID() == soldierID) {
                        return soldier;
                    }
                }
            }
        }
        return null;
    }

    @Override
    public void updateOrder(World world) {
        EntityLeaderBase leader = findLeader(world);
        if (leader == null) { completed = true; return; }

        // Keep captain targets refreshed as the leader may have moved
        BlockPos leaderPos = leader.getPosition();
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase) {
                EntitySoldierBase s = (EntitySoldierBase) e;
                if (s.isCaptain() && clan.getClanName().equals(s.getClanName())
                        && s.getCaptainUUID() == null) {
                    s.setLeaderAssignedPosition(leaderPos);
                    s.setLeaderAssignedAction(LeaderAction.FOLLOW);
                }
            }
        }

        // Progress check: every PROGRESS_INTERVAL ticks, compare each captain's
        // current distance to the leader against the last recorded distance.
        // If a captain hasn't closed the gap by PROGRESS_RATIO (e.g. still >75% of
        // old distance away), they're stuck — clear their navigate order so they
        // stop clustering at an obstacle and the order can finish.
        progressCooldown -= 20;
        if (progressCooldown <= 0) {
            progressCooldown = PROGRESS_INTERVAL;
            for (Entity e : world.loadedEntityList) {
                if (!(e instanceof EntitySoldierBase)) continue;
                EntitySoldierBase s = (EntitySoldierBase) e;
                if (!s.isCaptain() || !clan.getClanName().equals(s.getClanName())
                        || s.getCaptainUUID() != null) continue;

                double currentDist = s.getDistance(leader);
                if (currentDist <= ARRIVAL_DISTANCE) continue; // already there

                Double prev = lastDistances.get(s.getUniqueID());
                if (prev != null && currentDist > prev * PROGRESS_RATIO) {
                    // No meaningful progress — give up navigating, stand in place
                    s.setLeaderAssignedPosition(null);
                    s.setLeaderAssignedAction(null);
                    IntelligentMobsMod.logger.info(
                        "ReturnOrder: captain " + s.getUniqueID() + " stuck (dist " +
                        String.format("%.1f", currentDist) + " vs prev " +
                        String.format("%.1f", prev) + "), releasing navigate order");
                } else {
                    lastDistances.put(s.getUniqueID(), currentDist);
                }
            }
        }

        // Order is complete when all independent captains are within arrival distance
        // OR have had their navigate order cleared (stuck/obstacle).
        boolean anyPending = false;
        for (Entity e : world.loadedEntityList) {
            if (!(e instanceof EntitySoldierBase)) continue;
            EntitySoldierBase s = (EntitySoldierBase) e;
            if (!s.isCaptain()) continue;
            if (!clan.getClanName().equals(s.getClanName())) continue;
            if (s.getCaptainUUID() != null) continue;
            // Still pending: has a navigate order AND hasn't arrived
            if (s.getLeaderAssignedPosition() != null && s.getDistance(leader) > ARRIVAL_DISTANCE) {
                anyPending = true;
                break;
            }
        }

        if (!anyPending) {
            clearCaptainOrders(world);
            completed = true;
        }
    }

    @Override
    public boolean isComplete() {
        return completed;
    }

    @Override
    public void cancelOrder() {
        for (UUID soldierUUID : assignedSoldiers) {
            SingleBlockTask.removeTask(soldierUUID);
        }
        assignedSoldiers.clear();
        soldierIDs.clear();
        completed = true;
        IntelligentMobsMod.logger.info("ReturnOrder cancelled for " + clan.getClanName());
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private EntityLeaderBase findLeader(World world) {
        for (Entity e : world.loadedEntityList) {
            if (e.getUniqueID().equals(clan.getLeaderUUID()) && e instanceof EntityLeaderBase)
                return (EntityLeaderBase) e;
        }
        return null;
    }

    /** Clears the navigate order from all un-merged clan captains. */
    private void clearCaptainOrders(World world) {
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase) {
                EntitySoldierBase s = (EntitySoldierBase) e;
                if (s.isCaptain() && clan.getClanName().equals(s.getClanName())
                        && s.getCaptainUUID() == null) {
                    s.setLeaderAssignedPosition(null);
                    s.setLeaderAssignedAction(null);
                }
            }
        }
    }

    @Override
    public boolean isAssignedToSoldier(int soldierID) {
        return soldierIDs.contains(soldierID);
    }
}
