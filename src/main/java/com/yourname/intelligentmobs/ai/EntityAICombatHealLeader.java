package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntityGhoul;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.List;

/**
 * Combat healing AI for leaders — identical behaviour to EntityAICombatHeal.
 *
 * Activates when:
 *   - A melee-damage trigger is set (hasCombatHealTrigger)
 *   - Health is below 50 %
 *   - Has food
 *   - Not in water
 *   - canEatFood() cooldown has elapsed
 *   - At least one threat is nearby
 *
 * While active: flees from nearest threat, eats food, spawns heart particles on success.
 */
public class EntityAICombatHealLeader extends EntityAIBase {

    private final EntityLeaderBase leader;
    private final World world;
    private int eatTimer;
    private boolean isEating;
    private ItemStack originalHeldItem;

    private static final int    EAT_TIME      = 10; // 0.5 s eating animation
    private static final double FLEE_DISTANCE = 8.0;

    public EntityAICombatHealLeader(EntityLeaderBase leader) {
        this.leader = leader;
        this.world  = leader.world;
        this.setMutexBits(0); // No mutex — allow concurrent attack
        this.eatTimer = 0;
        this.isEating = false;
    }

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    @Override
    public boolean shouldExecute() {
        if (!leader.hasCombatHealTrigger()) return false;
        if (leader.getHealth() >= leader.getMaxHealth() * 0.5f) {
            leader.consumeCombatHealTrigger();
            return false;
        }
        if (leader.getFoodCount() <= 0) {
            leader.consumeCombatHealTrigger();
            return false;
        }
        if (leader.isInWater()) return false;
        if (!leader.canEatFood()) {
            leader.consumeCombatHealTrigger();
            return false;
        }
        if (!isThreatsNearby()) {
            leader.consumeCombatHealTrigger();
            return false;
        }
        return true;
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (leader.getFoodCount() <= 0 && !isEating) return false;
        if (!isThreatsNearby()) return false;
        return leader.getHealth() < leader.getMaxHealth() * 0.5f || isEating;
    }

    @Override
    public void startExecuting() {
        leader.consumeCombatHealTrigger();
        startEating();
    }

    @Override
    public void updateTask() {
        // Flee from nearest threat
        EntityLivingBase threat = findNearestThreat();
        if (threat != null) {
            double dx   = leader.posX - threat.posX;
            double dz   = leader.posZ - threat.posZ;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > 0.1) {
                leader.getNavigator().tryMoveToXYZ(
                    leader.posX + (dx / dist) * FLEE_DISTANCE,
                    leader.posY,
                    leader.posZ + (dz / dist) * FLEE_DISTANCE,
                    1.2D
                );
            }
            leader.getLookHelper().setLookPositionWithEntity(threat, 30.0F, 30.0F);
        }

        // Eating
        if (isEating) {
            eatTimer++;

            if (eatTimer % 4 == 0 && !world.isRemote) {
                ItemStack foodStack = leader.getHeldItemMainhand();
                if (!foodStack.isEmpty()) {
                    WorldServer ws = (WorldServer) world;
                    for (int i = 0; i < 3; i++) {
                        double ox = (leader.getRNG().nextDouble() - 0.5) * 0.1;
                        double oy =  leader.getRNG().nextDouble()        * 0.1 + 0.1;
                        double oz = (leader.getRNG().nextDouble() - 0.5) * 0.1;
                        ws.spawnParticle(EnumParticleTypes.ITEM_CRACK,
                            leader.posX + ox,
                            leader.posY + leader.getEyeHeight() - 0.3,
                            leader.posZ + oz,
                            1, ox * 0.2, oy * 0.2, oz * 0.2, 0.15,
                            Item.getIdFromItem(foodStack.getItem()),
                            foodStack.getMetadata());
                    }
                }
            }

            if (eatTimer >= EAT_TIME) {
                finishEating();
                if (leader.getFoodCount() > 0 && leader.canEatFood()
                        && leader.getHealth() < leader.getMaxHealth() * 0.5f) {
                    startEating();
                }
            }
        } else if (leader.getFoodCount() > 0 && leader.canEatFood()) {
            startEating();
        }
    }

    @Override
    public void resetTask() {
        if (isEating) {
            restoreHeldItem();
            leader.setEatingDuringRetreat(false);
            isEating = false;
        }
        eatTimer = 0;
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void startEating() {
        eatTimer         = 0;
        isEating         = true;
        originalHeldItem = leader.getHeldItemMainhand().copy();
        Item foodItem    = Item.REGISTRY.getObject(new ResourceLocation(leader.getFoodID()));
        if (foodItem != null) {
            leader.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(foodItem));
        }
        leader.setEatingDuringRetreat(true);
    }

    private void finishEating() {
        if (!world.isRemote) {
            leader.heal(4.0F);
            leader.setFoodCount(leader.getFoodCount() - 1);
            leader.playSound(net.minecraft.util.SoundEvent.REGISTRY.getObject(
                new ResourceLocation("minecraft:entity.generic.eat")), 1.0F, 1.0F);

            WorldServer ws = (WorldServer) world;
            for (int i = 0; i < 6; i++) {
                double ox = (leader.getRNG().nextDouble() - 0.5) * 0.6;
                double oz = (leader.getRNG().nextDouble() - 0.5) * 0.6;
                ws.spawnParticle(EnumParticleTypes.HEART,
                    leader.posX + ox,
                    leader.posY + leader.getEyeHeight() + 0.4,
                    leader.posZ + oz,
                    1, 0, 0.1, 0, 0, new int[0]);
            }
        }
        restoreHeldItem();
        leader.setEatingDuringRetreat(false);
        isEating = false;
    }

    private void restoreHeldItem() {
        if (originalHeldItem != null) {
            leader.setHeldItem(EnumHand.MAIN_HAND, originalHeldItem);
            originalHeldItem = null;
        }
    }

    private boolean isThreatsNearby() {
        if (leader.getAttackTarget() != null) return true;
        List<EntityGhoul> ghouls = world.getEntitiesWithinAABB(
            EntityGhoul.class,
            leader.getEntityBoundingBox().grow(15.0, 5.0, 15.0));
        return !ghouls.isEmpty();
    }

    private EntityLivingBase findNearestThreat() {
        EntityLivingBase nearest = null;
        double minDist = Double.MAX_VALUE;

        List<EntityGhoul> ghouls = world.getEntitiesWithinAABB(
            EntityGhoul.class,
            leader.getEntityBoundingBox().grow(15.0, 5.0, 15.0));
        for (EntityGhoul g : ghouls) {
            double d = leader.getDistance(g);
            if (d < minDist) { minDist = d; nearest = g; }
        }

        EntityLivingBase target = leader.getAttackTarget();
        if (target != null && leader.getDistance(target) < minDist) nearest = target;

        return nearest;
    }
}
