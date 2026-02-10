package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntityGhoul;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.List;

/**
 * AI task that makes soldiers eat food to regenerate health
 * - Eats when health < max health
 * - In combat: only eat if 5+ blocks from nearest threat
 * - Out of combat: eat freely
 * - Consumes food from inventory and heals
 */
public class EntityAIEatFood extends EntityAIBase {
    private final EntitySoldierBase soldier;
    private final World world;
    private int eatTimer;
    private ItemStack originalHeldItem;
    private static final int EAT_TIME = 32; // Same as player eating time
    private static final double COMBAT_SAFE_DISTANCE = 5.0;

    public EntityAIEatFood(EntitySoldierBase soldier) {
        this.soldier = soldier;
        this.world = soldier.world;
        this.setMutexBits(3); // Movement + interaction mutex
        this.eatTimer = 0;
    }

    @Override
    public boolean shouldExecute() {
        // Don't eat if at full health
        if (soldier.getHealth() >= soldier.getMaxHealth()) {
            return false;
        }

        // Don't eat if no food
        if (soldier.getFoodCount() <= 0) {
            return false;
        }

        // Don't eat while in water (prevents continuous eating without healing)
        if (soldier.isInWater()) {
            return false;
        }

        // Check if in combat
        boolean inCombat = soldier.getAttackTarget() != null || isThreatsNearby();

        // If in combat, only eat if 5+ blocks from threats
        if (inCombat) {
            double distanceToNearestThreat = getDistanceToNearestThreat();
            return distanceToNearestThreat >= COMBAT_SAFE_DISTANCE;
        }

        // Out of combat, eat freely
        return true;
    }

    @Override
    public boolean shouldContinueExecuting() {
        // Continue eating if timer not finished
        if (eatTimer > 0 && eatTimer < EAT_TIME) {
            return true;
        }

        // Don't continue if at full health or no food
        return false;
    }

    @Override
    public void startExecuting() {
        eatTimer = 0;
        soldier.getNavigator().clearPath(); // Stop moving while eating

        // Store original held item
        originalHeldItem = soldier.getHeldItemMainhand().copy();

        // Get food item and set it in hand
        Item foodItem = Item.REGISTRY.getObject(new ResourceLocation(soldier.getFoodID()));
        if (foodItem != null) {
            soldier.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(foodItem));
        }
    }

    @Override
    public void updateTask() {
        eatTimer++;

        // Stop moving while eating
        soldier.getNavigator().clearPath();

        // Add eating particles every 4 ticks
        if (eatTimer % 4 == 0 && !world.isRemote) {
            ItemStack foodStack = soldier.getHeldItemMainhand();
            if (!foodStack.isEmpty()) {
                // Spawn item crack particles
                WorldServer worldServer = (WorldServer) world;
                for (int i = 0; i < 5; i++) {
                    double offsetX = (soldier.getRNG().nextDouble() - 0.5) * 0.1;
                    double offsetY = soldier.getRNG().nextDouble() * 0.1 + 0.1;
                    double offsetZ = (soldier.getRNG().nextDouble() - 0.5) * 0.1;

                    worldServer.spawnParticle(
                        EnumParticleTypes.ITEM_CRACK,
                        soldier.posX + offsetX,
                        soldier.posY + soldier.getEyeHeight() - 0.3,
                        soldier.posZ + offsetZ,
                        1,
                        offsetX * 0.2,
                        offsetY * 0.2,
                        offsetZ * 0.2,
                        0.15,
                        Item.getIdFromItem(foodStack.getItem()),
                        foodStack.getMetadata()
                    );
                }
            }
        }

        // Add slight head bobbing animation
        if (eatTimer % 8 < 4) {
            soldier.rotationPitch = soldier.rotationPitch + 2.0F;
        } else {
            soldier.rotationPitch = soldier.rotationPitch - 2.0F;
        }

        // Complete eating after timer
        if (eatTimer >= EAT_TIME) {
            consumeFood();
            // Restore original held item
            if (originalHeldItem != null) {
                soldier.setHeldItem(EnumHand.MAIN_HAND, originalHeldItem);
                originalHeldItem = null;
            } else {
                soldier.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
            }
            eatTimer = 0;
        }
    }

    @Override
    public void resetTask() {
        eatTimer = 0;

        // Restore original held item if interrupted
        if (originalHeldItem != null) {
            soldier.setHeldItem(EnumHand.MAIN_HAND, originalHeldItem);
            originalHeldItem = null;
        }
    }

    private void consumeFood() {
        if (soldier.getFoodCount() <= 0) {
            return;
        }

        // Get food item
        Item foodItem = Item.REGISTRY.getObject(new ResourceLocation(soldier.getFoodID()));
        if (foodItem == null) {
            return;
        }

        // Consume food
        soldier.setFoodCount(soldier.getFoodCount() - 1);

        // Heal based on food type (for now, bread heals 4 health)
        float healAmount = getFoodHealAmount(foodItem);
        soldier.heal(healAmount);

        // Play eating sound
        soldier.playSound(net.minecraft.util.SoundEvent.REGISTRY.getObject(
            new ResourceLocation("minecraft:entity.generic.eat")), 1.0F, 1.0F);
    }

    private float getFoodHealAmount(Item foodItem) {
        // For testing: bread heals 4 health
        if (foodItem == Items.BREAD) {
            return 4.0F;
        }

        // Default heal amount
        return 2.0F;
    }

    private boolean isThreatsNearby() {
        List<EntityGhoul> ghouls = world.getEntitiesWithinAABB(
            EntityGhoul.class,
            soldier.getEntityBoundingBox().grow(10.0, 5.0, 10.0)
        );
        return !ghouls.isEmpty();
    }

    private double getDistanceToNearestThreat() {
        List<EntityGhoul> ghouls = world.getEntitiesWithinAABB(
            EntityGhoul.class,
            soldier.getEntityBoundingBox().grow(15.0, 5.0, 15.0)
        );

        if (ghouls.isEmpty()) {
            return Double.MAX_VALUE;
        }

        double minDistance = Double.MAX_VALUE;
        for (EntityGhoul ghoul : ghouls) {
            double distance = soldier.getDistance(ghoul);
            if (distance < minDistance) {
                minDistance = distance;
            }
        }

        return minDistance;
    }
}
