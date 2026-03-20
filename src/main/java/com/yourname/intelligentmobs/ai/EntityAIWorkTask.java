package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import com.yourname.intelligentmobs.util.PathfindingHelper;
import com.yourname.intelligentmobs.util.ToolHelper;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

import java.util.*;

public class EntityAIWorkTask extends EntityAIBase {
    private final net.minecraft.entity.monster.EntityMob entity;
    private final World world;
    private SingleBlockTask currentTask;
    private int workTimer;
    private int requiredWorkTime;
    private static final int DEFAULT_WORK_TIME = 40;
    private boolean blockValidated = false;
    private BlockPos currentCheckpoint;
    private BlockPos lastWaypointTarget; // Tracks which waypoint we last navigated toward; reset triggers checkpoint clear
    private BlockPos lastBreakPos; // Tracks crack animation position so we can clear it
    private int noBreakTimer = 0; // Ticks at ore block without a break (only active when currentBlockIsOre)
    private boolean currentBlockIsOre = false; // Set at validation time; gates the stall timer
    private static final int ORE_GIVE_UP_TICKS = 60; // 3 seconds

    // Global block break times (in ticks, 20 ticks = 1 second)
    private static final Map<Block, Integer> BLOCK_BREAK_TIMES = new HashMap<>();

    static {
        // Stone and variants: 1.5 seconds (30 ticks)
        BLOCK_BREAK_TIMES.put(Blocks.STONE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.COBBLESTONE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.GRAVEL, 30);
        BLOCK_BREAK_TIMES.put(Blocks.SANDSTONE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.RED_SANDSTONE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.NETHERRACK, 30);
        BLOCK_BREAK_TIMES.put(Blocks.END_STONE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.OBSIDIAN, 30);

        // Ores: 1.5 seconds (30 ticks)
        BLOCK_BREAK_TIMES.put(Blocks.COAL_ORE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.IRON_ORE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.GOLD_ORE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.DIAMOND_ORE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.EMERALD_ORE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.REDSTONE_ORE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.LAPIS_ORE, 30);
        BLOCK_BREAK_TIMES.put(Blocks.QUARTZ_ORE, 30);

        // Dirt / soft: 0.5 seconds (10 ticks)
        BLOCK_BREAK_TIMES.put(Blocks.DIRT, 10);
        BLOCK_BREAK_TIMES.put(Blocks.GRASS, 10);
        BLOCK_BREAK_TIMES.put(Blocks.SAND, 10);
        BLOCK_BREAK_TIMES.put(Blocks.GRAVEL, 10);
        BLOCK_BREAK_TIMES.put(Blocks.SOUL_SAND, 10);
        BLOCK_BREAK_TIMES.put(Blocks.CLAY, 10);

        // Wood logs: 1.5 seconds (30 ticks)
        BLOCK_BREAK_TIMES.put(Blocks.LOG,  30);
        BLOCK_BREAK_TIMES.put(Blocks.LOG2, 30);

        // Plants: insta-break (1 tick)
        BLOCK_BREAK_TIMES.put(Blocks.TALLGRASS,        1);
        BLOCK_BREAK_TIMES.put(Blocks.YELLOW_FLOWER,    1);
        BLOCK_BREAK_TIMES.put(Blocks.RED_FLOWER,       1);
        BLOCK_BREAK_TIMES.put(Blocks.DOUBLE_PLANT,     1);
        BLOCK_BREAK_TIMES.put(Blocks.BROWN_MUSHROOM,   1);
        BLOCK_BREAK_TIMES.put(Blocks.RED_MUSHROOM,     1);
        BLOCK_BREAK_TIMES.put(Blocks.WHEAT,            1);
        BLOCK_BREAK_TIMES.put(Blocks.CARROTS,          1);
        BLOCK_BREAK_TIMES.put(Blocks.POTATOES,         1);
        BLOCK_BREAK_TIMES.put(Blocks.BEETROOTS,        1);
    }

