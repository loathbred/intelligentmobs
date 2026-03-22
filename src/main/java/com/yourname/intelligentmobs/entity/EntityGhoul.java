package com.yourname.intelligentmobs.entity;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.ai.EntityAIGhoulBlockBreaking;
import com.yourname.intelligentmobs.clan.Clan;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.*;
import net.minecraft.entity.monster.*;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * Ghoul mob - hostile to all mobs except ghouls, spiders, creepers, and endermen
 * Burns in sun, gets Wither 3 during day
 * Has random spawn buffs and attack debuffs
 */
public class EntityGhoul extends EntityMob {
    private int retargetTimer = 0; // Timer for retargeting closest mob
    private boolean resourcesGivenToClan = false; // Track if resources were given to prevent item drops

    public EntityGhoul(World worldIn) {
        super(worldIn);
        this.setSize(0.6F, 1.95F);
    }

    @Override
    protected void initEntityAI() {
        this.tasks.addTask(0, new EntityAISwimming(this));
        this.tasks.addTask(1, new EntityAIGhoulBlockBreaking(this));
        this.tasks.addTask(2, new EntityAIAttackMelee(this, 1.0D, false));
        this.tasks.addTask(5, new EntityAIMoveTowardsRestriction(this, 1.0D));
        this.tasks.addTask(7, new EntityAIWander(this, 1.0D));
        this.tasks.addTask(8, new EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        this.tasks.addTask(8, new EntityAILookIdle(this));

        // Target players
        this.targetTasks.addTask(1, new EntityAIHurtByTarget(this, false));
        this.targetTasks.addTask(2, new EntityAINearestAttackableTarget(this, EntityPlayer.class, true));

        // Target all mobs except ghouls, spiders, creepers, endermen
        this.targetTasks.addTask(3, new EntityAINearestAttackableTarget(this, EntityMob.class, 10, true, false,
            (entity) -> {
                return !(entity instanceof EntityGhoul) &&
                       !(entity instanceof EntitySpider) &&
                       !(entity instanceof EntityCreeper) &&
                       !(entity instanceof EntityEnderman);
            }));

        // Target villagers
        this.targetTasks.addTask(3, new EntityAINearestAttackableTarget(this, EntityVillager.class, false));

        // Target all other living entities (animals, etc.)
        this.targetTasks.addTask(4, new EntityAINearestAttackableTarget(this, EntityLiving.class, 10, true, false,
            (entity) -> {
                return !(entity instanceof EntityGhoul) &&
                       !(entity instanceof EntitySpider) &&
                       !(entity instanceof EntityCreeper) &&
                       !(entity instanceof EntityEnderman) &&
                       !(entity instanceof EntityMob); // Already covered by task 3
            }));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(35.0D);
        this.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.23D); // Zombie speed
        this.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(3.0D); // Zombie damage
        this.getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(2.0D);
        this.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(20.0D); // 20 health
    }

    @Override
    @Nullable
    public IEntityLivingData onInitialSpawn(DifficultyInstance difficulty, @Nullable IEntityLivingData livingdata) {
        livingdata = super.onInitialSpawn(difficulty, livingdata);
        Random rand = this.getRNG();

        // 20% chance for each permanent buff (can have multiple)
        if (rand.nextDouble() < 0.20) {
            this.addPotionEffect(new PotionEffect(MobEffects.SPEED, Integer.MAX_VALUE, 0, false, false));
        }
        if (rand.nextDouble() < 0.20) {
            this.addPotionEffect(new PotionEffect(MobEffects.STRENGTH, Integer.MAX_VALUE, 0, false, false));
        }
        if (rand.nextDouble() < 0.20) {
            this.addPotionEffect(new PotionEffect(MobEffects.REGENERATION, Integer.MAX_VALUE, 0, false, false));
        }

        return livingdata;
    }

