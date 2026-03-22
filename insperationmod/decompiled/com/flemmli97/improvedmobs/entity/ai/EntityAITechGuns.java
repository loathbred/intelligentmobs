/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.flemmli97.tenshilib.common.javahelper.ReflectionUtils
 *  javax.annotation.Nullable
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.entity.ai.EntityAIBase
 *  net.minecraft.item.Item
 *  net.minecraft.util.math.MathHelper
 *  net.minecraft.world.EnumDifficulty
 *  techguns.items.guns.GenericGun
 */
package com.flemmli97.improvedmobs.entity.ai;

import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import com.flemmli97.tenshilib.common.javahelper.ReflectionUtils;
import java.lang.reflect.Field;
import javax.annotation.Nullable;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.Item;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.EnumDifficulty;
import techguns.items.guns.GenericGun;

public class EntityAITechGuns
extends EntityAIBase {
    private final EntityLiving entityHost;
    private EntityLivingBase attackTarget;
    private int rangedAttackTime = -1;
    private int ticksTargetSeen;
    private int attackTimeVariance;
    private int maxRangedAttackTime;
    private float attackRange;
    private float attackRange_2;
    private int maxBurstCount;
    private int burstCount;
    private int shotDelay;
    private static Field AI_attackTime;
    private static Field AI_burstCount;
    private static Field AI_burstAttackTime;

    public EntityAITechGuns(EntityLiving shooter, int attackTimeVariance, int attackTime, float attackRange, int maxBurstCount, int shotDelay) {
        this.entityHost = shooter;
        this.attackTimeVariance = attackTimeVariance;
        this.maxRangedAttackTime = attackTime;
        this.attackRange = attackRange;
        this.attackRange_2 = attackRange * attackRange;
        this.func_75248_a(3);
        this.maxBurstCount = maxBurstCount;
        this.burstCount = maxBurstCount;
        this.shotDelay = shotDelay;
    }

    public boolean func_75250_a() {
        if (!(this.entityHost.func_184614_ca().func_77973_b() instanceof GenericGun) || this.entityHost.func_70638_az() == null) {
            return false;
        }
        EntityLivingBase entitylivingbase = this.entityHost.func_70638_az();
        if (entitylivingbase == null) {
            return false;
        }
        this.attackTarget = entitylivingbase;
        return true;
    }

    public boolean func_75253_b() {
        return this.attackTarget.func_70089_S() && (this.func_75250_a() || !this.entityHost.func_70661_as().func_75500_f());
    }

    public void func_75251_c() {
        this.attackTarget = null;
        this.ticksTargetSeen = 0;
        this.rangedAttackTime = -1;
    }

    public void func_75246_d() {
        double d0 = this.entityHost.func_70092_e(this.attackTarget.field_70165_t, this.attackTarget.field_70163_u, this.attackTarget.field_70161_v);
        boolean targetInSight = this.entityHost.func_70635_at().func_75522_a((Entity)this.attackTarget);
        this.ticksTargetSeen = targetInSight ? ++this.ticksTargetSeen : 0;
        if (d0 <= (double)this.attackRange_2 && this.ticksTargetSeen >= 20) {
            this.entityHost.func_70661_as().func_75499_g();
        } else {
            this.entityHost.func_70661_as().func_75497_a((Entity)this.attackTarget, 1.0);
        }
        this.entityHost.func_70671_ap().func_75651_a((Entity)this.attackTarget, 30.0f, 55.0f);
        if (--this.rangedAttackTime == 0) {
            float f;
            if (d0 > (double)this.attackRange_2 || !targetInSight) {
                return;
            }
            float f1 = f = MathHelper.func_76133_a((double)d0) / this.attackRange;
            if (f < 0.1f) {
                f1 = 0.1f;
            }
            if (f1 > 1.0f) {
                f1 = 1.0f;
            }
            this.attackEntityWithRangedAttack(this.attackTarget, f1);
            if (this.maxBurstCount > 0) {
                --this.burstCount;
            }
            if (this.burstCount > 0) {
                this.rangedAttackTime = this.shotDelay;
            } else {
                this.burstCount = this.maxBurstCount;
                this.rangedAttackTime = MathHelper.func_76141_d((float)(f * (float)(this.maxRangedAttackTime - this.attackTimeVariance) + (float)this.attackTimeVariance));
            }
        } else if (this.rangedAttackTime < 0) {
            float f = MathHelper.func_76133_a((double)d0) / this.attackRange;
            this.rangedAttackTime = MathHelper.func_76141_d((float)(f * (float)(this.maxRangedAttackTime - this.attackTimeVariance) + (float)this.attackTimeVariance));
        }
    }

    private void attackEntityWithRangedAttack(EntityLivingBase target, float distanceFactor) {
        Item gun = this.entityHost.func_184614_ca().func_77973_b();
        if (gun instanceof GenericGun) {
            EnumDifficulty difficulty = this.entityHost.field_70170_p.func_175659_aa();
            float acc = 1.0f;
            float dmg = 1.0f;
            switch (difficulty) {
                case EASY: {
                    acc = 1.3f;
                    dmg = 0.6f;
                    break;
                }
                case NORMAL: {
                    acc = 1.15f;
                    dmg = 0.8f;
                    break;
                }
                case HARD: {
                    acc = 1.0f;
                    dmg = 1.0f;
                    break;
                }
            }
            ((GenericGun)gun).fireWeaponFromNPC((EntityLivingBase)this.entityHost, dmg, acc);
        }
    }

    @Nullable
    public static void applyAI(EntityLiving e) {
        Item item;
        if (!ConfigHandler.useTGunsMod) {
            return;
        }
        if (AI_attackTime == null) {
            AI_attackTime = ReflectionUtils.getField(GenericGun.class, (String)"AI_attackTime");
        }
        if (AI_burstCount == null) {
            AI_burstCount = ReflectionUtils.getField(GenericGun.class, (String)"AI_burstCount");
        }
        if (AI_burstAttackTime == null) {
            AI_burstAttackTime = ReflectionUtils.getField(GenericGun.class, (String)"AI_burstAttackTime");
        }
        if ((item = e.func_184614_ca().func_77973_b()) instanceof GenericGun) {
            GenericGun gun = (GenericGun)item;
            int time = (Integer)ReflectionUtils.getFieldValue((Field)AI_attackTime, (Object)gun);
            e.field_70714_bg.func_75776_a(0, (EntityAIBase)new EntityAITechGuns(e, time / 3, time, gun.getAI_attackRange(), (Integer)ReflectionUtils.getFieldValue((Field)AI_burstCount, (Object)gun), (Integer)ReflectionUtils.getFieldValue((Field)AI_burstAttackTime, (Object)gun)));
        }
    }
}

