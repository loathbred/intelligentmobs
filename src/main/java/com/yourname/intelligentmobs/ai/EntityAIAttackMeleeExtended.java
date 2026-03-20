package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.pathfinding.Path;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Extended melee attack AI that uses custom reach distance for soldiers and leaders
 * Based on EntityAIAttackMelee but with support for extended reach
 */
public class EntityAIAttackMeleeExtended extends EntityAIBase {
    private final EntityCreature attacker;
    private final double speedAmplifier;
    private final boolean longMemory;
    private Path path;
    private double targetX;
    private double targetY;
    private double targetZ;
    private int delayCounter;
    private int ticksUntilNextAttack;
    private long lastPathSetTime;

    public EntityAIAttackMeleeExtended(EntityCreature creature, double speedIn, boolean useLongMemory) {
        this.attacker = creature;
        this.speedAmplifier = speedIn;
        this.longMemory = useLongMemory;
        this.setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        EntityLivingBase target = this.attacker.getAttackTarget();

        if (target == null) {
            return false;
        } else if (!target.isEntityAlive()) {
            return false;
        } else {
            this.path = this.attacker.getNavigator().getPathToEntityLiving(target);

            if (this.path != null) {
                return true;
            } else {
                return this.getAttackReachSqr(target) >= this.attacker.getDistanceSq(target.posX, target.getEntityBoundingBox().minY, target.posZ);
            }
        }
    }

    @Override
    public boolean shouldContinueExecuting() {
        EntityLivingBase target = this.attacker.getAttackTarget();

        if (target == null) {
            return false;
        } else if (!target.isEntityAlive()) {
            return false;
        } else if (!this.longMemory) {
            return !this.attacker.getNavigator().noPath();
        } else {
            return this.attacker.isWithinHomeDistanceFromPosition(new BlockPos(target));
        }
    }

    @Override
    public void startExecuting() {
        this.attacker.getNavigator().setPath(this.path, this.speedAmplifier);
        this.delayCounter = 0;
        this.ticksUntilNextAttack = 0;
    }

    @Override
    public void resetTask() {
        EntityLivingBase target = this.attacker.getAttackTarget();

        if (target instanceof net.minecraft.entity.player.EntityPlayer) {
            net.minecraft.entity.player.EntityPlayer player = (net.minecraft.entity.player.EntityPlayer) target;
            if (player.isSpectator() || player.isCreative()) {
                this.attacker.setAttackTarget(null);
            }
        }

        this.attacker.getNavigator().clearPath();
    }

    @Override
    public void updateTask() {
        EntityLivingBase target = this.attacker.getAttackTarget();
        if (target == null) return; // concurrent AI (e.g. EntityAIRetreat) may clear target mid-tick
        this.attacker.getLookHelper().setLookPositionWithEntity(target, 30.0F, 30.0F);
        double distanceSq = this.attacker.getDistanceSq(target.posX, target.getEntityBoundingBox().minY, target.posZ);
        --this.delayCounter;

        if ((this.longMemory || this.attacker.getEntitySenses().canSee(target)) &&
            this.delayCounter <= 0 &&
            ((this.targetX == 0.0D && this.targetY == 0.0D && this.targetZ == 0.0D) ||
             target.getDistanceSq(this.targetX, this.targetY, this.targetZ) >= 1.0D ||
             this.attacker.getRNG().nextFloat() < 0.05F)) {

            this.targetX = target.posX;
            this.targetY = target.getEntityBoundingBox().minY;
            this.targetZ = target.posZ;
            this.delayCounter = 4 + this.attacker.getRNG().nextInt(7);

            if (distanceSq > 1024.0D) {
                this.delayCounter += 10;
            } else if (distanceSq > 256.0D) {
                this.delayCounter += 5;
            }

            if (!this.attacker.getNavigator().tryMoveToEntityLiving(target, this.speedAmplifier)) {
                this.delayCounter += 15;
            }
        }

        this.ticksUntilNextAttack = Math.max(this.ticksUntilNextAttack - 1, 0);
        this.checkAndPerformAttack(target, distanceSq);
    }

    protected void checkAndPerformAttack(EntityLivingBase target, double distanceSq) {
        double attackReachSq = this.getAttackReachSqr(target);

        if (distanceSq <= attackReachSq && this.ticksUntilNextAttack <= 0) {
            // Attack regardless of shield state - let Minecraft's damage system handle blocking
            this.ticksUntilNextAttack = 15; // 1.33x attack speed (15 ticks instead of 20)
            this.attacker.swingArm(net.minecraft.util.EnumHand.MAIN_HAND);
            this.attacker.attackEntityAsMob(target);
        }
    }

    /**
     * Get attack reach squared, using extended reach for soldiers and leaders
     */
    protected double getAttackReachSqr(EntityLivingBase target) {
        double baseReach;

        // Check if attacker has extended reach
        if (this.attacker instanceof EntitySoldierBase) {
            baseReach = ((EntitySoldierBase) this.attacker).getAttackReachDistance();
        } else if (this.attacker instanceof EntityLeaderBase) {
            baseReach = ((EntityLeaderBase) this.attacker).getAttackReachDistance();
        } else {
            // Default reach calculation
            baseReach = this.attacker.width * 2.0F * this.attacker.width * 2.0F + target.width;
            return baseReach;
        }

        // Square the reach and add target width
        return baseReach * baseReach + target.width;
    }
}
