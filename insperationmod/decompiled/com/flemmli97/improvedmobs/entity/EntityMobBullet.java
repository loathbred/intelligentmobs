/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.entity.projectile.EntityShulkerBullet
 *  net.minecraft.init.MobEffects
 *  net.minecraft.init.SoundEvents
 *  net.minecraft.potion.PotionEffect
 *  net.minecraft.util.DamageSource
 *  net.minecraft.util.EnumFacing$Axis
 *  net.minecraft.util.EnumParticleTypes
 *  net.minecraft.util.math.RayTraceResult
 *  net.minecraft.world.World
 *  net.minecraft.world.WorldServer
 *  net.minecraftforge.fml.relauncher.Side
 *  net.minecraftforge.fml.relauncher.SideOnly
 */
package com.flemmli97.improvedmobs.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityShulkerBullet;
import net.minecraft.init.MobEffects;
import net.minecraft.init.SoundEvents;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class EntityMobBullet
extends EntityShulkerBullet {
    private EntityLiving ownerNew;

    public EntityMobBullet(World worldIn) {
        super(worldIn);
    }

    @SideOnly(value=Side.CLIENT)
    public EntityMobBullet(World worldIn, double x, double y, double z, double motionXIn, double motionYIn, double motionZIn) {
        super(worldIn, x, y, z, motionXIn, motionYIn, motionZIn);
    }

    public EntityMobBullet(World worldIn, EntityLiving ownerIn, Entity targetIn, EnumFacing.Axis facing) {
        super(worldIn, (EntityLivingBase)ownerIn, targetIn, facing);
        this.ownerNew = ownerIn;
    }

    protected void func_184567_a(RayTraceResult result) {
        if (result.field_72308_g == null) {
            ((WorldServer)this.field_70170_p).func_175739_a(EnumParticleTypes.EXPLOSION_LARGE, this.field_70165_t, this.field_70163_u, this.field_70161_v, 2, 0.2, 0.2, 0.2, 0.0, new int[0]);
            this.func_184185_a(SoundEvents.field_187775_eP, 1.0f, 1.0f);
            this.func_70106_y();
        } else if (this.ownerNew == null || result.field_72308_g == this.ownerNew.func_70638_az()) {
            boolean flag = result.field_72308_g.func_70097_a(DamageSource.func_188403_a((Entity)this, (EntityLivingBase)this.ownerNew).func_76349_b(), 4.0f);
            if (flag) {
                this.func_174815_a((EntityLivingBase)this.ownerNew, result.field_72308_g);
                if (result.field_72308_g instanceof EntityLivingBase) {
                    ((EntityLivingBase)result.field_72308_g).func_70690_d(new PotionEffect(MobEffects.field_188424_y, 100));
                }
            }
            this.func_70106_y();
        }
    }
}

