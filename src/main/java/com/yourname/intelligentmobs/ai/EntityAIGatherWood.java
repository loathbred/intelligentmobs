package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Example AI Task: Gather wood resources for the clan
 * 
 * This task makes soldiers:
 * 1. Find nearby logs
 * 2. Path to them
 * 3. Break them
 * 4. Add the drops to clan inventory
 * 
 * Usage in EntitySoldierBase.initEntityAI():
 *   this.tasks.addTask(3, new EntityAIGatherWood(this));
 */
public class EntityAIGatherWood extends EntityAIBase {
    private final EntitySoldierBase entity;
    private final World world;
    private BlockPos targetLog;
    private int breakingProgress;
    private int timeAttemptingCurrentLog; // Track how long we've been trying this tree
    private java.util.Set<BlockPos> failedLogs; // Trees we couldn't break

    private static final int SEARCH_RADIUS = 16;
    private static final int BREAK_TIME = 60; // 3 seconds
    private static final int STUCK_TIMEOUT = 60; // 3 seconds - give up if stuck

    public EntityAIGatherWood(EntitySoldierBase entity) {
        this.entity = entity;
        this.world = entity.world;
        this.failedLogs = new java.util.HashSet<>();
        this.setMutexBits(3); // Bits for movement and looking
    }
    
    @Override
    public boolean shouldExecute() {
        // Only execute if part of a clan
        Clan clan = entity.getClan();
        if (clan == null) {
            return false;
        }
        
        // Only gather if clan needs wood resources
        if (clan.getResource(Clan.RESOURCE_WOOD) >= 200) {
            return false;
        }
        
        // Don't execute too often - only every 5 seconds
        if (entity.getRNG().nextInt(100) != 0) {
            return false;
        }
        
        // Try to find a log to harvest
        targetLog = findNearbyLog();
        return targetLog != null;
    }
    
    @Override
    public void startExecuting() {
        breakingProgress = 0;
        timeAttemptingCurrentLog = 0;
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (targetLog == null) {
            return false;
        }

        // Stop if block was destroyed by something else
        IBlockState state = world.getBlockState(targetLog);
        if (state.getBlock() != Blocks.LOG && state.getBlock() != Blocks.LOG2) {
            return false;
        }

        // STUCK TIMEOUT: Give up after 3 seconds and try next tree
        if (timeAttemptingCurrentLog >= STUCK_TIMEOUT) {
            // Mark this tree as failed and find a new one
            failedLogs.add(targetLog);
            targetLog = findNearbyLog(); // Try to find another tree

            if (targetLog != null) {
                // Reset counters for new tree
                breakingProgress = 0;
                timeAttemptingCurrentLog = 0;
                return true; // Continue with new tree
            } else {
                return false; // No more trees available
            }
        }

        return true;
    }
    
    @Override
    public void updateTask() {
        if (targetLog == null) return;

        // Track total time attempting this tree (for stuck detection)
        timeAttemptingCurrentLog++;

        // Look at the target
        entity.getLookHelper().setLookPosition(
            targetLog.getX() + 0.5,
            targetLog.getY() + 0.5,
            targetLog.getZ() + 0.5,
            10.0F,
            (float) entity.getVerticalFaceSpeed()
        );

        double distanceSq = entity.getDistanceSq(targetLog);

        if (distanceSq > 4.0D) {
            // Move towards the log
            entity.getNavigator().tryMoveToXYZ(
                targetLog.getX() + 0.5,
                targetLog.getY(),
                targetLog.getZ() + 0.5,
                1.0D
            );
            breakingProgress = 0; // Reset progress while moving
        } else {
            // Stop moving and break the block
            entity.getNavigator().clearPath();
            breakingProgress++;

            // Visual feedback (optional - you could add block damage)
            if (breakingProgress % 10 == 0) {
                world.playEvent(2001, targetLog, Block.getStateId(world.getBlockState(targetLog)));
            }

            // Break the block after enough time
            if (breakingProgress >= BREAK_TIME) {
                harvestLog(targetLog);
                resetTask();
            }
        }
    }
    
    @Override
    public void resetTask() {
        targetLog = null;
        breakingProgress = 0;
        timeAttemptingCurrentLog = 0;
        entity.getNavigator().clearPath();

        // Clear failed logs list periodically (after task completes)
        // This allows retrying trees later if they become accessible
        if (failedLogs.size() > 20) {
            failedLogs.clear();
        }
    }

    /**
     * Find a nearby log block to harvest
     * Skips logs that we previously failed to break
     */
    private BlockPos findNearbyLog() {
        BlockPos entityPos = entity.getPosition();

        // Search in a cube around the entity
        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int y = -4; y <= 4; y++) {
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    BlockPos checkPos = entityPos.add(x, y, z);

                    // Skip logs we've already failed to break
                    if (failedLogs.contains(checkPos)) {
                        continue;
                    }

                    IBlockState state = world.getBlockState(checkPos);
                    Block block = state.getBlock();

                    // Check if it's a log
                    if (block == Blocks.LOG || block == Blocks.LOG2) {
                        // Make sure we can path to it
                        if (entity.getNavigator().getPathToPos(checkPos) != null) {
                            return checkPos;
                        }
                    }
                }
            }
        }

        return null;
    }
    
    /**
     * Harvest a log and add it to clan inventory
     */
    private void harvestLog(BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        
        // Get the item that would drop
        ItemStack drop = new ItemStack(block, 1, block.damageDropped(state));
        
        // Add to clan inventory
        Clan clan = entity.getClan();
        if (clan != null) {
            clan.addItem(drop);
            clan.addResource(Clan.RESOURCE_WOOD, 2); // 2 wood resources per log
        }
        
        // Remove the block from the world
        world.setBlockToAir(pos);
        
        // Play break sound
        world.playEvent(2001, pos, Block.getStateId(state));
    }
}
