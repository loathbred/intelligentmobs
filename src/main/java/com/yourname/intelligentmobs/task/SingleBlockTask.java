package com.yourname.intelligentmobs.task;

import net.minecraft.block.Block;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SingleBlockTask {
    private static Map<UUID, SingleBlockTask> soldierTasks = new HashMap<>();

    // Task types
    public static final int TASK_TYPE_NORMAL = 0;
    public static final int TASK_TYPE_TREE = 1;
    public static final int TASK_TYPE_GOTO = 2; // Navigate to position without breaking anything

    private BlockPos position;
    private Block expectedBlock;  // Block expected to be at position before breaking
    private Block targetBlock;    // Block to place after breaking (null/air = leave as air)
    private boolean completed;
    private int taskType;         // Task type for specialized behavior

    // Queue of additional positions to process after the primary position
    private Deque<BlockPos> queuedPositions;

    // Alert system - abandon task if condition is met
    private boolean alert;
    private int conditionId;      // 1 = player radius check, etc.
    private int conditionParameter; // For radius check, this is the radius in blocks

    // Resource tracking - add resources when block is broken
    private int resourceID;       // Which resource to add (e.g., 1 for wood)
    private int resourceChange;   // Amount to add (can be negative)

    public SingleBlockTask(BlockPos position, Block targetBlock) {
        this(position, null, targetBlock, false, 0, 0, -1, 0, TASK_TYPE_NORMAL);
    }

    public SingleBlockTask(BlockPos position, Block expectedBlock, Block targetBlock) {
        this(position, expectedBlock, targetBlock, false, 0, 0, -1, 0, TASK_TYPE_NORMAL);
    }

    public SingleBlockTask(BlockPos position, Block expectedBlock, Block targetBlock, boolean alert, int conditionId, int conditionParameter) {
        this(position, expectedBlock, targetBlock, alert, conditionId, conditionParameter, -1, 0, TASK_TYPE_NORMAL);
    }

    public SingleBlockTask(BlockPos position, Block expectedBlock, Block targetBlock, boolean alert, int conditionId, int conditionParameter, int resourceID, int resourceChange) {
        this(position, expectedBlock, targetBlock, alert, conditionId, conditionParameter, resourceID, resourceChange, TASK_TYPE_NORMAL);
    }

    public SingleBlockTask(BlockPos position, Block expectedBlock, Block targetBlock, boolean alert, int conditionId, int conditionParameter, int resourceID, int resourceChange, int taskType) {
        this.position = position;
        this.expectedBlock = expectedBlock;
        this.targetBlock = targetBlock;
        this.completed = false;
        this.taskType = taskType;
        this.alert = alert;
        this.conditionId = conditionId;
        this.conditionParameter = conditionParameter;
        this.resourceID = resourceID;
        this.resourceChange = resourceChange;
    }

    public BlockPos getPosition() {
        return position;
    }

    public Block getExpectedBlock() {
        return expectedBlock;
    }

    public Block getTargetBlock() {
        return targetBlock;
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public boolean hasAlert() {
        return alert;
    }

    public int getConditionId() {
        return conditionId;
    }

    public int getConditionParameter() {
        return conditionParameter;
    }

    public int getResourceID() {
        return resourceID;
    }

    public int getResourceChange() {
        return resourceChange;
    }

    public int getTaskType() {
        return taskType;
    }

    /** Add a position to the back of the queue. Called during task setup. */
    public void queueBlock(BlockPos pos) {
        if (queuedPositions == null) queuedPositions = new ArrayDeque<>();
        queuedPositions.add(pos);
    }

    /** True if there are more positions waiting after the current one. */
    public boolean hasQueuedBlocks() {
        return queuedPositions != null && !queuedPositions.isEmpty();
    }

    /**
     * Advance to the next queued position.
     * Called by EntityAIWorkTask after each block break instead of completing the task.
     */
    public void advanceToNextBlock() {
        if (queuedPositions != null && !queuedPositions.isEmpty()) {
            this.position = queuedPositions.poll();
        }
    }

    public static void assignTask(UUID soldierUUID, SingleBlockTask task) {
        soldierTasks.put(soldierUUID, task);
    }

    public static SingleBlockTask getTaskForSoldier(UUID soldierUUID) {
        return soldierTasks.get(soldierUUID);
    }

    public static void removeTask(UUID soldierUUID) {
        soldierTasks.remove(soldierUUID);
    }

    public static void clearAllTasks() {
        soldierTasks.clear();
    }

    public static java.util.Map<UUID, SingleBlockTask> getAllTasks() {
        return soldierTasks;
    }
}
