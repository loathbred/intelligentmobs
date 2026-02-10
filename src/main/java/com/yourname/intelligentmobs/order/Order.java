package com.yourname.intelligentmobs.order;

import com.yourname.intelligentmobs.clan.Clan;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Base class for orders - high-level commands made up of atomic tasks
 */
public abstract class Order {
    // Priority levels - higher number = higher priority
    public static final int PRIORITY_LOW = 1;
    public static final int PRIORITY_NORMAL = 5;
    public static final int PRIORITY_HIGH = 10;
    public static final int PRIORITY_CRITICAL = 100; // Return order

    protected String orderID;
    protected Clan clan;
    protected List<UUID> assignedSoldiers;
    protected int allottedSoldiers;
    protected boolean completed;
    protected int priority;

    public Order(String orderID, Clan clan, int allottedSoldiers, int priority) {
        this.orderID = orderID;
        this.clan = clan;
        this.allottedSoldiers = allottedSoldiers;
        this.assignedSoldiers = new ArrayList<>();
        this.completed = false;
        this.priority = priority;
    }

    /**
     * Initialize and assign the order to soldiers
     */
    public abstract void initializeOrder(World world);

    /**
     * Update the order's progress (called periodically)
     */
    public abstract void updateOrder(World world);

    /**
     * Check if order is complete
     */
    public abstract boolean isComplete();

    /**
     * Cancel the order and clean up
     */
    public abstract void cancelOrder();

    public String getOrderID() {
        return orderID;
    }

    public List<UUID> getAssignedSoldiers() {
        return assignedSoldiers;
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public int getPriority() {
        return priority;
    }

    public Clan getClan() {
        return clan;
    }

    /**
     * Check if a soldier (by ID) is assigned to this order
     * Subclasses should override if they track soldier IDs
     */
    public boolean isAssignedToSoldier(int soldierID) {
        return false; // Default implementation
    }

    /**
     * Check if a soldier (by UUID) is assigned to this order
     */
    public boolean isAssignedToSoldier(UUID soldierUUID) {
        return assignedSoldiers.contains(soldierUUID);
    }
}
