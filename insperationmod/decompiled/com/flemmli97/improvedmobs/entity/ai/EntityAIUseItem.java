/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityList
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.entity.SharedMonsterAttributes
 *  net.minecraft.entity.ai.EntityAIAttackRanged
 *  net.minecraft.entity.ai.EntityAIAttackRangedBow
 *  net.minecraft.entity.ai.EntityAIBase
 *  net.minecraft.init.Items
 *  net.minecraft.item.ItemStack
 *  net.minecraft.util.EnumHand
 *  org.apache.commons.lang3.tuple.Pair
 */
package com.flemmli97.improvedmobs.entity.ai;

import com.flemmli97.improvedmobs.handler.helper.AIUseHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIAttackRanged;
import net.minecraft.entity.ai.EntityAIAttackRangedBow;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import org.apache.commons.lang3.tuple.Pair;

public class EntityAIUseItem
extends EntityAIBase {
    private EntityLiving living;
    private float maxAttackDistance;
    private int attackTime = -1;
    private int seeTime;
    private boolean strafingClockwise;
    private boolean strafingBackwards;
    private int strafingTime = -1;
    private AIUseHelper.ItemAI ai;
    private EnumHand hand;
    private boolean hasBowAI;
    private boolean hasRangedAttack;
    private ItemStack stackMain;
    private ItemStack stackOff;

    public EntityAIUseItem(EntityLiving entity, float maxDistance) {
        this.living = entity;
        float follow = maxDistance;
        if (entity.func_110148_a(SharedMonsterAttributes.field_111265_b) != null) {
            follow = (float)entity.func_110148_a(SharedMonsterAttributes.field_111265_b).func_111126_e();
        }
        maxDistance = Math.min(follow - 3.0f, maxDistance);
        this.maxAttackDistance = maxDistance * maxDistance;
        this.func_75248_a(8);
        entity.field_70714_bg.field_75782_a.forEach(entry -> {
            if (entry.field_75733_a instanceof EntityAIAttackRangedBow || EntityList.func_191301_a((Entity)this.living).toString().equals("primitivemobs:skeleton_warrior")) {
                this.hasBowAI = true;
            }
            if (entry.field_75733_a instanceof EntityAIAttackRanged) {
                this.hasRangedAttack = true;
            }
        });
    }

    public boolean func_75250_a() {
        EntityLivingBase target = this.living.func_70638_az();
        if (target == null || !target.func_70089_S() || this.shouldNotExecute()) {
            return false;
        }
        Pair<AIUseHelper.ItemAI, EnumHand> pair = AIUseHelper.getAI(this.living);
        this.ai = (AIUseHelper.ItemAI)pair.getKey();
        this.hand = (EnumHand)pair.getValue();
        return this.ai != null;
    }

    public void func_75249_e() {
        this.func_75248_a(this.ai.type() == AIUseHelper.ItemType.NONSTRAFINGITEM ? 8 : 3);
        this.stackMain = this.living.func_184614_ca();
        this.stackOff = this.living.func_184592_cb();
    }

    public boolean func_75253_b() {
        EntityLivingBase target = this.living.func_70638_az();
        if (target == null || !target.func_70089_S() || this.shouldNotExecute()) {
            return false;
        }
        if (this.stackMain != this.living.func_184614_ca() || this.stackOff != this.living.func_184592_cb()) {
            Pair<AIUseHelper.ItemAI, EnumHand> pair = AIUseHelper.getAI(this.living);
            this.ai = (AIUseHelper.ItemAI)pair.getKey();
            this.hand = (EnumHand)pair.getValue();
        }
        return this.ai != null;
    }

    public void func_75251_c() {
        this.seeTime = 0;
        this.attackTime = -1;
        this.living.func_184602_cy();
        this.ai = null;
        this.stackMain = null;
        this.stackOff = null;
    }

    public void func_75246_d() {
        EntityLivingBase target = this.living.func_70638_az();
        if (target != null) {
            boolean flag = this.living.func_70635_at().func_75522_a((Entity)target);
            if (this.ai.type() == AIUseHelper.ItemType.STRAFINGITEM) {
                this.moveStrafing(target, flag);
            }
            if (this.living.func_184587_cr() || !this.ai.useHand()) {
                if (!flag && this.seeTime < -60) {
                    this.living.func_184602_cy();
                } else if (flag) {
                    if (this.ai.useHand()) {
                        int i = this.living.func_184612_cw();
                        if (i >= this.ai.maxUseCount()) {
                            this.living.func_184602_cy();
                            this.ai.attack(this.living, target, this.hand);
                            this.attackTime = this.ai.cooldown() * (this.hasRangedAttack ? 2 : 1);
                        }
                    } else if (--this.attackTime <= 0) {
                        this.ai.attack(this.living, target, this.hand);
                        this.living.func_184602_cy();
                        this.attackTime = this.ai.cooldown() * (this.hasRangedAttack ? 2 : 1);
                    }
                }
            } else if (--this.attackTime < 0 && this.seeTime >= -60) {
                this.living.func_184598_c(this.hand);
            }
        }
    }

    private void moveStrafing(EntityLivingBase target, boolean canSee) {
        boolean flag1;
        double d0 = this.living.func_70092_e(target.field_70165_t, target.func_174813_aQ().field_72338_b, target.field_70161_v);
        boolean bl = flag1 = this.seeTime > 0;
        if (canSee != flag1) {
            this.seeTime = 0;
        }
        this.seeTime = canSee ? ++this.seeTime : --this.seeTime;
        if (d0 <= (double)this.maxAttackDistance && this.seeTime >= 20) {
            this.living.func_70661_as().func_75499_g();
            ++this.strafingTime;
        } else {
            this.living.func_70661_as().func_75497_a((Entity)target, 1.0);
            this.strafingTime = -1;
        }
        if (this.strafingTime >= 20) {
            if ((double)this.living.func_70681_au().nextFloat() < 0.3) {
                boolean bl2 = this.strafingClockwise = !this.strafingClockwise;
            }
            if ((double)this.living.func_70681_au().nextFloat() < 0.3) {
                this.strafingBackwards = !this.strafingBackwards;
            }
            this.strafingTime = 0;
        }
        if (this.strafingTime > -1) {
            if (d0 > (double)(this.maxAttackDistance * 0.75f)) {
                this.strafingBackwards = false;
            } else if (d0 < (double)(this.maxAttackDistance * 0.25f)) {
                this.strafingBackwards = true;
            }
            this.living.func_70605_aq().func_188488_a(this.strafingBackwards ? -0.5f : 0.5f, this.strafingClockwise ? 0.5f : -0.5f);
            this.living.func_70625_a((Entity)target, 30.0f, 30.0f);
        } else {
            this.living.func_70671_ap().func_75651_a((Entity)target, 30.0f, 30.0f);
        }
    }

    private boolean shouldNotExecute() {
        return this.hasBowAI && this.living.func_184614_ca().func_77973_b() == Items.field_151031_f;
    }
}

