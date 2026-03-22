/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  CoroUtil.block.TileEntityRepairingBlock
 *  net.minecraft.block.SoundType
 *  net.minecraft.block.material.Material
 *  net.minecraft.block.state.IBlockState
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.entity.ai.EntityAIBase
 *  net.minecraft.init.SoundEvents
 *  net.minecraft.item.ItemStack
 *  net.minecraft.util.EnumHand
 *  net.minecraft.util.SoundCategory
 *  net.minecraft.util.math.BlockPos
 *  net.minecraft.util.math.MathHelper
 *  net.minecraft.world.World
 */
package com.flemmli97.improvedmobs.entity.ai;

import CoroUtil.block.TileEntityRepairingBlock;
import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import com.flemmli97.improvedmobs.handler.helper.GeneralHelperMethods;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class EntityAIBlockBreaking
extends EntityAIBase {
    EntityLiving living;
    EntityLivingBase target;
    int scanTick;
    private BlockPos markedLoc;
    private BlockPos entityPos;
    private int digTimer;

    public EntityAIBlockBreaking(EntityLiving living) {
        this.living = living;
    }

    public boolean func_75250_a() {
        this.target = this.living.func_70638_az();
        if (this.living.field_70173_aa % 10 == 0 && this.target != null && (double)this.living.func_70032_d((Entity)this.target) > 1.0 && this.living.field_70122_E) {
            BlockPos blockPos = this.getBlock(this.living);
            if (blockPos == null) {
                return false;
            }
            ItemStack item = this.living.func_184614_ca();
            ItemStack itemOff = this.living.func_184592_cb();
            IBlockState block = this.living.field_70170_p.func_180495_p(blockPos);
            if (GeneralHelperMethods.canHarvest(block, item) || GeneralHelperMethods.canHarvest(block, itemOff)) {
                this.markedLoc = blockPos;
                this.entityPos = this.living.func_180425_c();
                return true;
            }
            return false;
        }
        return false;
    }

    public boolean func_75253_b() {
        return this.target != null && this.living != null && this.target.func_70089_S() && this.living.func_70089_S() && this.markedLoc != null && this.entityPos != null && this.entityPos.equals((Object)this.living.func_180425_c()) && (double)this.living.func_70032_d((Entity)this.target) > 1.0 && (this.target.field_70122_E || !this.living.func_70685_l((Entity)this.target));
    }

    public void func_75251_c() {
        this.digTimer = 0;
        if (this.markedLoc != null) {
            this.living.field_70170_p.func_175715_c(this.living.func_145782_y(), this.markedLoc, -1);
        }
        this.markedLoc = null;
    }

    public void func_75246_d() {
        if (this.markedLoc == null || this.living.field_70170_p.func_180495_p(this.markedLoc).func_185904_a() == Material.field_151579_a) {
            this.digTimer = 0;
            return;
        }
        IBlockState state = this.living.field_70170_p.func_180495_p(this.markedLoc);
        ++this.digTimer;
        float str = GeneralHelperMethods.getBlockStrength(this.living, state, this.living.field_70170_p, this.markedLoc) * (float)(this.digTimer + 1);
        if (str >= 1.0f) {
            boolean canHarvest;
            this.digTimer = 0;
            ItemStack item = this.living.func_184614_ca();
            ItemStack itemOff = this.living.func_184592_cb();
            boolean bl = canHarvest = GeneralHelperMethods.canHarvest(state, item) || GeneralHelperMethods.canHarvest(state, itemOff);
            if (ConfigHandler.useCoroUtil) {
                TileEntityRepairingBlock.replaceBlockAndBackup((World)this.living.field_70170_p, (BlockPos)this.markedLoc, (int)ConfigHandler.repairTick);
            } else {
                this.living.field_70170_p.func_175655_b(this.markedLoc, canHarvest);
            }
            this.markedLoc = null;
            this.living.func_70661_as().func_75484_a(this.living.func_70661_as().func_75494_a((Entity)this.target), 1.0);
        } else if (this.digTimer % 5 == 0) {
            SoundType sound = state.func_177230_c().getSoundType(state, this.living.field_70170_p, this.markedLoc, (Entity)this.living);
            this.living.func_70661_as().func_75484_a(this.living.func_70661_as().func_179680_a(this.markedLoc), 1.0);
            this.living.field_70170_p.func_184133_a(null, this.markedLoc, ConfigHandler.useBlockBreakSound ? sound.func_185845_c() : SoundEvents.field_187679_dF, SoundCategory.BLOCKS, 2.0f, 0.5f);
            this.living.func_184609_a(EnumHand.MAIN_HAND);
            this.living.func_70671_ap().func_75650_a((double)this.markedLoc.func_177958_n(), (double)this.markedLoc.func_177956_o(), (double)this.markedLoc.func_177952_p(), 0.0f, 0.0f);
            this.living.field_70170_p.func_175715_c(this.living.func_145782_y(), this.markedLoc, (int)str * this.digTimer * 10);
        }
    }

    public BlockPos getBlock(EntityLiving entityLiving) {
        BlockPos partBlockCheck = entityLiving.func_180425_c();
        BlockPos frontCheck = entityLiving.func_180425_c().func_177972_a(entityLiving.func_174811_aO());
        int digWidth = Math.max(1, MathHelper.func_76123_f((float)entityLiving.field_70130_N));
        int digHeight = Math.max(1, MathHelper.func_76123_f((float)entityLiving.field_70131_O));
        int passMax = digWidth * digWidth * digHeight;
        int x = this.scanTick % digWidth - digWidth / 2;
        int y = this.scanTick / (digWidth * digWidth);
        int z = this.scanTick % (digWidth * digWidth) / digWidth - digWidth / 2;
        IBlockState notFull = entityLiving.field_70170_p.func_180495_p(partBlockCheck.func_177982_a(x, y, z));
        IBlockState block = entityLiving.field_70170_p.func_180495_p(frontCheck.func_177982_a(x, y, z));
        ItemStack item = entityLiving.func_184614_ca();
        ItemStack itemOff = entityLiving.func_184592_cb();
        if (ConfigHandler.breakableBlocks.canBreak(notFull) && (GeneralHelperMethods.canHarvest(notFull, item) || GeneralHelperMethods.canHarvest(notFull, itemOff))) {
            this.scanTick = 0;
            return new BlockPos(partBlockCheck.func_177958_n() + x, partBlockCheck.func_177956_o() + y, frontCheck.func_177952_p() + z);
        }
        if (ConfigHandler.breakableBlocks.canBreak(block) && (GeneralHelperMethods.canHarvest(block, item) || GeneralHelperMethods.canHarvest(block, itemOff))) {
            this.scanTick = 0;
            return new BlockPos(frontCheck.func_177958_n() + x, frontCheck.func_177956_o() + y, frontCheck.func_177952_p() + z);
        }
        this.scanTick = (this.scanTick + 1) % passMax;
        return null;
    }
}