    public EntityAIWorkTask(net.minecraft.entity.monster.EntityMob entity) {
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
        lastWaypointTarget = null;
        noBreakTimer = 0;
        currentBlockIsOre = false;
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
            IntelligentMobsMod.logger.info("Entity " + entity.getUniqueID() + " breaking out of task (higher priority order)");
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

        // For shaft tasks, position might be null when waiting for other soldiers
        if (targetPos == null) {
            // Wait in place
            entity.getNavigator().clearPath();
            return;
        }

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

        // If target is directly overhead and we're horizontally adjacent, treat as in-range.
        // performWork uses setBlockToAir so no real arm-reach check is needed.
        double hDistSq = entity.getDistanceSq(targetPos.getX(), entity.posY, targetPos.getZ());
        if (hDistSq <= 9.0D && targetPos.getY() > (int) entity.posY) {
            distanceSq = 0;
        }

        if (distanceSq > maxDistanceSq) {
            BlockPos navTarget = targetPos;
            if (currentTask instanceof com.yourname.intelligentmobs.task.ShaftDigTask) {
                // Workers navigate to an air block adjacent to the column at the entity's Y level,
                // so the pathfinder always targets a walkable position rather than a solid block.
                BlockPos columnBase = ((com.yourname.intelligentmobs.task.ShaftDigTask) currentTask).getNavBase();
                if (columnBase != null) {
                    int entityY = (int) Math.floor(entity.posY);
                    BlockPos[] candidates = {
                        new BlockPos(columnBase.getX() + 1, entityY, columnBase.getZ()),
                        new BlockPos(columnBase.getX() - 1, entityY, columnBase.getZ()),
                        new BlockPos(columnBase.getX(), entityY, columnBase.getZ() + 1),
                        new BlockPos(columnBase.getX(), entityY, columnBase.getZ() - 1),
                    };
                    // Scan upward from entityY to columnBase.getY() so that at shaft
                    // start (where surface terrain is solid at entityY) we still find
                    // the air block just above ground adjacent to the column.
                    BlockPos mineNav = null;
                    outer:
                    for (int dy = 0; dy <= Math.max(0, columnBase.getY() - entityY); dy++) {
                        for (BlockPos adj : candidates) {
                            if (world.isAirBlock(adj.up(dy))) {
                                mineNav = adj.up(dy);
                                break outer;
                            }
                        }
                    }
                    navTarget = mineNav != null ? mineNav : columnBase.up();
                }
            } else if (currentTask.getTaskType() == SingleBlockTask.TASK_TYPE_GOTO) {
                // GOTO tasks (followminers, return to surface) use shaft waypoints to chain
                // through turn rooms in the correct direction, both going in and coming out.
                for (com.yourname.intelligentmobs.task.ShaftProject proj :
                        com.yourname.intelligentmobs.task.ShaftProject.getAllProjects()) {
                    BlockPos wp = proj.getNextWaypointToward(entity.posY, (double) targetPos.getY());
                    if (wp != null) {
                        if (entity.getDistanceSq(wp) <= 9.0D) {
                            wp = proj.getNextWaypointToward(wp.getY(), (double) targetPos.getY());
                        }
                        if (wp != null) navTarget = wp;
                    }
                    break; // Use the first project that has a relevant waypoint
                }
            }
            // Reset checkpoint when the waypoint target changes so we re-pathfind cleanly
            if (!navTarget.equals(lastWaypointTarget != null ? lastWaypointTarget : targetPos)) {
                currentCheckpoint = null;
            }
            lastWaypointTarget = navTarget == targetPos ? null : navTarget;
            // Use lightweight checkpoint pathfinding for long distances
            currentCheckpoint = PathfindingHelper.navigateWithCheckpoints(
                entity,
                navTarget,
                currentCheckpoint,
                1.0D
            );

            // Give-up: count ticks spent navigating toward an ore block. If the soldier
            // can't get within reach in ORE_GIVE_UP_TICKS, mark the block complete so the
            // project advances past it. The timer resets to 0 whenever the soldier actually
            // reaches the block (breaking branch sets blockValidated and resets noBreakTimer).
            if (currentTask instanceof com.yourname.intelligentmobs.task.ShaftDigTask
                    && isOreBlock(world.getBlockState(targetPos).getBlock())) {
                if (++noBreakTimer >= ORE_GIVE_UP_TICKS) {
                    String oreName = world.getBlockState(targetPos).getBlock().getLocalizedName();
                    if (world.getMinecraftServer() != null) {
                        world.getMinecraftServer().getPlayerList().sendMessage(
                            new TextComponentString("[RaceWars] Worker gave up on " + oreName + " at " + targetPos + " (unreachable)"));
                    }
                    IntelligentMobsMod.logger.info("Worker " + entity.getUniqueID() + " gave up on ore at " + targetPos + " (nav timeout)");
                    currentTask.setCompleted(true);
                    SingleBlockTask.removeTask(entity.getUniqueID());
                    return;
                }
            } else {
                noBreakTimer = 0;
            }

            workTimer = 0;
            blockValidated = false;
            currentBlockIsOre = false;
            if (entity instanceof EntitySoldierBase) ((EntitySoldierBase) entity).setBreakingBlock(false);
        } else {
            entity.getNavigator().clearPath();

            // GOTO tasks: arriving at position is the entire job, no breaking
            if (currentTask.getTaskType() == SingleBlockTask.TASK_TYPE_GOTO) {
                currentTask.setCompleted(true);
                SingleBlockTask.removeTask(entity.getUniqueID());
                return;
            }

            if (entity instanceof EntitySoldierBase) ((EntitySoldierBase) entity).setBreakingBlock(true);

            // Validate block on first tick at location
            if (!blockValidated) {
                if (!validateBlock(targetPos)) {
                    // For tree tasks with more queued blocks, skip this one instead of failing
                    if (currentTask.getTaskType() == SingleBlockTask.TASK_TYPE_TREE
                            && currentTask.hasQueuedBlocks()) {
                        currentTask.advanceToNextBlock();
                        workTimer = 0;
                        currentCheckpoint = null;
                        return; // blockValidated stays false — validate new position next tick
                    }
                    // Otherwise abandon the whole task
                    currentTask.setCompleted(true);
                    SingleBlockTask.removeTask(entity.getUniqueID());
                    return;
                }
                blockValidated = true;

                // Calculate work time based on blocks involved
                IBlockState currentState = world.getBlockState(targetPos);
                Block currentBlock = currentState.getBlock();
                Block targetBlock = currentTask.getTargetBlock();

                // If current block is already air, nothing to break
                if (currentBlock == Blocks.AIR) {
                    requiredWorkTime = 0;
                    currentBlockIsOre = false;
                } else {
                    // Lookup block break time in HashMap, use default if not found
                    requiredWorkTime = BLOCK_BREAK_TIMES.getOrDefault(currentBlock, DEFAULT_WORK_TIME);

                    // Apply tool speed bonus if the entity carries an effective tool
                    String toolId = getEntityTool();
                    if (toolId != null) {
                        requiredWorkTime = ToolHelper.effectiveBreakTicks(requiredWorkTime, toolId, currentBlock);
                        damageTool(1);
                    }

                    IntelligentMobsMod.logger.debug("Block " + currentBlock.getRegistryName() +
                        " will take " + requiredWorkTime + " ticks to break" +
                        (toolId != null ? " (tool: " + toolId + ")" : ""));
                    currentBlockIsOre = currentTask instanceof com.yourname.intelligentmobs.task.ShaftDigTask
                        && isOreBlock(currentBlock);
                    noBreakTimer = 0;
                }
            }

            // Stall check: only active when standing at an ore block, fires exactly once at 3 s.
            // Reset the timer while the soldier is actively breaking (same logic as GetWoodOrder).
            if (currentBlockIsOre) {
                if (entity instanceof EntitySoldierBase && ((EntitySoldierBase) entity).isBreakingBlock()) {
                    noBreakTimer = 0;
                } else if (++noBreakTimer == ORE_GIVE_UP_TICKS) {
                    IBlockState stuckState = world.getBlockState(targetPos);
                    String oreName = stuckState.getBlock().getLocalizedName();
                    if (world.getMinecraftServer() != null) {
                        world.getMinecraftServer().getPlayerList().sendMessage(
                            new TextComponentString("[RaceWars] Worker gave up on " + oreName + " at " + targetPos + " (unreachable)")
                        );
                    }
                    IntelligentMobsMod.logger.info("Worker " + entity.getUniqueID() + " gave up on ore at " + targetPos);
                    currentTask.setCompleted(true);
                    SingleBlockTask.removeTask(entity.getUniqueID());
                    return;
                }
            }

            workTimer++;

            // Update crack animation every tick (lightweight single packet, no particles)
            if (requiredWorkTime > 0) {
                int crack = Math.min((int)(((float) workTimer / requiredWorkTime) * 10.0F), 9);
                world.sendBlockBreakProgress(entity.getEntityId(), targetPos, crack);
                lastBreakPos = targetPos;
            }

            if (workTimer >= requiredWorkTime) {
                // Clear crack animation before doing work
                if (lastBreakPos != null) {
                    world.sendBlockBreakProgress(entity.getEntityId(), lastBreakPos, -1);
                    lastBreakPos = null;
                }

                if (requiredWorkTime > 0) {
                    performWork(targetPos, currentTask.getTargetBlock());
                    noBreakTimer = 0;
                }

                // Advance through queued blocks instead of completing the task
                if (currentTask.hasQueuedBlocks()) {
                    currentTask.advanceToNextBlock();
                    workTimer = 0;
                    blockValidated = false;
                    currentCheckpoint = null;
                    lastWaypointTarget = null;
                } else if (currentTask instanceof com.yourname.intelligentmobs.task.ShaftDigTask) {
                    // Shaft task: project manages removal; reset work state for the next block
                    currentTask.setCompleted(true);
                    workTimer = 0;
                    blockValidated = false;
                    currentCheckpoint = null;
                    lastWaypointTarget = null;
                } else {
                    currentTask.setCompleted(true);
                    SingleBlockTask.removeTask(entity.getUniqueID());
                }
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

        // Apply resource changes if specified
        if (currentTask != null && currentTask.getResourceID() >= 0) {
            Clan clan = entity instanceof EntitySoldierBase ? ((EntitySoldierBase) entity).getClan()
                      : entity instanceof EntityLeaderBase  ? ((EntityLeaderBase) entity).getClan()
                      : null;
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
        if (entity instanceof EntitySoldierBase) ((EntitySoldierBase) entity).setBreakingBlock(false);
        workTimer = 0;
        blockValidated = false;
        currentCheckpoint = null;
        noBreakTimer = 0;
        currentBlockIsOre = false;
        if (lastBreakPos != null) {
            world.sendBlockBreakProgress(entity.getEntityId(), lastBreakPos, -1);
            lastBreakPos = null;
        }
    }

    private static boolean isOreBlock(Block block) {
        return block == Blocks.COAL_ORE || block == Blocks.IRON_ORE || block == Blocks.GOLD_ORE
            || block == Blocks.DIAMOND_ORE || block == Blocks.EMERALD_ORE
            || block == Blocks.REDSTONE_ORE || block == Blocks.LIT_REDSTONE_ORE
            || block == Blocks.LAPIS_ORE || block == Blocks.QUARTZ_ORE;
    }

    /**
     * Returns the entity's tool ID if it is effective for the current block type,
     * or null if no tool is held / tool doesn't match.
     */
    private String getEntityTool() {
        String toolId = null;
        if (entity instanceof EntitySoldierBase) toolId = ((EntitySoldierBase) entity).getTool();
        else if (entity instanceof EntityLeaderBase) toolId = ((EntityLeaderBase) entity).getTool();
        return toolId; // ToolHelper.effectiveBreakTicks handles type-matching internally
    }

    /** Damage the entity's tool by one use. */
    private void damageTool(int amount) {
        if (entity instanceof EntitySoldierBase) ((EntitySoldierBase) entity).damageTool(amount);
        else if (entity instanceof EntityLeaderBase) ((EntityLeaderBase) entity).damageTool(amount);
    }

    private boolean validateBlock(BlockPos pos) {
        Block expectedBlock = currentTask.getExpectedBlock();
        IBlockState currentState = world.getBlockState(pos);
        Block actualBlock = currentState.getBlock();

        // Tree tasks accept any log block at the queued position
        if (currentTask.getTaskType() == SingleBlockTask.TASK_TYPE_TREE) {
            if (actualBlock instanceof net.minecraft.block.BlockLog) {
                return true;
            }
            // Block already gone (broken by someone else) — skip it
            if (actualBlock == Blocks.AIR) {
                return false;
            }
            IntelligentMobsMod.logger.warn("Tree task: expected log at " + pos + ", found " + actualBlock.getRegistryName());
            return false;
        }

        // If no expected block specified, skip validation
        if (expectedBlock == null) {
            return true;
        }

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