    @Override
    public boolean attackEntityAsMob(Entity entityIn) {
        boolean attacked = super.attackEntityAsMob(entityIn);

        if (attacked && entityIn instanceof EntityLivingBase) {
            EntityLivingBase target = (EntityLivingBase) entityIn;
            Random rand = this.getRNG();
            double chance = rand.nextDouble();

            // 5% chance for each debuff (only 1 per bite)
            if (chance < 0.05) {
                target.addPotionEffect(new PotionEffect(MobEffects.POISON, 100, 0)); // 5 seconds
            } else if (chance < 0.10) {
                target.addPotionEffect(new PotionEffect(MobEffects.HUNGER, 100, 0));
            } else if (chance < 0.15) {
                target.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 100, 0));
            } else if (chance < 0.20) {
                target.addPotionEffect(new PotionEffect(MobEffects.WEAKNESS, 100, 0));
            } else if (chance < 0.25) {
                target.addPotionEffect(new PotionEffect(MobEffects.BLINDNESS, 100, 0));
            } else if (chance < 0.30) {
                target.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, 100, 0));
            }
            // 70% chance nothing (0.30 to 1.00)
        }

        return attacked;
    }

    @Override
    public void onLivingUpdate() {
        // Apply Wither 3 during day, burn in sun like zombies
        if (this.world.isDaytime() && !this.world.isRemote) {
            float brightness = this.getBrightness();

            if (brightness > 0.5F && this.rand.nextFloat() * 30.0F < (brightness - 0.4F) * 2.0F) {
                boolean shouldBurn = true;

                // Check if wearing helmet
                ItemStack helmet = this.getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.HEAD);
                if (!helmet.isEmpty()) {
                    if (helmet.isItemStackDamageable()) {
                        helmet.setItemDamage(helmet.getItemDamage() + this.rand.nextInt(2));
                        if (helmet.getItemDamage() >= helmet.getMaxDamage()) {
                            this.renderBrokenItemStack(helmet);
                            this.setItemStackToSlot(net.minecraft.inventory.EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
                        }
                    }
                    shouldBurn = false;
                }

                if (shouldBurn) {
                    this.setFire(8);
                }
            }

            // Apply Wither 3 only when exposed to sunlight (not underground or indoors)
            if (this.world.canSeeSky(this.getPosition()) && !this.isPotionActive(MobEffects.WITHER)) {
                this.addPotionEffect(new PotionEffect(MobEffects.WITHER, 100, 2, false, false)); // Wither 3
            }
        }

        // Lightweight retargeting - switch to closest mob every 2-3 seconds
        if (!this.world.isRemote) {
            retargetTimer++;
            if (retargetTimer >= 50) { // Every 2.5 seconds
                retargetTimer = 0;
                retargetClosestMob();
            }
        }

        super.onLivingUpdate();
    }

    @Override
    public void onDeath(DamageSource cause) {
        super.onDeath(cause);

        if (!this.world.isRemote) {
            Entity killer = cause.getTrueSource();

            // Check if killed by leader or soldier
            if (killer instanceof EntityLeaderBase || killer instanceof EntitySoldierBase) {
                Clan clan = null;

                if (killer instanceof EntityLeaderBase) {
                    clan = ((EntityLeaderBase) killer).getClan();
                } else if (killer instanceof EntitySoldierBase) {
                    clan = ((EntitySoldierBase) killer).getClan();
                }

                if (clan != null) {
                    // Add 1 bone and 1 rotten flesh to clan resources
                    clan.addResource(Clan.RESOURCE_BONE, 1);
                    clan.addResource(Clan.RESOURCE_ROTTEN_FLESH, 1);

                    // Mark that resources were given to prevent item drops
                    resourcesGivenToClan = true;

                    IntelligentMobsMod.logger.info(
                        clan.getClanName() + " gained 1 bone and 1 rotten flesh from ghoul kill" +
                        " (Bone: " + clan.getResource(Clan.RESOURCE_BONE) +
                        ", Rotten Flesh: " + clan.getResource(Clan.RESOURCE_ROTTEN_FLESH) + ")"
                    );
                }
            }
        }
    }

    @Override
    protected void dropFewItems(boolean wasRecentlyHit, int lootingModifier) {
        // Don't drop anything if resources were given to clan
        if (resourcesGivenToClan) {
            return;
        }

        // Don't drop anything during daytime
        if (this.world.isDaytime()) {
            return;
        }

        // Drop rotten flesh (0-1)
        int fleshCount = this.rand.nextInt(2); // 0 or 1
        for (int i = 0; i < fleshCount; i++) {
            this.dropItem(Items.ROTTEN_FLESH, 1);
        }

        // Drop bones (0-1)
        int boneCount = this.rand.nextInt(2); // 0 or 1
        for (int i = 0; i < boneCount; i++) {
            this.dropItem(Items.BONE, 1);
        }
    }

    @Override
    @Nullable
    protected ResourceLocation getLootTable() {
        return null; // Use dropFewItems instead of loot table
    }

    @Override
    protected boolean isValidLightLevel() {
        return true; // Allow spawning in any light level (we handle day/night in spawn handler)
    }

    @Override
    public int getMaxSpawnedInChunk() {
        return 4;
    }

    @Override
    protected boolean canDespawn() {
        return true;
    }

    /**
     * Lightweight retargeting - switch to closest valid target
     * Called every 2.5 seconds for minimal CPU impact
     */
    private void retargetClosestMob() {
        EntityLivingBase closestTarget = null;
        double closestDistance = 16.0D; // Search within 16 blocks

        // Create copy to avoid ConcurrentModificationException
        java.util.List<Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);
        for (Entity entity : entityList) {
            if (entity instanceof EntityLivingBase && entity != this) {
                EntityLivingBase living = (EntityLivingBase) entity;

                // Skip if not a valid target (same filters as AI tasks)
                if (living instanceof EntityGhoul) {
                    continue; // Don't attack other ghouls
                }
                if (living instanceof EntitySpider || living instanceof EntityCreeper || living instanceof EntityEnderman) {
                    continue; // Don't attack spiders, creepers, or endermen
                }

                // Check if within range and can be seen
                double distance = this.getDistance(living);
                if (distance < closestDistance && this.getEntitySenses().canSee(living)) {
                    closestDistance = distance;
                    closestTarget = living;
                }
            }
        }

        // Switch to closest target if found
        if (closestTarget != null) {
            this.setAttackTarget(closestTarget);
        }
    }
}

