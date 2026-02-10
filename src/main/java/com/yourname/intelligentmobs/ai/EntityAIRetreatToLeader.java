package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.util.PathfindingHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.List;
import java.util.UUID;

/**
 * Enhanced high-priority AI that makes soldiers retreat to their captain's position when:
 * - Health <= 33% (1/3 health)
 * - Too far from captain/leader (> 40 blocks)
 *
 * Features:
 * - Retreats to captain's position (formation) instead of leader
 * - Eats while retreating backwards
 * - Broadcasts help signal to nearby clan soldiers
 * - Can attack while moving backwards
 */
public class EntityAIRetreatToLeader extends EntityAIBase {
    private final EntitySoldierBase soldier;
    private final World world;
    private EntitySoldierBase captain; // Retreat to captain instead of leader
    private EntityLeaderBase leader; // Fallback if no captain
    private static final double LOW_HEALTH_THRESHOLD = 0.33; // 33% health
    private static final double MAX_DISTANCE = 40.0;
    private int checkCooldown;
    private static final int CHECK_INTERVAL = 20; // Check every second
    private int eatTimer; // Timer for eating animation
    private static final int EAT_TIME = 32; // Ticks to eat food
    private int helpSignalCooldown; // Cooldown for broadcasting help signal
    private static final int HELP_SIGNAL_INTERVAL = 40; // Broadcast every 2 seconds
    private static final double HELP_SIGNAL_RANGE = 20.0; // Range to call for help
    private BlockPos currentCheckpoint; // Current intermediate checkpoint

    public EntityAIRetreatToLeader(EntitySoldierBase soldier) {
        this.soldier = soldier;
        this.world = soldier.world;
        this.setMutexBits(0); // No mutex - allow concurrent attack AI
        this.checkCooldown = 0;
        this.eatTimer = 0;
        this.helpSignalCooldown = 0;
        this.currentCheckpoint = null;
    }

    @Override
    public boolean shouldExecute() {
        // Check periodically
        if (checkCooldown > 0) {
            checkCooldown--;
            return false;
        }

        checkCooldown = CHECK_INTERVAL;

        // Get clan
        Clan clan = soldier.getClan();
        if (clan == null) {
            return false;
        }

        // Find captain first (preferred retreat target)
        captain = soldier.getCaptain();

        // Fallback to leader if no captain
        if (captain == null) {
            leader = findLeader(clan);
            if (leader == null) {
                return false;
            }
        }

        // Check if should retreat
        double healthRatio = soldier.getHealth() / soldier.getMaxHealth();

        // Calculate distance to retreat target (captain or leader)
        double distance;
        if (captain != null) {
            distance = soldier.getDistance(captain);
        } else {
            distance = soldier.getDistance(leader);
        }

        // Retreat if low health OR too far from formation
        if (healthRatio <= LOW_HEALTH_THRESHOLD) {
            return true;
        }

        if (distance > MAX_DISTANCE) {
            return true;
        }

        return false;
    }

    @Override
    public boolean shouldContinueExecuting() {
        // Check if retreat target still exists
        if (captain == null && leader == null) {
            return false;
        }

        // Continue until close to retreat target (captain or leader)
        double distance;
        if (captain != null) {
            distance = soldier.getDistance(captain);
        } else {
            distance = soldier.getDistance(leader);
        }

        // Continue until within 5 blocks of formation (captain) or 10 blocks of leader
        double targetDistance = (captain != null) ? 5.0 : 10.0;
        return distance > targetDistance;
    }

    @Override
    public void startExecuting() {
        // DON'T clear attack target - soldiers can attack while retreating
        // soldier.setAttackTarget(null); // REMOVED

        // Start pathfinding to captain (formation) or leader with checkpoint system
        currentCheckpoint = null;
        navigateToFormation();

        // Start eating if possible
        if (soldier.getFoodCount() > 0 && soldier.canEatFood() && soldier.getHealth() < soldier.getMaxHealth()) {
            eatTimer = EAT_TIME;
            soldier.setEatingDuringRetreat(true);
        }

        // Broadcast initial help signal
        broadcastHelpSignal();
        helpSignalCooldown = HELP_SIGNAL_INTERVAL;
    }

