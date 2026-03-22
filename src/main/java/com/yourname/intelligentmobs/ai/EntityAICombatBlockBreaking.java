package com.yourname.intelligentmobs.ai;

import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Combat block-breaking AI for soldiers and leaders.
 *
 * Fires whenever the entity has a living attack target more than 1 block away
 * and a solid block is obstructing the path.  Breaks ANY block with a
 * non-negative hardness — no whitelist.
 *
 * This is intentionally separate from:
 *   - EntityAIWorkTask  (shaft digging / assigned work)
 *   - EntityAIBreakDoor (vanilla door-specific AI on leaders)
 *
 * Mutex bit 0 — runs concurrently with movement and attack AIs so the
 * entity can still track and face its target while hammering the block.
 */
public class EntityAICombatBlockBreaking extends EntityAIBase {

    private final EntityLiving entity;
    private int scanTick = 0;
    private BlockPos targetBlock = null;
    private BlockPos entityPosAtStart = null;
    private int digTimer = 0;

    public EntityAICombatBlockBreaking(EntityLiving entity) {
        this.entity = entity;
        this.setMutexBits(0);
    }

    // -------------------------------------------------------------------------
    // EntityAIBase overrides
    // -------------------------------------------------------------------------

    @Override
    public boolean shouldExecute() {
        if (entity.ticksExisted % 10 != 0) return false;
        if (entity.getAttackTarget() == null) return false;
        if (!entity.onGround) return false;
        if (entity.getDistanceSq(entity.getAttackTarget()) <= 2.0) return false;

        BlockPos block = findBreakableBlock();
        if (block == null) return false;

        targetBlock = block;
        entityPosAtStart = entity.getPosition();
        return true;
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (entity.getAttackTarget() == null || !entity.getAttackTarget().isEntityAlive()) return false;
        if (!entity.isEntityAlive()) return false;
        if (targetBlock == null) return false;
        if (entity.world.getBlockState(targetBlock).getMaterial() == Material.AIR) return false;
        if (entityPosAtStart != null && !entityPosAtStart.equals(entity.getPosition())) return false;
        if (entity.getDistanceSq(entity.getAttackTarget()) <= 2.0) return false;
        return true;
    }

    @Override
    public void resetTask() {
        digTimer = 0;
        if (targetBlock != null) {
            entity.world.sendBlockBreakProgress(entity.getEntityId(), targetBlock, -1);
        }
        targetBlock = null;
        entityPosAtStart = null;
    }

    @Override
    public void updateTask() {
        if (targetBlock == null) return;

        World world = entity.world;
        IBlockState state = world.getBlockState(targetBlock);

        if (state.getMaterial() == Material.AIR) {
            digTimer = 0;
            return;
        }

        float hardness = state.getBlockHardness(world, targetBlock);
        if (hardness < 0) {
            // Unbreakable (bedrock, etc.) — give up immediately
            resetTask();
            return;
        }

        digTimer++;

        // Soldiers and leaders are physically stronger than ghouls — use /20 instead of /30
        float strength = (hardness <= 0) ? 1.0f : (1.0f / hardness / 20.0f);
        float progress = strength * (digTimer + 1);

        if (progress >= 1.0f) {
            digTimer = 0;
            world.setBlockToAir(targetBlock);
            world.playSound(null, targetBlock, SoundEvents.ENTITY_ZOMBIE_ATTACK_DOOR_WOOD,
                    SoundCategory.BLOCKS, 2.0f, 0.8f + entity.getRNG().nextFloat() * 0.4f);
            targetBlock = null;
        } else if (digTimer % 5 == 0) {
            SoundType sound = state.getBlock().getSoundType(state, world, targetBlock, entity);
            world.playSound(null, targetBlock, sound.getHitSound(), SoundCategory.BLOCKS, 2.0f, 0.5f);
            entity.swingArm(EnumHand.MAIN_HAND);
            entity.getLookHelper().setLookPosition(
                    targetBlock.getX() + 0.5,
                    targetBlock.getY() + 0.5,
                    targetBlock.getZ() + 0.5,
                    0.0f, 0.0f);
            world.sendBlockBreakProgress(entity.getEntityId(), targetBlock, (int)(progress * 10));
        }
    }

    // -------------------------------------------------------------------------
    // Block scanning
    // -------------------------------------------------------------------------

    private BlockPos findBreakableBlock() {
        BlockPos entityPos = entity.getPosition();
        EnumFacing facing  = entity.getHorizontalFacing();
        BlockPos frontPos  = entityPos.offset(facing);

        int width  = Math.max(1, (int) Math.ceil(entity.width));
        int height = Math.max(1, (int) Math.ceil(entity.height));
        int total  = width * width * height;

        for (int attempt = 0; attempt < total; attempt++) {
            int slot = (scanTick + attempt) % total;
            int dx = slot % width - width / 2;
            int dy = slot / (width * width);
            int dz = slot % (width * width) / width - width / 2;

            BlockPos checkFront = frontPos.add(dx, dy, dz);
            BlockPos checkSelf  = entityPos.add(dx, dy, dz);

            if (canBreak(world().getBlockState(checkFront))) { scanTick = 0; return checkFront; }
            if (canBreak(world().getBlockState(checkSelf)))  { scanTick = 0; return checkSelf;  }
        }

        scanTick = (scanTick + 1) % total;
        return null;
    }

    /** Any non-air block with non-negative hardness. */
    private boolean canBreak(IBlockState state) {
        if (state.getMaterial() == Material.AIR) return false;
        if (state.getBlock().getRegistryName() == null) return false;
        // hardness < 0 means unbreakable (bedrock); we can't know without world+pos here so
        // accept everything and bail in updateTask if it turns out to be unbreakable.
        return true;
    }

    private World world() {
        return entity.world;
    }
}
