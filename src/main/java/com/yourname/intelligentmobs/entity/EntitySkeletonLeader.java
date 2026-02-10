package com.yourname.intelligentmobs.entity;

import net.minecraft.entity.IRangedAttackMob;
import net.minecraft.entity.ai.EntityAIAttackRangedBow;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class EntitySkeletonLeader extends EntityLeaderBase implements IRangedAttackMob {

    public EntitySkeletonLeader(World worldIn) {
        super(worldIn);
        this.setSize(0.6F, 1.99F);
    }

    @Override
    protected void initEntityAI() {
        this.tasks.addTask(0, new EntityAISwimming(this));
        this.tasks.addTask(2, new EntityAIAttackRangedBow(this, 1.0D, 20, 15.0F));
        this.tasks.addTask(5, new net.minecraft.entity.ai.EntityAIMoveTowardsRestriction(this, 1.0D));
        this.tasks.addTask(7, new net.minecraft.entity.ai.EntityAIWander(this, 1.0D));
        this.tasks.addTask(8, new net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        this.tasks.addTask(8, new net.minecraft.entity.ai.EntityAILookIdle(this));
        
        this.targetTasks.addTask(1, new net.minecraft.entity.ai.EntityAIHurtByTarget(this, false));
        this.targetTasks.addTask(2, new net.minecraft.entity.ai.EntityAINearestAttackableTarget(this, EntityPlayer.class, true));
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        this.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
    }

    @Override
    protected String getRace() {
        return "skeleton";
    }

    @Override
    protected ItemStack getLeaderHelmet() {
        ItemStack helmet = new ItemStack(Items.IRON_HELMET);
        if (!helmet.hasTagCompound()) {
            helmet.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        }
        helmet.getTagCompound().setString("LeaderType", "skeleton");
        return helmet;
    }

    public void attackEntityWithRangedAttack(net.minecraft.entity.EntityLivingBase target, float distanceFactor) {
        net.minecraft.entity.projectile.EntityArrow arrow = new net.minecraft.entity.projectile.EntityTippedArrow(this.world, this);
        double d0 = target.posX - this.posX;
        double d1 = target.getEntityBoundingBox().minY + (double)(target.height / 3.0F) - arrow.posY;
        double d2 = target.posZ - this.posZ;
        double d3 = (double)net.minecraft.util.math.MathHelper.sqrt(d0 * d0 + d2 * d2);
        arrow.shoot(d0, d1 + d3 * 0.20000000298023224D, d2, 1.6F, (float)(14 - this.world.getDifficulty().ordinal() * 4));
        this.playSound(net.minecraft.init.SoundEvents.ENTITY_SKELETON_SHOOT, 1.0F, 1.0F / (this.getRNG().nextFloat() * 0.4F + 0.8F));
        this.world.spawnEntity(arrow);
    }

    public void setSwingingArms(boolean swingingArms) {
    }
}
