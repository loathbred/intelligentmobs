/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityAreaEffectCloud
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.entity.projectile.EntityPotion
 *  net.minecraft.init.Items
 *  net.minecraft.item.ItemStack
 *  net.minecraft.nbt.NBTTagCompound
 *  net.minecraft.potion.Potion
 *  net.minecraft.potion.PotionEffect
 *  net.minecraft.potion.PotionType
 *  net.minecraft.potion.PotionUtils
 *  net.minecraft.util.math.AxisAlignedBB
 *  net.minecraft.util.math.BlockPos
 *  net.minecraft.util.math.RayTraceResult
 *  net.minecraft.world.World
 */
package com.flemmli97.improvedmobs.entity;

import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAreaEffectCloud;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.potion.PotionType;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;

public class EntityMobSplash
extends EntityPotion {
    public EntityMobSplash(World worldIn) {
        super(worldIn);
    }

    public EntityMobSplash(World worldIn, EntityLivingBase thrower, ItemStack potionDamageIn) {
        super(worldIn, thrower, potionDamageIn);
    }

    public EntityMobSplash(World worldIn, double x, double y, double z, ItemStack potionDamageIn) {
        super(worldIn, x, y, z, potionDamageIn);
    }

    protected void func_70184_a(RayTraceResult result) {
        int i;
        List list;
        PotionType potiontype;
        ItemStack itemstack;
        if (!this.field_70170_p.field_72995_K) {
            itemstack = this.func_184543_l();
            potiontype = PotionUtils.func_185191_c((ItemStack)itemstack);
            list = PotionUtils.func_185189_a((ItemStack)itemstack);
            if (!list.isEmpty()) {
                if (this.func_184543_l().func_77973_b() == Items.field_185156_bI) {
                    this.makeAreaOfEffectCloud(itemstack, potiontype);
                } else {
                    this.applySplashPotion(result, list);
                }
            }
            i = potiontype.func_185172_c() ? 2007 : 2002;
            this.field_70170_p.func_175718_b(i, new BlockPos((Entity)this), PotionUtils.func_190932_c((ItemStack)itemstack));
            this.func_70106_y();
        }
        if (!this.field_70170_p.field_72995_K) {
            itemstack = this.func_184543_l();
            potiontype = PotionUtils.func_185191_c((ItemStack)itemstack);
            list = PotionUtils.func_185189_a((ItemStack)itemstack);
            if (!list.isEmpty()) {
                this.applySplashPotion(result, list);
            }
            i = potiontype.func_185172_c() ? 2007 : 2002;
            this.field_70170_p.func_175718_b(i, new BlockPos((Entity)this), PotionUtils.func_190932_c((ItemStack)itemstack));
            this.func_70106_y();
        }
    }

    private void makeAreaOfEffectCloud(ItemStack p_190542_1_, PotionType p_190542_2_) {
        EntityAreaEffectCloud entityareaeffectcloud = new EntityAreaEffectCloud(this.field_70170_p, this.field_70165_t, this.field_70163_u, this.field_70161_v);
        entityareaeffectcloud.func_184481_a(this.func_85052_h());
        entityareaeffectcloud.func_184483_a(3.0f);
        entityareaeffectcloud.func_184495_b(-0.5f);
        entityareaeffectcloud.func_184485_d(10);
        entityareaeffectcloud.func_184487_c(-entityareaeffectcloud.func_184490_j() / (float)entityareaeffectcloud.func_184489_o());
        entityareaeffectcloud.func_184484_a(p_190542_2_);
        for (PotionEffect potioneffect : PotionUtils.func_185190_b((ItemStack)p_190542_1_)) {
            entityareaeffectcloud.func_184496_a(new PotionEffect(potioneffect));
        }
        NBTTagCompound nbttagcompound = p_190542_1_.func_77978_p();
        if (nbttagcompound != null && nbttagcompound.func_150297_b("CustomPotionColor", 99)) {
            entityareaeffectcloud.func_184482_a(nbttagcompound.func_74762_e("CustomPotionColor"));
        }
        this.field_70170_p.func_72838_d((Entity)entityareaeffectcloud);
    }

    private void applySplashPotion(RayTraceResult result, List<PotionEffect> list) {
        AxisAlignedBB axisalignedbb = this.func_174813_aQ().func_72314_b(4.0, 2.0, 4.0);
        List listEntity = this.field_70170_p.func_72872_a(EntityLivingBase.class, axisalignedbb);
        if (!listEntity.isEmpty()) {
            for (EntityLivingBase entitylivingbase : listEntity) {
                double d0;
                if (!entitylivingbase.func_184603_cC() || this.func_85052_h() == null || !(this.func_85052_h() instanceof EntityLiving) || ((EntityLiving)this.func_85052_h()).func_70638_az() != entitylivingbase || !((d0 = this.func_70068_e((Entity)entitylivingbase)) < 16.0)) continue;
                double d1 = 1.0 - Math.sqrt(d0) / 4.0;
                if (entitylivingbase == result.field_72308_g) {
                    d1 = 1.0;
                }
                for (PotionEffect potioneffect : list) {
                    Potion potion = potioneffect.func_188419_a();
                    if (potion.func_76403_b()) {
                        potion.func_180793_a((Entity)this, (Entity)this.func_85052_h(), entitylivingbase, potioneffect.func_76458_c(), d1);
                        continue;
                    }
                    int i = (int)(d1 * (double)potioneffect.func_76459_b() + 0.5);
                    if (i <= 20) continue;
                    entitylivingbase.func_70690_d(new PotionEffect(potion, i, potioneffect.func_76458_c(), potioneffect.func_82720_e(), potioneffect.func_188418_e()));
                }
            }
        }
    }
}

