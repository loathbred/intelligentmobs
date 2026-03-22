package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntityGhoul;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * Block-breaking AI for ghouls.
 *
 * Adapted from ImprovedMobs' EntityAIBlockBreaking pattern:
 *   - digTimer accumulates each tick; block breaks when strength * (digTimer+1) >= 1.0
 *   - No tool/item requirement — ghouls rip blocks with their hands
 *   - Breakable blocks determined by the JSON whitelist in GhoulBreakableBlocks
 *   - Plays hit sound and swings arm every 5 ticks while digging
 *   - Mutex bit 0 (runs concurrently with movement AIs)
 *
 * shouldExecute() is checked every 10 ticks to keep overhead low.
 */
public class EntityAIGhoulBlockBreaking extends EntityAIBase {

    private final EntityGhoul ghoul;
    private int scanTick = 0;
    private BlockPos targetBlock = null;
    private BlockPos entityPosAtStart = null;
    private int digTimer = 0;

    public EntityAIGhoulBlockBreaking(EntityGhoul ghoul) {
        this.ghoul = ghoul;
        this.setMutexBits(0); // no mutex — runs alongside movement
    }

    // -------------------------------------------------------------------------
    // EntityAIBase overrides
    // -------------------------------------------------------------------------

    @Override
    public boolean shouldExecute() {
        // Only check every 10 ticks for performance
        if (ghoul.ticksExisted % 10 != 0) return false;
        // Need a living target and be on the ground
        if (ghoul.getAttackTarget() == null) return false;
        if (!ghoul.onGround) return false;
        // Must be more than 1 block away (if adjacent, melee AI handles it)
        if (ghoul.getDistanceSq(ghoul.getAttackTarget()) <= 2.0) return false;

        BlockPos block = findBreakableBlock();
        if (block == null) return false;

        targetBlock = block;
        entityPosAtStart = ghoul.getPosition();
        return true;
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (ghoul.getAttackTarget() == null || !ghoul.getAttackTarget().isEntityAlive()) return false;
        if (!ghoul.isEntityAlive()) return false;
        if (targetBlock == null) return false;
        // Stop if the block is now air (broken or changed)
        if (ghoul.world.getBlockState(targetBlock).getMaterial() == Material.AIR) return false;
        // Stop if ghoul moved away from its start position
        if (entityPosAtStart != null && !entityPosAtStart.equals(ghoul.getPosition())) return false;
        // Stop if now within melee range
        if (ghoul.getDistanceSq(ghoul.getAttackTarget()) <= 2.0) return false;
        return true;
    }

    @Override
    public void resetTask() {
        digTimer = 0;
        if (targetBlock != null) {
            // Clear the crack animation
            ghoul.world.sendBlockBreakProgress(ghoul.getEntityId(), targetBlock, -1);
        }
        targetBlock = null;
        entityPosAtStart = null;
    }

    @Override
    public void updateTask() {
        if (targetBlock == null) return;

        World world = ghoul.world;
        IBlockState state = world.getBlockState(targetBlock);

        // Block disappeared mid-dig
        if (state.getMaterial() == Material.AIR) {
            digTimer = 0;
            return;
        }

        digTimer++;

        float hardness = state.getBlockHardness(world, targetBlock);
        if (hardness < 0) {
            // Unbreakable block (e.g. bedrock) — give up
            resetTask();
            return;
        }

        // Strength per tick: higher hardness = slower dig. /30 matches "correct tool" pacing.
        float strength = (hardness <= 0) ? 1.0f : (1.0f / hardness / 30.0f);
        float progress = strength * (digTimer + 1);

        if (progress >= 1.0f) {
            // Break the block — no drops (ghouls smash, not harvest)
            digTimer = 0;
            world.setBlockToAir(targetBlock);
            world.playSound(null, targetBlock, SoundEvents.ENTITY_ZOMBIE_ATTACK_DOOR_WOOD,
                    SoundCategory.BLOCKS, 2.0f, 0.8f + ghoul.getRNG().nextFloat() * 0.4f);
            targetBlock = null;
        } else if (digTimer % 5 == 0) {
            // Crack sound + arm swing + break progress animation every 5 ticks
            SoundType sound = state.getBlock().getSoundType(state, world, targetBlock, ghoul);
            world.playSound(null, targetBlock, sound.getHitSound(), SoundCategory.BLOCKS, 2.0f, 0.5f);
            ghoul.swingArm(EnumHand.MAIN_HAND);
            ghoul.getLookHelper().setLookPosition(
                    targetBlock.getX() + 0.5,
                    targetBlock.getY() + 0.5,
                    targetBlock.getZ() + 0.5,
                    0.0f, 0.0f);
            // Send crack animation: scale progress 0-9
            world.sendBlockBreakProgress(ghoul.getEntityId(), targetBlock, (int)(progress * 10));
        }
    }

    // -------------------------------------------------------------------------
    // Block scanning
    // -------------------------------------------------------------------------

    /**
     * Scans the 2-block-wide, 2-block-tall area in front of and around the
     * ghoul for a whitelisted block.  Uses scanTick to spread the search
     * across multiple calls so it doesn't spike a single tick.
     */
    private BlockPos findBreakableBlock() {
        BlockPos entityPos   = ghoul.getPosition();
        EnumFacing facing    = ghoul.getHorizontalFacing();
        BlockPos frontPos    = entityPos.offset(facing);

        int width  = Math.max(1, (int) Math.ceil(ghoul.width));
        int height = Math.max(1, (int) Math.ceil(ghoul.height));
        int total  = width * width * height;

        // Check a few scan slots per call to find a target quickly
        for (int attempt = 0; attempt < total; attempt++) {
            int slot = (scanTick + attempt) % total;
            int dx = slot % width - width / 2;
            int dy = slot / (width * width);
            int dz = slot % (width * width) / width - width / 2;

            // Check both the entity's own column (partially inside block)
            // and the front column
            BlockPos checkFront = frontPos.add(dx, dy, dz);
            BlockPos checkSelf  = entityPos.add(dx, dy, dz);

            IBlockState frontState = ghoul.world.getBlockState(checkFront);
            if (GhoulBreakableBlocks.getInstance().canBreak(frontState)) {
                scanTick = 0;
                return checkFront;
            }

            IBlockState selfState = ghoul.world.getBlockState(checkSelf);
            if (GhoulBreakableBlocks.getInstance().canBreak(selfState)) {
                scanTick = 0;
                return checkSelf;
            }
        }

        scanTick = (scanTick + 1) % total;
        return null;
    }
}
