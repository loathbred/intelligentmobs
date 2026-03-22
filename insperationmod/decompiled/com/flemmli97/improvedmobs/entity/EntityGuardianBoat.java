/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.block.material.Material
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityCreature
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.entity.SharedMonsterAttributes
 *  net.minecraft.entity.ai.EntityAIBase
 *  net.minecraft.entity.ai.EntityAILookIdle
 *  net.minecraft.entity.ai.EntityAIWander
 *  net.minecraft.entity.monster.EntityGuardian
 *  net.minecraft.potion.Potion
 *  net.minecraft.potion.PotionEffect
 *  net.minecraft.util.DamageSource
 *  net.minecraft.util.math.BlockPos
 *  net.minecraft.util.math.Vec3d
 *  net.minecraft.world.World
 */
package com.flemmli97.improvedmobs.entity;

import java.util.List;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAILookIdle;
import net.minecraft.entity.ai.EntityAIWander;
import net.minecraft.entity.monster.EntityGuardian;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class EntityGuardianBoat
extends EntityGuardian {
    private int timeWithoutPassenger;
    private int jumpingTick;

    public EntityGuardianBoat(World worldIn) {
        super(worldIn);
        this.field_70728_aV = 0;
        this.field_70714_bg.field_75782_a.clear();
        this.field_70715_bh.field_75782_a.clear();
        this.field_70714_bg.func_75776_a(7, (EntityAIBase)new EntityAIWander((EntityCreature)this, 1.0, 80));
        this.field_70714_bg.func_75776_a(9, (EntityAIBase)new EntityAILookIdle((EntityLiving)this));
    }

    protected void func_110147_ax() {
        super.func_110147_ax();
        this.func_110148_a(SharedMonsterAttributes.field_111265_b).func_111128_a(64.0);
        this.func_110148_a(SharedMonsterAttributes.field_111263_d).func_111128_a(0.6);
        this.func_110148_a(SharedMonsterAttributes.field_111267_a).func_111128_a(5.0);
    }

    public void func_70636_d() {
        Vec3d facing;
        EntityLiving passenger;
        List passengers = this.func_184188_bt();
        EntityLiving entityLiving = passenger = !passengers.isEmpty() && passengers.get(0) instanceof EntityLiving ? (EntityLiving)passengers.get(0) : null;
        if (passenger == null || passenger.func_70638_az() == null) {
            ++this.timeWithoutPassenger;
            if (this.timeWithoutPassenger > 500) {
                this.func_70097_a(DamageSource.field_76380_i, Float.MAX_VALUE);
            }
        } else {
            this.timeWithoutPassenger = 0;
        }
        if (passenger != null) {
            EntityLivingBase target = passenger.func_70638_az();
            passenger.func_70690_d(new PotionEffect(Potion.func_180142_b((String)"minecraft:water_breathing"), 10, 1, false, false));
            if (target != null) {
                this.func_70661_as().func_75499_g();
                this.func_70661_as().func_75492_a(target.field_70165_t, target.field_70163_u, target.field_70161_v, 1.0);
            }
        }
        if (this.func_70090_H() && this.nearShore(0)) {
            this.jumpingTick = 20;
            this.field_70181_x = 1.0;
            facing = this.func_70040_Z().func_186678_a(0.5);
            this.field_70159_w += facing.field_72450_a;
            this.field_70179_y += facing.field_72449_c;
        }
        if (this.jumpingTick-- > 0) {
            facing = this.func_70040_Z().func_186678_a(0.5);
            this.field_70159_w = facing.field_72450_a;
            this.field_70179_y = facing.field_72449_c;
        }
        if (this.isOnLand()) {
            if (passenger != null) {
                passenger.func_70690_d(new PotionEffect(Potion.func_180142_b((String)"minecraft:resistance"), 2, 4, false, false));
                passenger.func_70661_as().func_75499_g();
                this.func_110145_l((Entity)passenger);
            }
            this.func_70097_a(DamageSource.field_76380_i, Float.MAX_VALUE);
        }
        super.func_70636_d();
    }

    public void func_180430_e(float distance, float damageMultiplier) {
    }

    private boolean nearShore(int cliffSize) {
        if (cliffSize < 3) {
            BlockPos pos = this.func_180425_c().func_177972_a(this.func_174811_aO()).func_177981_b(cliffSize);
            if (this.field_70170_p.func_180495_p(pos).func_185904_a().func_76220_a() && this.field_70170_p.func_180495_p(pos.func_177984_a()).func_185904_a() == Material.field_151579_a) {
                return true;
            }
            return this.nearShore(cliffSize + 1);
        }
        return false;
    }

    public boolean func_175472_n() {
        return true;
    }

    private boolean isOnLand() {
        if (this.field_70170_p.func_180495_p(this.func_180425_c()).func_185904_a() != Material.field_151586_h) {
            return this.field_70170_p.func_180495_p(this.func_180425_c().func_177977_b()).func_185904_a().func_76220_a();
        }
        return false;
    }

    public boolean shouldDismountInWater(Entity rider) {
        return false;
    }

    public boolean func_70097_a(DamageSource source, float amount) {
        if (!this.func_184188_bt().isEmpty() && source.func_76346_g() == this.func_184188_bt().get(0)) {
            return false;
        }
        return super.func_70097_a(source, amount);
    }

    protected void func_70609_aI() {
        this.func_70106_y();
    }

    public void func_70645_a(DamageSource cause) {
    }
}

