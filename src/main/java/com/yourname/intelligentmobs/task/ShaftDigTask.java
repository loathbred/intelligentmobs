package com.yourname.intelligentmobs.task;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * Task for digging a shaft column - coordinates with ShaftProject
 * Wraps SingleBlockTask but dynamically updates the target position
 */
public class ShaftDigTask extends SingleBlockTask {
    private final UUID projectId;
    private final UUID soldierUUID;
    private transient ShaftProject project; // Cached reference
    private BlockPos cachedPosition; // Cache position between calls
    private IBlockState cachedBlockState; // Cache block state BEFORE it's broken
    private BlockPos navBase; // Lowest block of current column — used as nav target so pathfinder
                              // doesn't need to reach blocks 2+ above the entity

    public ShaftDigTask(UUID projectId, UUID soldierUUID) {
        super(new BlockPos(0, 0, 0), Blocks.AIR); // Dummy position
        this.projectId = projectId;
        this.soldierUUID = soldierUUID;
        this.cachedPosition = null;
        this.cachedBlockState = null;
    }

    @Override
    public BlockPos getPosition() {
        // Return cached position while a block is being worked — do NOT query the project
        // every tick, otherwise the returned position can change mid-break.
        if (cachedPosition != null) return cachedPosition;

        if (project == null) {
            project = ShaftProject.getProject(projectId);
        }

        if (project == null || !project.isActive()) {
            return null;
        }

        // Peek at the next block (project queues are not advanced until onBlockBroken)
        BlockPos freshPos = project.getNextBlock(soldierUUID);
        if (freshPos != null) {
            // Track navBase: lowest block of the current column.
            // Same XZ as navBase → continuing upward in a bottom-up room column, keep navBase.
            // Different XZ (or first block) → new column, reset navBase to this block.
            if (navBase == null || freshPos.getX() != navBase.getX() || freshPos.getZ() != navBase.getZ()) {
                navBase = freshPos;
            }
            cachedPosition = freshPos;
            // Capture block state NOW, before EntityAIWorkTask breaks it
            World world = project.getWorld();
            if (world != null) {
                cachedBlockState = world.getBlockState(freshPos);
            }
        }

        return cachedPosition;
    }

    @Override
    public void setCompleted(boolean completed) {
        if (completed) {
            // Notify project that this block was completed
            if (project == null) {
                project = ShaftProject.getProject(projectId);
            }

            if (project != null && cachedPosition != null && cachedBlockState != null) {
                // Use cached block state (captured before the block was broken)
                project.onBlockBroken(soldierUUID, cachedPosition,
                    cachedBlockState.getBlock(), cachedBlockState);
            }

            // Reset cached position and state for next block
            cachedPosition = null;
            cachedBlockState = null;
        }

        super.setCompleted(completed);
    }

    @Override
    public boolean isCompleted() {
        // Check if project is still active
        if (project == null) {
            project = ShaftProject.getProject(projectId);
        }

        return project == null || !project.isActive();
    }

    public UUID getProjectId() {
        return projectId;
    }

    public UUID getSoldierUUID() {
        return soldierUUID;
    }

    /** Navigation target: lowest block of the current column so the pathfinder
     *  only needs to reach ground level, not blocks 2–3 above the entity. */
    public BlockPos getNavBase() {
        return navBase != null ? navBase : cachedPosition;
    }
}
