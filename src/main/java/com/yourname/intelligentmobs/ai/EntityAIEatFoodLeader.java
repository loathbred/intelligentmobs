package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntityGhoul;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.List;

/**
 * Passive healing AI for leaders
 * - Only activates when NOT in combat (no attack target, no threats nearby)
 * - Eats when health < max health
 * - Stands still to eat
 * - Combat healing is handled by EntityAICombatHealLeader
 */
public class EntityAIEatFoodLeader extends EntityAIBase {
    private final EntityLeaderBase leader;
    private final World world;
    private int eatTimer;
    private ItemStack originalHeldItem;
    private static final int EAT_TIME = 10; // 0.5 s eating animation

    public EntityAIEatFoodLeader(EntityLeaderBase leader) {
        this.leader = leader;
        this.world = leader.world;
        this.setMutexBits(3); // Movement + interaction mutex
        this.eatTimer = 0;
    }

    @Override
    public boolean shouldExecute() {
        // Don't eat if at full health
        if (leader.getHealth() >= leader.getMaxHealth()) {
            return false;
        }

        // Don't eat if no food
        if (leader.getFoodCount() <= 0) {
            return false;
        }

        // Don't eat while in water (prevents continuous eating without healing)
        if (leader.isInWater()) {
            return false;
        }

        // PASSIVE ONLY: Don't eat if in combat (combat healing handled by EntityAICombatHealLeader)
        if (leader.getAttackTarget() != null || isThreatsNearby()) {
            return false;
        }

        return true;
    }

    @Override
    public boolean shouldContinueExecuting() {
        // Stop immediately if attacked or threatened
        if (leader.getAttackTarget() != null || isThreatsNearby()) {
            return false;
        }

        // Continue eating if timer not finished
        return eatTimer > 0 && eatTimer < EAT_TIME;
    }

    @Override
    public void startExecuting() {
        eatTimer = 0;
        leader.getNavigator().clearPath(); // Stop moving while eating

        // Store original held item and signal to updateMainhandItem to back off
        originalHeldItem = leader.getHeldItemMainhand().copy();
        leader.setEatingDuringRetreat(true);

        // Get food item and set it in hand
        Item foodItem = Item.REGISTRY.getObject(new ResourceLocation(leader.getFoodID()));
        if (foodItem != null) {
            leader.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(foodItem));
        }
    }

    @Override
    public void updateTask() {
        eatTimer++;

        // Stop moving while eating
        leader.getNavigator().clearPath();

        // Add eating particles every 4 ticks
        if (eatTimer % 4 == 0 && !world.isRemote) {
            ItemStack foodStack = leader.getHeldItemMainhand();
            if (!foodStack.isEmpty()) {
                // Spawn item crack particles
                WorldServer worldServer = (WorldServer) world;
                for (int i = 0; i < 5; i++) {
                    double offsetX = (leader.getRNG().nextDouble() - 0.5) * 0.1;
                    double offsetY = leader.getRNG().nextDouble() * 0.1 + 0.1;
                    double offsetZ = (leader.getRNG().nextDouble() - 0.5) * 0.1;

                    worldServer.spawnParticle(
                        EnumParticleTypes.ITEM_CRACK,
                        leader.posX + offsetX,
                        leader.posY + leader.getEyeHeight() - 0.3,
                        leader.posZ + offsetZ,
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
            leader.rotationPitch = leader.rotationPitch + 2.0F;
        } else {
            leader.rotationPitch = leader.rotationPitch - 2.0F;
        }

        // Complete eating after timer
        if (eatTimer >= EAT_TIME) {
            consumeFood();
            restoreHand();
            eatTimer = 0;
        }
    }

    @Override
    public void resetTask() {
        eatTimer = 0;
        restoreHand();
    }

    private void restoreHand() {
        leader.setEatingDuringRetreat(false);
        if (originalHeldItem != null) {
            leader.setHeldItem(EnumHand.MAIN_HAND, originalHeldItem);
            originalHeldItem = null;
        } else {
            leader.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
        }
    }

    private void consumeFood() {
        if (leader.getFoodCount() <= 0) {
            return;
        }

        // Get food item
        Item foodItem = Item.REGISTRY.getObject(new ResourceLocation(leader.getFoodID()));
        if (foodItem == null) {
            return;
        }

        // Consume food
        leader.setFoodCount(leader.getFoodCount() - 1);

        // Heal based on food type (for now, bread heals 4 health)
        float healAmount = getFoodHealAmount(foodItem);
        leader.heal(healAmount);

        // Play eating sound
        leader.playSound(net.minecraft.util.SoundEvent.REGISTRY.getObject(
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
            leader.getEntityBoundingBox().grow(10.0, 5.0, 10.0)
        );
        return !ghouls.isEmpty();
    }

}
