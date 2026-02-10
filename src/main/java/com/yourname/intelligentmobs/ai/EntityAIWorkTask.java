package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.handler.StuckProtocol;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import com.yourname.intelligentmobs.util.PathfindingHelper;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

public class EntityAIWorkTask extends EntityAIBase {
    private final EntitySoldierBase entity;
    private final World world;
    private SingleBlockTask currentTask;
    private int workTimer;
    private int requiredWorkTime;
    private static final int DEFAULT_WORK_TIME = 40;
    private boolean blockValidated = false;
    private BlockPos currentCheckpoint;

    public EntityAIWorkTask(EntitySoldierBase entity) {
        this.entity = entity;
        this.world = entity.world;
        this.setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (entity.getAttackTarget() != null) {
            return false;
        }

        currentTask = SingleBlockTask.getTaskForSoldier(entity.getUniqueID());
        return currentTask != null && !currentTask.isCompleted();
    }

    @Override
    public void startExecuting() {
        workTimer = 0;
        requiredWorkTime = DEFAULT_WORK_TIME;
        blockValidated = false;
        currentCheckpoint = null;
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (entity.getAttackTarget() != null) {
            return false;
        }

        // Check if task was externally removed (e.g., by higher priority order)
        SingleBlockTask assignedTask = SingleBlockTask.getTaskForSoldier(entity.getUniqueID());
        if (currentTask != null && assignedTask == null) {
            // Task was removed externally, immediately abort
            IntelligentMobsMod.logger.info("Soldier " + entity.getSoldierID() + " breaking out of task (higher priority order)");
            currentTask = null;
            return false;
        }

        // Check alert conditions
        if (currentTask != null && currentTask.hasAlert() && checkAlertCondition(currentTask)) {
            IntelligentMobsMod.logger.info("Task abandoned due to alert condition (ID: " + currentTask.getConditionId() + ")");
            SingleBlockTask.removeTask(entity.getUniqueID());
            return false;
        }

        return currentTask != null && !currentTask.isCompleted();
    }

    @Override
    public void updateTask() {
        if (currentTask == null) return;

        BlockPos targetPos = currentTask.getPosition();

        entity.getLookHelper().setLookPosition(
            targetPos.getX() + 0.5,
            targetPos.getY() + 0.5,
            targetPos.getZ() + 0.5,
            10.0F,
            (float) entity.getVerticalFaceSpeed()
        );

        double distanceSq = entity.getDistanceSq(targetPos);

        // Tree tasks get 1 block longer breaking range (5 blocks instead of 4)
        boolean isTreeTask = currentTask.getTaskType() == SingleBlockTask.TASK_TYPE_TREE;
        double maxDistanceSq = isTreeTask ? 25.0D : 16.0D; // 5^2 = 25, 4^2 = 16

        if (distanceSq > maxDistanceSq) {
            // Use lightweight checkpoint pathfinding for long distances
            currentCheckpoint = PathfindingHelper.navigateWithCheckpoints(
                entity,
                targetPos,
                currentCheckpoint,
                1.0D
            );
            workTimer = 0;
            blockValidated = false;
        } else {
            entity.getNavigator().clearPath();

            // Validate block on first tick at location
            if (!blockValidated) {
                if (!validateBlock(targetPos)) {
                    // Block validation failed, abandon task
                    currentTask.setCompleted(true);
                    SingleBlockTask.removeTask(entity.getUniqueID());
                    return;
                }
                blockValidated = true;

                // Calculate work time based on blocks involved
                IBlockState currentState = world.getBlockState(targetPos);
                Block currentBlock = currentState.getBlock();
                Block targetBlock = currentTask.getTargetBlock();

                // If current is air or target is air, instant break
                if (currentBlock == Blocks.AIR || targetBlock == Blocks.AIR || targetBlock == null) {
                    requiredWorkTime = 0;
                } else {
                    // TODO: Future implementation - lookup block break time in HashMap
                    // TODO: Multiply by tool multiplier (default 1.0)
                    requiredWorkTime = DEFAULT_WORK_TIME;
                }
            }

            workTimer++;

            // Show break particles every 10 ticks (only if actually breaking)
            if (requiredWorkTime > 0 && workTimer % 10 == 0) {
                IBlockState currentState = world.getBlockState(targetPos);
                if (currentState.getBlock() != Blocks.AIR) {
                    world.playEvent(2001, targetPos, Block.getStateId(currentState));
                }
            }

            if (workTimer >= requiredWorkTime) {
                performWork(targetPos, currentTask.getTargetBlock());
                currentTask.setCompleted(true);
                SingleBlockTask.removeTask(entity.getUniqueID());
            }
        }
    }

    private void performWork(BlockPos pos, Block targetBlock) {
        IBlockState currentState = world.getBlockState(pos);
        Block currentBlock = currentState.getBlock();

        world.setBlockToAir(pos);
        world.playEvent(2001, pos, Block.getStateId(currentState));

        if (targetBlock != null && targetBlock != Blocks.AIR) {
            world.setBlockState(pos, targetBlock.getDefaultState());
        }

        // Notify stuck protocol that block was broken
        StuckProtocol.onBlockBroken(entity, world);

        // Apply resource changes if specified
        if (currentTask != null && currentTask.getResourceID() >= 0) {
            Clan clan = entity.getClan();
            if (clan != null) {
                int resourceID = currentTask.getResourceID();
                int resourceChange = currentTask.getResourceChange();
                clan.addResource(resourceID, resourceChange);
                IntelligentMobsMod.logger.info(
                    clan.getClanName() + " gained " + resourceChange +
                    " of resource " + resourceID + " (now: " + clan.getResource(resourceID) + ")"
                );
            }
        }
    }

    @Override
    public void resetTask() {
        entity.getNavigator().clearPath();
        workTimer = 0;
        blockValidated = false;
        currentCheckpoint = null;
    }

    private boolean validateBlock(BlockPos pos) {
        Block expectedBlock = currentTask.getExpectedBlock();

        // If no expected block specified, skip validation
        if (expectedBlock == null) {
            return true;
        }

        IBlockState currentState = world.getBlockState(pos);
        Block actualBlock = currentState.getBlock();

        // Check if actual block matches expected
        if (actualBlock != expectedBlock) {
            IntelligentMobsMod.logger.warn(
                "Block validation failed at " + pos +
                ". Expected: " + expectedBlock.getRegistryName() +
                ", Found: " + actualBlock.getRegistryName()
            );
            return false;
        }

        return true;
    }

    private boolean checkAlertCondition(SingleBlockTask task) {
        int conditionId = task.getConditionId();
        int parameter = task.getConditionParameter();

        switch (conditionId) {
            case 1: // Player proximity check
                return isPlayerNearby(parameter);
            // TODO: Add more condition types as needed
            default:
                return false;
        }
    }

    private boolean isPlayerNearby(int radius) {
        List<EntityPlayer> players = world.getEntitiesWithinAABB(
            EntityPlayer.class,
            entity.getEntityBoundingBox().grow(radius, radius, radius)
        );
        return !players.isEmpty();
    }
}