    @Override
    public void updateTask() {
        // DON'T clear attack target - allow attacking while retreating backwards
        // soldier.setAttackTarget(null); // REMOVED

        // Face attack target while retreating backwards
        EntityLivingBase attackTarget = soldier.getAttackTarget();
        if (attackTarget != null) {
            soldier.getLookHelper().setLookPositionWithEntity(attackTarget, 30.0F, 30.0F);
        }

        // Use lightweight checkpoint pathfinding to captain or leader
        BlockPos targetPos = null;
        if (captain != null) {
            targetPos = captain.getPosition();
        } else if (leader != null) {
            targetPos = leader.getPosition();
        }

        if (targetPos != null) {
            currentCheckpoint = PathfindingHelper.navigateWithCheckpoints(
                soldier,
                targetPos,
                currentCheckpoint,
                1.2D
            );
        }

        // Handle eating while retreating
        if (soldier.isEatingDuringRetreat() && eatTimer > 0) {
            eatTimer--;

            // Show eating particles
            if (world.isRemote && eatTimer % 4 == 0) {
                Item foodItem = Item.REGISTRY.getObject(new ResourceLocation(soldier.getFoodID()));
                if (foodItem != null) {
                    ItemStack foodStack = new ItemStack(foodItem);
                    for (int i = 0; i < 3; i++) {
                        double offsetX = (soldier.getRNG().nextDouble() - 0.5D) * 0.1D;
                        double offsetY = soldier.getRNG().nextDouble() * 0.1D + 0.1D;
                        double offsetZ = (soldier.getRNG().nextDouble() - 0.5D) * 0.1D;
                        world.spawnParticle(EnumParticleTypes.ITEM_CRACK,
                                soldier.posX + offsetX,
                                soldier.posY + soldier.getEyeHeight() - 0.3D + offsetY,
                                soldier.posZ + offsetZ,
                                0, 0, 0,
                                Item.getIdFromItem(foodStack.getItem()), foodStack.getMetadata());
                    }
                }
            }

            // Finish eating
            if (eatTimer <= 0) {
                if (!world.isRemote) {
                    // Heal soldier
                    soldier.heal(4.0F); // Heal 2 hearts

                    // Consume food
                    soldier.setFoodCount(soldier.getFoodCount() - 1);
                }

                soldier.setEatingDuringRetreat(false);

                // Try to eat again if still low health and has food
                if (soldier.getFoodCount() > 0 && soldier.canEatFood() && soldier.getHealth() < soldier.getMaxHealth()) {
                    eatTimer = EAT_TIME;
                    soldier.setEatingDuringRetreat(true);
                }
            }
        }

        // Broadcast help signal periodically
        if (helpSignalCooldown > 0) {
            helpSignalCooldown--;
        } else {
            broadcastHelpSignal();
            helpSignalCooldown = HELP_SIGNAL_INTERVAL;
        }
    }

    @Override
    public void resetTask() {
        captain = null;
        leader = null;
        currentCheckpoint = null;
        soldier.getNavigator().clearPath();
        soldier.setEatingDuringRetreat(false);
        eatTimer = 0;
        helpSignalCooldown = 0;
    }

    /**
     * Navigate to captain (formation) or leader using checkpoint pathfinding for long distances
     */
    private void navigateToFormation() {
        BlockPos targetPos = null;
        if (captain != null) {
            targetPos = captain.getPosition();
        } else if (leader != null) {
            targetPos = leader.getPosition();
        }

        if (targetPos == null) return;

        // Use lightweight checkpoint pathfinding helper
        currentCheckpoint = PathfindingHelper.navigateWithCheckpoints(
            soldier,
            targetPos,
            currentCheckpoint,
            1.2D
        );
    }

    private EntityLeaderBase findLeader(Clan clan) {
        // Create copy to avoid ConcurrentModificationException
        java.util.List<net.minecraft.entity.Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                return (EntityLeaderBase) entity;
            }
        }
        return null;
    }

    /**
     * Broadcast help signal to nearby clan soldiers
     * Makes them target whatever is attacking this soldier
     */
    private void broadcastHelpSignal() {
        // Only broadcast if soldier has an attacker
        EntityLivingBase attacker = soldier.getAttackTarget();
        if (attacker == null) return;

        Clan clan = soldier.getClan();
        if (clan == null) return;

        // Find nearby clan soldiers
        List<net.minecraft.entity.Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity instanceof EntitySoldierBase) {
                EntitySoldierBase nearbySoldier = (EntitySoldierBase) entity;

                // Check if same clan
                if (!nearbySoldier.getClanName().equals(soldier.getClanName())) {
                    continue;
                }

                // Check if within help range
                double distance = soldier.getDistance(nearbySoldier);
                if (distance > HELP_SIGNAL_RANGE) {
                    continue;
                }

                // Set their attack target to this soldier's attacker
                if (nearbySoldier.getAttackTarget() == null) {
                    nearbySoldier.setAttackTarget(attacker);
                }
            }
        }
    }
}
