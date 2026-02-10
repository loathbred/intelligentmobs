package com.yourname.intelligentmobs.task;

import net.minecraft.block.Block;
import net.minecraft.util.math.BlockPos;

public class WorkTask {
    private int blockID;
    private BlockPos position;
    private Block targetBlock;
    private boolean completed;

    public WorkTask(int blockID, BlockPos position, Block targetBlock) {
        this.blockID = blockID;
        this.position = position;
        this.targetBlock = targetBlock;
        this.completed = false;
    }

    public int getBlockID() {
        return blockID;
    }

    public BlockPos getPosition() {
        return position;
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
}
