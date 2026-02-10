package com.yourname.intelligentmobs.order;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Order: Soldiers stay within 5 blocks of leader for protection
 * High priority order that supersedes other pathfinding
 */
public class ProtectOrder extends Order {
    private List<Integer> soldierIDs; // Soldier IDs (integers)
    private static final double PROTECT_RADIUS = 5.0;

    public ProtectOrder(String orderID, Clan clan, List<Integer> soldierIDs) {
        super(orderID, clan, soldierIDs.size(), Order.PRIORITY_CRITICAL);
        this.soldierIDs = new ArrayList<>(soldierIDs);
    }

    @Override
    public void initializeOrder(World world) {
        // Find leader position
        EntityLeaderBase leader = findLeader(world);
        if (leader == null) {
            IntelligentMobsMod.logger.warn("ProtectOrder: Leader not found for " + clan.getClanName());
            completed = true;
            return;
        }

        // Assign each soldier to protect the leader
        for (Integer soldierID : soldierIDs) {
            EntitySoldierBase soldier = findSoldierByID(world, soldierID);
            if (soldier == null) {
                IntelligentMobsMod.logger.warn("ProtectOrder: Soldier " + soldierID + " not found");
                continue;
            }

            assignedSoldiers.add(soldier.getUniqueID());

            IntelligentMobsMod.logger.info(
                clan.getClanName() + " Soldier " + soldier.getSoldierID() +
                " assigned to protect leader (distance: " +
                String.format("%.1f", soldier.getDistance(leader)) + ")"
            );
        }
    }

    @Override
    public void updateOrder(World world) {
        // Find leader
        EntityLeaderBase leader = findLeader(world);
        if (leader == null) {
            completed = true;
            return;
        }

        boolean allProtecting = true;
        for (UUID soldierUUID : assignedSoldiers) {
            for (Entity entity : world.loadedEntityList) {
                if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                    EntitySoldierBase soldier = (EntitySoldierBase) entity;
                    double distance = soldier.getDistance(leader);

                    // Keep soldiers within 5 blocks of leader
                    if (distance > PROTECT_RADIUS) {
                        // Too far, navigate back to leader
                        boolean hasPath = !soldier.getNavigator().noPath();

                        // If no path or path failed, set new path to leader
                        if (!hasPath) {
                            soldier.getNavigator().tryMoveToEntityLiving(leader, 1.2D); // Fast movement
                        }

                        allProtecting = false;
                    } else {
                        // Within range, face threats but stay close
                        // Clear path so soldier can fight nearby threats
                        if (soldier.getAttackTarget() == null) {
                            // No target, make sure we have a path to leader if needed
                            if (distance > PROTECT_RADIUS * 0.8) {
                                soldier.getNavigator().tryMoveToEntityLiving(leader, 1.0D);
                            }
                        }
                        // If soldier has attack target, let them fight (AI will handle it)
                    }
                    break;
                }
            }
        }

        // This order never completes - must be cancelled manually or when leader dies
        // Check if leader is still alive
        if (leader.isDead) {
            completed = true;
        }
    }

    @Override
    public boolean isComplete() {
        return completed;
    }

    @Override
    public void cancelOrder() {
        // Clear navigation paths for all assigned soldiers
        for (UUID soldierUUID : assignedSoldiers) {
            SingleBlockTask.removeTask(soldierUUID);
        }
        assignedSoldiers.clear();
        soldierIDs.clear();
        completed = true;
        IntelligentMobsMod.logger.info("ProtectOrder cancelled for " + clan.getClanName());
    }

    @Override
    public boolean isAssignedToSoldier(int soldierID) {
        return soldierIDs.contains(soldierID);
    }

    private EntityLeaderBase findLeader(World world) {
        for (Entity entity : world.loadedEntityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                return (EntityLeaderBase) entity;
            }
        }
        return null;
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
}
