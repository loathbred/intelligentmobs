package com.yourname.intelligentmobs.handler;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.task.ShaftDigTask;
import com.yourname.intelligentmobs.task.ShaftProject;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

import java.util.UUID;

/**
 * Saves and loads task assignments so they persist across world reloads
 */
public class TaskPersistenceData extends WorldSavedData {
    private static final String DATA_NAME = "intelligent_mobs_tasks";

    public TaskPersistenceData() {
        super(DATA_NAME);
    }

    public TaskPersistenceData(String name) {
        super(name);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        // Load single block tasks
        if (nbt.hasKey("SingleBlockTasks", Constants.NBT.TAG_LIST)) {
            NBTTagList taskList = nbt.getTagList("SingleBlockTasks", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < taskList.tagCount(); i++) {
                NBTTagCompound taskTag = taskList.getCompoundTagAt(i);
                loadSingleBlockTask(taskTag);
            }
        }

        IntelligentMobsMod.logger.info("Loaded task persistence data");
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        // Save single block tasks
        NBTTagList taskList = new NBTTagList();
        for (java.util.Map.Entry<UUID, SingleBlockTask> entry : SingleBlockTask.getAllTasks().entrySet()) {
            NBTTagCompound taskTag = new NBTTagCompound();
            saveSingleBlockTask(entry.getKey(), entry.getValue(), taskTag);
            taskList.appendTag(taskTag);
        }
        nbt.setTag("SingleBlockTasks", taskList);

        IntelligentMobsMod.logger.info("Saved " + taskList.tagCount() + " tasks to persistence data");
        return nbt;
    }

    private void saveSingleBlockTask(UUID soldierUUID, SingleBlockTask task, NBTTagCompound tag) {
        tag.setUniqueId("SoldierUUID", soldierUUID);

        // Don't save shaft tasks - they'll be handled separately by ShaftProject
        if (task instanceof ShaftDigTask) {
            tag.setBoolean("IsShaftTask", true);
            return;
        }

        BlockPos pos = task.getPosition();
        if (pos != null) {
            tag.setInteger("PosX", pos.getX());
            tag.setInteger("PosY", pos.getY());
            tag.setInteger("PosZ", pos.getZ());
        }

        Block expectedBlock = task.getExpectedBlock();
        if (expectedBlock != null) {
            tag.setString("ExpectedBlock", expectedBlock.getRegistryName().toString());
        }

        Block targetBlock = task.getTargetBlock();
        if (targetBlock != null) {
            tag.setString("TargetBlock", targetBlock.getRegistryName().toString());
        }

        tag.setBoolean("Alert", task.hasAlert());
        tag.setInteger("ConditionId", task.getConditionId());
        tag.setInteger("ConditionParameter", task.getConditionParameter());
        tag.setInteger("ResourceID", task.getResourceID());
        tag.setInteger("ResourceChange", task.getResourceChange());
        tag.setInteger("TaskType", task.getTaskType());
    }

    private void loadSingleBlockTask(NBTTagCompound tag) {
        UUID soldierUUID = tag.getUniqueId("SoldierUUID");

        // Skip shaft tasks - they're handled by ShaftProject
        if (tag.getBoolean("IsShaftTask")) {
            return;
        }

        BlockPos pos = null;
        if (tag.hasKey("PosX")) {
            pos = new BlockPos(
                tag.getInteger("PosX"),
                tag.getInteger("PosY"),
                tag.getInteger("PosZ")
            );
        }

        Block expectedBlock = null;
        if (tag.hasKey("ExpectedBlock")) {
            expectedBlock = Block.getBlockFromName(tag.getString("ExpectedBlock"));
        }

        Block targetBlock = null;
        if (tag.hasKey("TargetBlock")) {
            targetBlock = Block.getBlockFromName(tag.getString("TargetBlock"));
        }

        boolean alert = tag.getBoolean("Alert");
        int conditionId = tag.getInteger("ConditionId");
        int conditionParameter = tag.getInteger("ConditionParameter");
        int resourceID = tag.getInteger("ResourceID");
        int resourceChange = tag.getInteger("ResourceChange");
        int taskType = tag.getInteger("TaskType");

        // Reconstruct the task
        SingleBlockTask task = new SingleBlockTask(
            pos,
            expectedBlock,
            targetBlock,
            alert,
            conditionId,
            conditionParameter,
            resourceID,
            resourceChange,
            taskType
        );

        SingleBlockTask.assignTask(soldierUUID, task);
    }

    /**
     * Get or create the persistence data for a world
     */
    public static TaskPersistenceData get(World world) {
        if (world.isRemote) {
            return null; // Client side doesn't need this
        }

        MapStorage storage = world.getMapStorage();
        TaskPersistenceData instance = (TaskPersistenceData) storage.getOrLoadData(TaskPersistenceData.class, DATA_NAME);

        if (instance == null) {
            instance = new TaskPersistenceData();
            storage.setData(DATA_NAME, instance);
        }

        return instance;
    }

    /**
     * Mark the data as dirty so it gets saved
     */
    public static void markDirty(World world) {
        TaskPersistenceData data = get(world);
        if (data != null) {
            data.markDirty();
        }
    }
}
