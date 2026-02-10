package com.yourname.intelligentmobs.order;

import com.yourname.intelligentmobs.IntelligentMobsMod;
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

    @Override
    public void initializeOrder(World world) {
        // Find leader position
        EntityLeaderBase leader = null;
        for (Entity entity : world.loadedEntityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                leader = (EntityLeaderBase) entity;
                break;
            }
        }

        if (leader == null) {
            IntelligentMobsMod.logger.warn("ReturnOrder: Leader not found for " + clan.getClanName());
            completed = true;
            return;
        }

        BlockPos leaderPos = leader.getPosition();

        // Assign each soldier a task to navigate near the leader
        for (Integer soldierID : soldierIDs) {
            // Find soldier by ID
            EntitySoldierBase soldier = findSoldierByID(world, soldierID);
            if (soldier == null) {
                IntelligentMobsMod.logger.warn("ReturnOrder: Soldier " + soldierID + " not found");
                continue;
            }

            // Check if soldier is already within 10 blocks of leader
            double distance = soldier.getDistance(leader);
            if (distance <= 10.0) {
                // Already close enough
                assignedSoldiers.add(soldier.getUniqueID());
                continue;
            }

            // Navigate to leader - we'll use AI pathfinding, not block tasks
            // For now, just use navigator directly (more efficient than block tasks for movement)
            boolean pathSet = soldier.getNavigator().tryMoveToEntityLiving(leader, 1.0D);
            assignedSoldiers.add(soldier.getUniqueID());

            IntelligentMobsMod.logger.info(
                clan.getClanName() + " Soldier " + soldier.getSoldierID() +
                " returning to leader (distance: " + String.format("%.1f", distance) +
                ", path set: " + pathSet + ")"
            );
        }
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
        // Find leader
        EntityLeaderBase leader = null;
        for (Entity entity : world.loadedEntityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                leader = (EntityLeaderBase) entity;
                break;
            }
        }

        if (leader == null) {
            completed = true;
            return;
        }

        boolean allReturned = true;
        for (UUID soldierUUID : assignedSoldiers) {
            for (Entity entity : world.loadedEntityList) {
                if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                    EntitySoldierBase soldier = (EntitySoldierBase) entity;
                    double distance = soldier.getDistance(leader);

                    if (distance > 10.0) {
                        // Still too far, keep navigating
                        boolean hasPath = !soldier.getNavigator().noPath();

                        // If no path or path failed, try setting it again
                        if (!hasPath) {
                            boolean pathSet = soldier.getNavigator().tryMoveToEntityLiving(leader, 1.0D);

                            // If pathfinding fails and soldier is very far (>100 blocks), teleport them closer
                            if (!pathSet && distance > 100.0) {
                                IntelligentMobsMod.logger.warn(
                                    "ReturnOrder: Soldier " + soldier.getSoldierID() +
                                    " too far (" + String.format("%.1f", distance) + " blocks), teleporting closer"
                                );
                                // Teleport to a position 20 blocks away from leader in current direction
                                double dx = (soldier.posX - leader.posX) / distance;
                                double dz = (soldier.posZ - leader.posZ) / distance;
                                soldier.setPositionAndUpdate(
                                    leader.posX + dx * 20,
                                    leader.posY,
                                    leader.posZ + dz * 20
                                );
                            }
                        }

                        allReturned = false;
                    }
                    break;
                }
            }
        }

        completed = allReturned;
    }

    @Override
    public boolean isComplete() {
        return completed;
    }

    @Override
    public void cancelOrder() {
        // Clear navigation paths and tasks for all assigned soldiers
        for (UUID soldierUUID : assignedSoldiers) {
            SingleBlockTask.removeTask(soldierUUID);
        }
        assignedSoldiers.clear();
        soldierIDs.clear();
        completed = true;
        IntelligentMobsMod.logger.info("ReturnOrder cancelled for " + clan.getClanName());
    }

    @Override
    public boolean isAssignedToSoldier(int soldierID) {
        return soldierIDs.contains(soldierID);
    }
}
