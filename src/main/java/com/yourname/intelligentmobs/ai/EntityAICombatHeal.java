package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntityGhoul;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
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
 * Combat healing AI for soldiers
 * - Activates when damaged and health drops below 50%
 * - Runs from nearest hostile while eating food to heal
 * - Mutex 0: allows concurrent attack/targeting so soldier can fight while fleeing
 */
public class EntityAICombatHeal extends EntityAIBase {
    private final EntitySoldierBase soldier;
    private final World world;
    private int eatTimer;
    private boolean isEating;
    private ItemStack originalHeldItem;
    private static final int EAT_TIME = 30; // 0.5 s eating animation
    private static final double FLEE_DISTANCE = 8.0;

    public EntityAICombatHeal(EntitySoldierBase soldier) {
        this.soldier = soldier;
        this.world = soldier.world;
        this.setMutexBits(0); // No mutex - allow concurrent attack
        this.eatTimer = 0;
        this.isEating = false;
    }

    @Override
    public boolean shouldExecute() {
        // Retreat takes priority — keep moving rather than stopping to eat
        if (soldier.getLeaderAssignedAction() == com.yourname.intelligentmobs.battle.LeaderAction.RETREAT) return false;
        // Only evaluate when a damage event has set the trigger — zero cost otherwise
        if (!soldier.hasCombatHealTrigger()) return false;
        // Health recovered above 50% before we could act
        if (soldier.getHealth() >= soldier.getMaxHealth() * 0.5f) {
            soldier.consumeCombatHealTrigger();
            return false;
        }
        // No food to heal with
        if (soldier.getFoodCount() <= 0) {
            soldier.consumeCombatHealTrigger();
            return false;
        }
        // Wait until out of water (don't consume)
        if (soldier.isInWater()) return false;
        // On eating cooldown from being hit
        if (!soldier.canEatFood()) {
            soldier.consumeCombatHealTrigger();
            return false;
        }
        // Must be in combat
        if (!isThreatsNearby()) {
            soldier.consumeCombatHealTrigger();
            return false;
        }
        return true;
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (soldier.getFoodCount() <= 0 && !isEating) return false;
        if (!isThreatsNearby()) return false;
        return soldier.getHealth() < soldier.getMaxHealth() * 0.5f || isEating;
    }

    @Override
    public void startExecuting() {
        soldier.consumeCombatHealTrigger();
        startEating();
    }

    @Override
    public void updateTask() {
        // Flee from nearest hostile
        EntityLivingBase nearestThreat = findNearestThreat();
        if (nearestThreat != null) {
            double dx = soldier.posX - nearestThreat.posX;
            double dz = soldier.posZ - nearestThreat.posZ;
            double dist = Math.sqrt(dx * dx + dz * dz);

            if (dist > 0.1) {
                soldier.getNavigator().tryMoveToXYZ(
                    soldier.posX + (dx / dist) * FLEE_DISTANCE,
                    soldier.posY,
                    soldier.posZ + (dz / dist) * FLEE_DISTANCE,
                    1.2D
                );
            }

            // Face the threat while fleeing backwards
            soldier.getLookHelper().setLookPositionWithEntity(nearestThreat, 30.0F, 30.0F);
        }

        // Handle eating
        if (isEating) {
            eatTimer++;

            // Eating particles every 4 ticks
            if (eatTimer % 4 == 0 && !world.isRemote) {
                ItemStack foodStack = soldier.getHeldItemMainhand();
                if (!foodStack.isEmpty()) {
                    WorldServer ws = (WorldServer) world;
                    for (int i = 0; i < 3; i++) {
                        double ox = (soldier.getRNG().nextDouble() - 0.5) * 0.1;
                        double oy = soldier.getRNG().nextDouble() * 0.1 + 0.1;
                        double oz = (soldier.getRNG().nextDouble() - 0.5) * 0.1;
                        ws.spawnParticle(EnumParticleTypes.ITEM_CRACK,
                            soldier.posX + ox,
                            soldier.posY + soldier.getEyeHeight() - 0.3,
                            soldier.posZ + oz,
                            1, ox * 0.2, oy * 0.2, oz * 0.2, 0.15,
                            Item.getIdFromItem(foodStack.getItem()),
                            foodStack.getMetadata());
                    }
                }
            }

            // Complete eating
            if (eatTimer >= EAT_TIME) {
                finishEating();

                // Eat again if still low health and has food
                if (soldier.getFoodCount() > 0 && soldier.canEatFood() &&
                    soldier.getHealth() < soldier.getMaxHealth() * 0.5) {
                    startEating();
                }
            }
        } else if (soldier.getFoodCount() > 0 && soldier.canEatFood()) {
            // Restart eating if was interrupted
            startEating();
        }
    }

    @Override
    public void resetTask() {
        if (isEating) {
            restoreHeldItem();
            soldier.setEatingDuringRetreat(false);
            isEating = false;
        }
        eatTimer = 0;
    }

    private void startEating() {
        eatTimer = 0;
        isEating = true;
        originalHeldItem = soldier.getHeldItemMainhand().copy();
        Item foodItem = Item.REGISTRY.getObject(new ResourceLocation(soldier.getFoodID()));
        if (foodItem != null) {
            soldier.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(foodItem));
        }
        soldier.setEatingDuringRetreat(true);
    }

    private void finishEating() {
        if (!world.isRemote) {
            soldier.heal(4.0F);
            soldier.setFoodCount(soldier.getFoodCount() - 1);
            soldier.playSound(net.minecraft.util.SoundEvent.REGISTRY.getObject(
                new ResourceLocation("minecraft:entity.generic.eat")), 1.0F, 1.0F);

            // Heart particles above the soldier to signal successful heal
            WorldServer ws = (WorldServer) world;
            for (int i = 0; i < 6; i++) {
                double ox = (soldier.getRNG().nextDouble() - 0.5) * 0.6;
                double oz = (soldier.getRNG().nextDouble() - 0.5) * 0.6;
                ws.spawnParticle(EnumParticleTypes.HEART,
                    soldier.posX + ox,
                    soldier.posY + soldier.getEyeHeight() + 0.4,
                    soldier.posZ + oz,
                    1, 0, 0.1, 0, 0, new int[0]);
            }
        }
        restoreHeldItem();
        soldier.setEatingDuringRetreat(false);
        isEating = false;
    }

    private void restoreHeldItem() {
        if (originalHeldItem != null) {
            soldier.setHeldItem(EnumHand.MAIN_HAND, originalHeldItem);
            originalHeldItem = null;
        }
    }

    private boolean isThreatsNearby() {
        if (soldier.getAttackTarget() != null) return true;
        List<EntityGhoul> ghouls = world.getEntitiesWithinAABB(
            EntityGhoul.class,
            soldier.getEntityBoundingBox().grow(15.0, 5.0, 15.0));
        return !ghouls.isEmpty();
    }

    private EntityLivingBase findNearestThreat() {
        EntityLivingBase nearest = null;
        double minDist = Double.MAX_VALUE;

        List<EntityGhoul> ghouls = world.getEntitiesWithinAABB(
            EntityGhoul.class,
            soldier.getEntityBoundingBox().grow(15.0, 5.0, 15.0));
        for (EntityGhoul ghoul : ghouls) {
            double d = soldier.getDistance(ghoul);
            if (d < minDist) {
                minDist = d;
                nearest = ghoul;
            }
        }

        EntityLivingBase target = soldier.getAttackTarget();
        if (target != null && soldier.getDistance(target) < minDist) {
            nearest = target;
        }

        return nearest;
    }
}
