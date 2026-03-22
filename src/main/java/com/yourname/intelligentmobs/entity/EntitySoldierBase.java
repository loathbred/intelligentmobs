package com.yourname.intelligentmobs.entity;

import com.yourname.intelligentmobs.ai.EntityAIAttackMeleeExtended;
import com.yourname.intelligentmobs.ai.EntityAICombatBlockBreaking;
import com.yourname.intelligentmobs.ai.EntityAICombatHeal;
import com.yourname.intelligentmobs.ai.EntityAIRetreat;
import com.yourname.intelligentmobs.ai.EntityAIEatFood;
import com.yourname.intelligentmobs.ai.EntityAIExecuteLeaderOrder;
import com.yourname.intelligentmobs.ai.EntityAIPassiveHerbCollect;
import com.yourname.intelligentmobs.battle.LeaderAction;
import com.yourname.intelligentmobs.ai.EntityAISoldierFormation;
import com.yourname.intelligentmobs.ai.EntityAIStayNearLeader;
import com.yourname.intelligentmobs.ai.EntityAIWanderConditional;
import com.yourname.intelligentmobs.ai.EntityAIWorkTask;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.handler.ClanManager;
import com.yourname.intelligentmobs.IntelligentMobsMod;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.*;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.pathfinding.PathNavigateGround;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import javax.annotation.Nullable;

public abstract class EntitySoldierBase extends EntityMob {
    protected String clanName;
    protected int soldierID;
    protected String buildingBlock;
    protected int buildingBlockCount;
    protected String foodID;
    protected int foodCount;
    protected String weapon; // Weapon ID (e.g., "minecraft:wooden_sword")
    protected boolean weaponEnchanted;
    protected int weaponDurability;
    protected String tool; // Tool ID (e.g., "minecraft:iron_hoe") — drives break-speed bonus
    protected int toolDurability;
    protected long lastHitWhileEatingTime; // Timestamp when hit while eating (for cooldown)
    protected boolean isEatingDuringRetreat; // Track if currently eating during retreat
    protected boolean isCaptain; // Whether this soldier is a squad captain
    protected boolean hordeMode; // Switch aggro to closest hostile after each hit
    protected boolean weaponDrawn; // Force weapon in hand regardless of attack target
    protected boolean pathfindThroughWater; // Allow pathfinding through water (still escapes if knocked in)
    protected java.util.UUID captainUUID; // Captain this soldier serves (null for captains and soldiers without captain)
    protected java.util.List<java.util.UUID> squadSoldiers; // Soldiers this captain commands (null for non-captains)
    /** True when this captain has been soft-merged under another captain. They retain command of their own soldiers
     *  but also follow the effective captain via formation AI (captainUUID is set). */
    protected boolean isMergedCaptain = false;
    /** UUIDs of captains that have been soft-merged into this captain's squad. Only populated on effective captains. */
    protected java.util.List<java.util.UUID> mergedSubCaptains = new java.util.ArrayList<>();
    private static final java.util.UUID WATER_SPEED_MODIFIER_UUID = java.util.UUID.fromString("7f3f4926-ca63-4299-bc53-1c7e1c6e7e8a");

    // Water exit nudge (prevents edge bobbing when exiting water)
    private boolean wasInWater;
    private static final double WATER_EXIT_NUDGE_STRENGTH = 0.15D;

    // Block breaking flag (used by EntityAIWorkTask to signal active breaking)
    private boolean isBreakingBlock;

    // Combat heal trigger — set when damage drops health below 50%, cleared by EntityAICombatHeal
    private boolean combatHealTriggered = false;

    // Leader hive-mind assignment — set by LeaderBattleManager, executed by EntityAIExecuteLeaderOrder
    private BlockPos leaderAssignedPosition;
    private LeaderAction leaderAssignedAction;

    // Force-return — set by LeaderBattleManager when captain is >25 blocks from leader squad.
    // Picked up by EntityAISoldierFormation at priority 1 so it overrides chasing.
    private boolean forceReturn       = false;
    private BlockPos forceReturnTarget = null;

    public EntitySoldierBase(World worldIn) {
        super(worldIn);
        this.experienceValue = 5;
        this.soldierID = -1;
        this.buildingBlock = "minecraft:cobblestone";
        this.buildingBlockCount = 100;
        this.foodID = "minecraft:bread";
        this.foodCount = 10; // For testing
        this.weapon = null; // No weapon by default
        this.weaponEnchanted = false;
        this.weaponDurability = 0;
        this.tool = null;
        this.toolDurability = 0;
        this.lastHitWhileEatingTime = 0;
        this.isEatingDuringRetreat = false;
        this.isCaptain = false;
        this.hordeMode = true;
        this.pathfindThroughWater = false;
        this.captainUUID = null;
        this.squadSoldiers = new java.util.ArrayList<>();
        this.wasInWater = false;
        this.isBreakingBlock = false;
        this.leaderAssignedPosition = null;
        this.leaderAssignedAction = null;
    }

    @Override
    protected void initEntityAI() {
        // Priority 0: Swimming (highest - always active)
        this.tasks.addTask(0, new EntityAISwimming(this));

        // Priority 1: Soldier formation (soldiers stay near their captain)
        this.tasks.addTask(1, new EntityAISoldierFormation(this));

        // Priority 2: Retreat (follow captain + limit aggro bursts when RETREAT order is active)
        this.tasks.addTask(2, new EntityAIRetreat(this));

        // Priority 3: Combat heal (flee + eat when damaged below 50%; suppressed during retreat)
        this.tasks.addTask(3, new EntityAICombatHeal(this));

        // Priority 5: Combat block breaking (break any obstructing block when chasing target)
        this.tasks.addTask(5, new EntityAICombatBlockBreaking(this));

        // Priority 8: Work tasks (orders supersede combat)
        this.tasks.addTask(8, new EntityAIWorkTask(this));

        // Priority 9: Attack melee (extended reach)
        this.tasks.addTask(9, new EntityAIAttackMeleeExtended(this, 1.0D, false));

        // Priority 10: Passive eat (out of combat only, stands still to eat)
        this.tasks.addTask(10, new EntityAIEatFood(this));

        // Priority 11: Move towards restriction
        this.tasks.addTask(11, new EntityAIMoveTowardsRestriction(this, 1.0D));

        // Priority 12: Execute leader hive-mind order (position + action assigned by LeaderBattleManager)
        this.tasks.addTask(12, new EntityAIExecuteLeaderOrder(this));

        // Priority 13: Stay near leader (passive fallback when no leader order is assigned)
        this.tasks.addTask(13, new EntityAIStayNearLeader(this));

        // Priority 14: Wander (disabled during formations)
        this.tasks.addTask(14, new EntityAIWanderConditional(this, 1.0D));

        // Priority 15: Watch and look around
        this.tasks.addTask(15, new EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        this.tasks.addTask(15, new EntityAILookIdle(this));

        // Priority 16: Passively collect herbs while moving (mutex 0 — never blocks other AIs)
        this.tasks.addTask(16, new EntityAIPassiveHerbCollect(this));

        // Targeting tasks
        this.targetTasks.addTask(1, new EntityAIHurtByTarget(this, false));
        this.targetTasks.addTask(2, new EntityAINearestAttackableTarget(this, EntityPlayer.class, true));
        this.targetTasks.addTask(3, new EntityAINearestAttackableTarget(this, EntityGhoul.class, true));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(35.0D);
        this.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.275D); // 10% speed increase
        this.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(3.0D);
        this.getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(2.0D);
        this.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(20.0D);
        // Note: 2x attack speed is handled by custom AI cooldown (ATTACK_SPEED doesn't exist for mobs in 1.12.2)
    }

    @Override
    protected boolean canDespawn() {
        // Soldiers never despawn (they are persistent)
        return false;
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();

        if (!world.isRemote && clanName != null) {
            updateCustomName();
        }
    }

    @Override
    public void onEntityUpdate() {
        super.onEntityUpdate();

        // Dynamic mainhand: weapon in combat, tool during work, empty otherwise
        if (!world.isRemote) {
            updateMainhandItem();
        }

        // Auto-equip golden helmet for captains
        if (!world.isRemote && isCaptain) {
            ItemStack currentHelmet = this.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
            if (currentHelmet.isEmpty() || currentHelmet.getItem() != net.minecraft.init.Items.GOLDEN_HELMET) {
                ItemStack goldenHelmet = new ItemStack(net.minecraft.init.Items.GOLDEN_HELMET);
                if (!goldenHelmet.hasTagCompound()) {
                    goldenHelmet.setTagCompound(new NBTTagCompound());
                }
                goldenHelmet.getTagCompound().setBoolean("Unbreakable", true);
                this.setItemStackToSlot(EntityEquipmentSlot.HEAD, goldenHelmet);
            }
        }

        // Dynamic water pathfinding - enable when in water, disable when on land
        PathNavigate navigator = this.getNavigator();
        if (navigator instanceof PathNavigateGround) {
            PathNavigateGround groundNav = (PathNavigateGround) navigator;
            // Enable swimming while in water to allow navigation out
            // Disable when on land to make entity avoid water in pathfinding
            groundNav.setCanSwim(this.isInWater());
        }

        // Apply 20% water movement speed increase when in water
        if (!world.isRemote) {
            IAttributeInstance speedAttribute = this.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED);
            AttributeModifier waterSpeedModifier = speedAttribute.getModifier(WATER_SPEED_MODIFIER_UUID);

            if (this.isInWater()) {
                // Add water speed bonus if not already applied
                if (waterSpeedModifier == null) {
                    speedAttribute.applyModifier(new AttributeModifier(
                        WATER_SPEED_MODIFIER_UUID,
                        "Water speed boost",
                        0.20, // 20% increase
                        1 // Multiply percentage
                    ));
                }
            } else {
                // Remove water speed bonus when not in water
                if (waterSpeedModifier != null) {
                    speedAttribute.removeModifier(waterSpeedModifier);
                }
            }
        }

        // Water exit nudge - prevents edge bobbing by pushing entity away from water
        if (!world.isRemote) {
            boolean currentlyInWater = this.isInWater();

            // Detect when entity just exited water
            if (wasInWater && !currentlyInWater && this.getNavigator().getPath() != null) {
                // Get navigation target direction
                net.minecraft.pathfinding.Path path = this.getNavigator().getPath();
                if (path != null && path.getCurrentPathLength() > 0) {
                    net.minecraft.pathfinding.PathPoint target = path.getPathPointFromIndex(Math.min(path.getCurrentPathIndex() + 1, path.getCurrentPathLength() - 1));
                    if (target != null) {
                        // Calculate direction toward navigation target
                        double dx = target.x - this.posX;
                        double dz = target.z - this.posZ;
                        double distance = Math.sqrt(dx * dx + dz * dz);

                        if (distance > 0.1) {
                            // Apply nudge in direction of movement
                            double nudgeX = (dx / distance) * WATER_EXIT_NUDGE_STRENGTH;
                            double nudgeZ = (dz / distance) * WATER_EXIT_NUDGE_STRENGTH;
                            this.motionX += nudgeX;
                            this.motionZ += nudgeZ;
                        }
                    }
                }
            }

            // Update water state for next tick
            wasInWater = currentlyInWater;
        }

    }


    private void updateMainhandItem() {
        if (isEatingDuringRetreat) return; // eating AI owns the hand until it finishes

        ItemStack desired = ItemStack.EMPTY;

        if ((this.getAttackTarget() != null || weaponDrawn) && weapon != null) {
            // Combat or forced-draw: show weapon
            desired = buildItemStack(weapon, weaponDurability);
        } else if (tool != null && com.yourname.intelligentmobs.task.SingleBlockTask.getTaskForSoldier(this.getUniqueID()) != null) {
            // Working (digshaft, getwood, etc.): show tool
            desired = buildItemStack(tool, toolDurability);
        }

        ItemStack current = this.getHeldItemMainhand();
        ResourceLocation currentRL = current.isEmpty() ? null : current.getItem().getRegistryName();
        ResourceLocation desiredRL = desired.isEmpty() ? null : desired.getItem().getRegistryName();
        boolean sameItem = (currentRL == null && desiredRL == null)
            || (currentRL != null && currentRL.equals(desiredRL));
        if (!sameItem) {
            this.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, desired);
        }
    }

    private ItemStack buildItemStack(String itemId, int durability) {
        Item item = Item.REGISTRY.getObject(new ResourceLocation(itemId));
        if (item == null) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        if (durability > 0) {
            int damage = stack.getMaxDamage() - durability;
            if (damage > 0) stack.setItemDamage(damage);
        }
        return stack;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean result = super.attackEntityFrom(source, amount);

        if (result && !world.isRemote) {
            // If hit while eating during retreat, drop food and set cooldown
            if (isEatingDuringRetreat && foodCount > 0) {
                Item foodItem = Item.REGISTRY.getObject(new ResourceLocation(foodID));
                if (foodItem != null) {
                    this.entityDropItem(new ItemStack(foodItem, 1), 0.0F);
                    foodCount--;
                }
                lastHitWhileEatingTime = world.getTotalWorldTime();
                isEatingDuringRetreat = false;
            }

            // Trigger combat heal if health drops below 50%
            if (this.getHealth() < this.getMaxHealth() * 0.5f) {
                combatHealTriggered = true;
            }
        }

        return result;
    }

    @Override
    public void onDeath(DamageSource cause) {
        super.onDeath(cause);

        if (!world.isRemote && clanName != null) {
            // Log death for debugging
            String causeType = cause.getDamageType();
            String causeEntity = cause.getTrueSource() != null ? cause.getTrueSource().getName() : "unknown";
            com.yourname.intelligentmobs.IntelligentMobsMod.logger.warn(
                "SOLDIER DIED: Clan " + clanName + " Soldier " + soldierID +
                " died from " + causeType + " (source: " + causeEntity + ") at " +
                getPosition()
            );

            if (isCaptain) {
                handleCaptainDeath();
            } else if (captainUUID != null) {
                handleSoldierDeath();
            }

            ClanManager manager = ClanManager.get(world);
            manager.removeSoldierFromClan(getUniqueID());
        }
    }

    /**
     * Called when this captain dies.
     *
     * ≥2 surviving squad members → promote the highest-health soldier to captain.
     *    1 surviving squad member → merge that lone soldier into the nearest other squad.
     *    0 surviving squad members → nothing.
     */
    private void handleCaptainDeath() {
        // If we were merged into another captain, remove ourselves from their list
        if (isMergedCaptain && captainUUID != null) {
            EntitySoldierBase effectiveCaptain = getCaptain();
            if (effectiveCaptain != null) effectiveCaptain.removeMergedSubCaptain(getUniqueID());
        }

        // Release any sub-captains we were commanding back to independence
        splitAllMergedSquads();

        // Collect living squad members (entities in world with captainUUID == this)
        java.util.List<EntitySoldierBase> survivors = new java.util.ArrayList<>();
        for (Entity e : new java.util.ArrayList<>(world.loadedEntityList)) {
            if (e instanceof EntitySoldierBase && e != this) {
                EntitySoldierBase s = (EntitySoldierBase) e;
                if (getUniqueID().equals(s.getCaptainUUID())) survivors.add(s);
            }
        }

        if (survivors.size() >= 2) {
            // Promote highest-health soldier
            EntitySoldierBase newCaptain = survivors.get(0);
            for (EntitySoldierBase s : survivors) {
                if (s.getHealth() > newCaptain.getHealth()) newCaptain = s;
            }
            newCaptain.setCaptain(true);
            newCaptain.setCaptainUUID(null);
            if (newCaptain.squadSoldiers == null) newCaptain.squadSoldiers = new java.util.ArrayList<>();
            else newCaptain.squadSoldiers.clear();

            for (EntitySoldierBase s : survivors) {
                if (s == newCaptain) continue;
                s.setCaptainUUID(newCaptain.getUniqueID());
                newCaptain.addSquadSoldier(s.getUniqueID());
            }
            com.yourname.intelligentmobs.IntelligentMobsMod.logger.info(
                "Captain " + soldierID + " died. Promoted " + newCaptain.getSoldierID() +
                " to captain of " + (survivors.size() - 1) + " soldiers.");

        } else if (survivors.size() == 1) {
            // Lone soldier — merge into nearest other squad
            EntitySoldierBase loner = survivors.get(0);
            loner.setCaptain(false);
            EntitySoldierBase otherCaptain = findNearestOtherCaptain(loner);
            if (otherCaptain != null) {
                loner.setCaptainUUID(otherCaptain.getUniqueID());
                otherCaptain.addSquadSoldier(loner.getUniqueID());
                com.yourname.intelligentmobs.IntelligentMobsMod.logger.info(
                    "Captain " + soldierID + " died. Lone survivor merged into captain " +
                    otherCaptain.getSoldierID() + "'s squad.");
            } else {
                loner.setCaptainUUID(null); // Falls under the leader
                com.yourname.intelligentmobs.IntelligentMobsMod.logger.info(
                    "Captain " + soldierID + " died. Lone survivor has no captain to join.");
            }
        }
    }

    /**
     * Called when a non-captain soldier dies.
     * Removes this soldier from the captain's squad list; if the captain is now
     * alone (no remaining followers), demotes and merges them into the nearest squad.
     */
    private void handleSoldierDeath() {
        // Remove this soldier from captain's list
        EntitySoldierBase captain = getCaptain();
        if (captain == null) return;
        captain.removeSquadSoldier(getUniqueID());

        // If captain now has no soldiers, demote and merge
        if (captain.squadSoldiers == null || captain.squadSoldiers.isEmpty()) {
            captain.setCaptain(false);
            EntitySoldierBase otherCaptain = findNearestOtherCaptain(captain);
            if (otherCaptain != null) {
                captain.setCaptainUUID(otherCaptain.getUniqueID());
                otherCaptain.addSquadSoldier(captain.getUniqueID());
                com.yourname.intelligentmobs.IntelligentMobsMod.logger.info(
                    "Captain " + captain.getSoldierID() + " lost last soldier. Demoted and merged into " +
                    otherCaptain.getSoldierID() + "'s squad.");
            } else {
                captain.setCaptainUUID(null); // Falls under the leader
                com.yourname.intelligentmobs.IntelligentMobsMod.logger.info(
                    "Captain " + captain.getSoldierID() + " lost last soldier. No other captain to join.");
            }
        }
    }

    // -------------------------------------------------------------------------
    // Squad merge / split
    // -------------------------------------------------------------------------

    /**
     * Soft-merge this captain's squad under {@code effectiveCaptain}.
     * This captain retains command of their own soldiers but also follows the
     * effective captain via formation AI (captainUUID is set to effectiveCaptain).
     * Soldiers navigate: soldiers → sub-captain → effective captain.
     */
    public void mergeSquadInto(EntitySoldierBase effectiveCaptain) {
        if (effectiveCaptain == null || effectiveCaptain == this) return;
        if (effectiveCaptain.getUniqueID().equals(captainUUID)) return; // already merged
        this.captainUUID = effectiveCaptain.getUniqueID();
        this.isMergedCaptain = true;
        effectiveCaptain.addMergedSubCaptain(this.getUniqueID());
        // Clear any stale leader order — merged sub-captains are directed by
        // EntityAISoldierFormation toward the effective captain, not by EntityAIExecuteLeaderOrder.
        // Leaving a stale action causes both AIs to issue conflicting navigator calls every tick.
        this.leaderAssignedPosition = null;
        this.leaderAssignedAction = null;
    }

    /**
     * Restore this sub-captain to independent status.
     * Removes captainUUID link and notifies the effective captain.
     */
    public void splitFromMerge() {
        if (captainUUID != null) {
            EntitySoldierBase effectiveCaptain = getCaptain();
            if (effectiveCaptain != null) effectiveCaptain.removeMergedSubCaptain(getUniqueID());
        }
        this.captainUUID = null;
        this.isMergedCaptain = false;
    }

    /**
     * Release all sub-captains merged into this captain back to independence.
     * Called on death of the effective captain and on "split" orders.
     */
    public void splitAllMergedSquads() {
        if (mergedSubCaptains == null || mergedSubCaptains.isEmpty()) return;
        for (java.util.UUID subUUID : new java.util.ArrayList<>(mergedSubCaptains)) {
            for (Entity e : new java.util.ArrayList<>(world.loadedEntityList)) {
                if (e instanceof EntitySoldierBase && e.getUniqueID().equals(subUUID)) {
                    EntitySoldierBase sub = (EntitySoldierBase) e;
                    sub.captainUUID = null;
                    sub.isMergedCaptain = false;
                    break;
                }
            }
        }
        mergedSubCaptains.clear();
    }

    public boolean isMergedCaptain() { return isMergedCaptain; }

    public void addMergedSubCaptain(java.util.UUID uuid) {
        if (mergedSubCaptains == null) mergedSubCaptains = new java.util.ArrayList<>();
        if (!mergedSubCaptains.contains(uuid)) mergedSubCaptains.add(uuid);
    }

    public void removeMergedSubCaptain(java.util.UUID uuid) {
        if (mergedSubCaptains != null) mergedSubCaptains.remove(uuid);
    }

    public java.util.List<java.util.UUID> getMergedSubCaptains() {
        return mergedSubCaptains != null ? mergedSubCaptains : java.util.Collections.emptyList();
    }

    // -------------------------------------------------------------------------

    /** Returns the nearest captain in the same clan, excluding {@code self}. */
    private EntitySoldierBase findNearestOtherCaptain(EntitySoldierBase self) {
        EntitySoldierBase best = null;
        double minDist = Double.MAX_VALUE;
        for (Entity e : new java.util.ArrayList<>(world.loadedEntityList)) {
            if (!(e instanceof EntitySoldierBase) || e == self || e == this) continue;
            EntitySoldierBase s = (EntitySoldierBase) e;
            if (!s.isCaptain()) continue;
            if (s.getClanName() == null || !s.getClanName().equals(clanName)) continue;
            double d = self.getDistance(s);
            if (d < minDist) { minDist = d; best = s; }
        }
        return best;
    }

    @Override
    public boolean attackEntityAsMob(Entity entityIn) {
        boolean result = super.attackEntityAsMob(entityIn);

        if (result && entityIn instanceof net.minecraft.entity.EntityLivingBase) {
            net.minecraft.entity.EntityLivingBase target = (net.minecraft.entity.EntityLivingBase) entityIn;

            // Add extra knockback (vanilla knockback + 40% extra)
            double dx = target.posX - this.posX;
            double dz = target.posZ - this.posZ;
            double distance = Math.sqrt(dx * dx + dz * dz);

            if (distance > 0) {
                // Normalize direction and apply extra knockback
                double knockbackStrength = 0.5; // Extra knockback strength (40% increase)
                target.motionX += (dx / distance) * knockbackStrength;
                target.motionZ += (dz / distance) * knockbackStrength;
                target.motionY += 0.1; // Small upward motion
                target.velocityChanged = true;
            }

            // Damage weapon durability on successful hit
            if (!world.isRemote && weapon != null) {
                damageWeapon(1);
            }

            // Horde mode: switch to closest hostile after hit (low-cost: only triggers on hit)
            if (!world.isRemote && hordeMode) {
                switchToClosestHostile();
            }
        }

        return result;
    }

    /**
     * Switch aggro to closest hostile entity (for horde mode)
     * Only called after successful hit, so very low cost
     */
    private void switchToClosestHostile() {
        net.minecraft.entity.EntityLivingBase closestHostile = null;
        double closestDistance = 15.0D; // Search within 15 blocks

        // Create copy to avoid ConcurrentModificationException
        java.util.List<net.minecraft.entity.Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity instanceof net.minecraft.entity.EntityLivingBase && entity != this) {
                net.minecraft.entity.EntityLivingBase living = (net.minecraft.entity.EntityLivingBase) entity;

                // Skip if same clan soldier
                if (living instanceof EntitySoldierBase) {
                    EntitySoldierBase otherSoldier = (EntitySoldierBase) living;
                    if (otherSoldier.getClanName() != null && otherSoldier.getClanName().equals(this.clanName)) {
                        continue;
                    }
                }

                // Skip if same clan leader (CRITICAL FIX: don't attack own leader!)
                if (living instanceof EntityLeaderBase) {
                    EntityLeaderBase otherLeader = (EntityLeaderBase) living;
                    if (otherLeader.getClanName() != null && otherLeader.getClanName().equals(this.clanName)) {
                        continue;
                    }
                }

                // Check if hostile - ONLY target actual enemies
                boolean isHostile = false;

                // Target ghouls
                if (living instanceof EntityGhoul) {
                    isHostile = true;
                }

                // Target entities that are attacking this soldier
                if (!isHostile && living instanceof net.minecraft.entity.EntityLiving) {
                    net.minecraft.entity.EntityLiving entityLiving = (net.minecraft.entity.EntityLiving) living;
                    if (entityLiving.getAttackTarget() == this) {
                        isHostile = true;
                    }
                }

                if (isHostile) {
                    double distance = this.getDistance(living);
                    if (distance < closestDistance) {
                        closestDistance = distance;
                        closestHostile = living;
                    }
                }
            }
        }

        // Switch to closest hostile if found
        if (closestHostile != null) {
            this.setAttackTarget(closestHostile);
        }
    }

    public void assignToClan(String clanName, int soldierID) {
        this.clanName = clanName;
        this.soldierID = soldierID;
        if (!world.isRemote) {
            ClanManager manager = ClanManager.get(world);
            manager.addSoldierToClan(getUniqueID(), clanName);
            updateCustomName();
        }
    }

    protected void updateCustomName() {
        if (clanName != null && soldierID >= 0) {
            String rank = isCaptain ? TextFormatting.GOLD + "Captain " : TextFormatting.YELLOW + "Soldier ";
            String displayName = TextFormatting.AQUA + clanName + " " + rank + soldierID;
            this.setCustomNameTag(displayName);
            this.setAlwaysRenderNameTag(true);
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        if (compound.hasKey("ClanName")) {
            this.clanName = compound.getString("ClanName");
        }
        if (compound.hasKey("SoldierID")) {
            this.soldierID = compound.getInteger("SoldierID");
        }
        if (compound.hasKey("BuildingBlock")) {
            this.buildingBlock = compound.getString("BuildingBlock");
        } else {
            this.buildingBlock = "minecraft:cobblestone";
        }
        if (compound.hasKey("BuildingBlockCount")) {
            this.buildingBlockCount = compound.getInteger("BuildingBlockCount");
        } else {
            this.buildingBlockCount = 100;
        }
        if (compound.hasKey("FoodID")) {
            this.foodID = compound.getString("FoodID");
        } else {
            this.foodID = "minecraft:bread";
        }
        if (compound.hasKey("FoodCount")) {
            this.foodCount = compound.getInteger("FoodCount");
        } else {
            this.foodCount = 10;
        }
        if (compound.hasKey("Weapon")) {
            this.weapon = compound.getString("Weapon");
        }
        if (compound.hasKey("WeaponEnchanted")) {
            this.weaponEnchanted = compound.getBoolean("WeaponEnchanted");
        }
        if (compound.hasKey("WeaponDurability")) {
            this.weaponDurability = compound.getInteger("WeaponDurability");
        }
        if (compound.hasKey("Tool")) {
            this.tool = compound.getString("Tool");
        }
        if (compound.hasKey("ToolDurability")) {
            this.toolDurability = compound.getInteger("ToolDurability");
        }
        if (compound.hasKey("IsCaptain")) {
            this.isCaptain = compound.getBoolean("IsCaptain");
        }
        if (compound.hasKey("HordeMode")) {
            this.hordeMode = compound.getBoolean("HordeMode");
        }
        if (compound.hasKey("PathfindThroughWater")) {
            this.pathfindThroughWater = compound.getBoolean("PathfindThroughWater");
        }
        if (compound.hasKey("CaptainUUID")) {
            this.captainUUID = compound.getUniqueId("CaptainUUID");
        }
        if (compound.hasKey("SquadSoldiers")) {
            int[] squadArray = compound.getIntArray("SquadSoldiers");
            this.squadSoldiers = new java.util.ArrayList<>();
            for (int i = 0; i < squadArray.length; i += 4) {
                if (i + 3 < squadArray.length) {
                    long most = ((long) squadArray[i] << 32) | (squadArray[i + 1] & 0xFFFFFFFFL);
                    long least = ((long) squadArray[i + 2] << 32) | (squadArray[i + 3] & 0xFFFFFFFFL);
                    this.squadSoldiers.add(new java.util.UUID(most, least));
                }
            }
        } else {
            this.squadSoldiers = new java.util.ArrayList<>();
        }
        if (compound.hasKey("IsMergedCaptain")) {
            this.isMergedCaptain = compound.getBoolean("IsMergedCaptain");
        }
        if (compound.hasKey("MergedSubCaptains")) {
            int[] arr = compound.getIntArray("MergedSubCaptains");
            this.mergedSubCaptains = new java.util.ArrayList<>();
            for (int i = 0; i < arr.length; i += 4) {
                if (i + 3 < arr.length) {
                    long most = ((long) arr[i] << 32) | (arr[i + 1] & 0xFFFFFFFFL);
                    long least = ((long) arr[i + 2] << 32) | (arr[i + 3] & 0xFFFFFFFFL);
                    this.mergedSubCaptains.add(new java.util.UUID(most, least));
                }
            }
        } else {
            this.mergedSubCaptains = new java.util.ArrayList<>();
        }
        // Battle orders
        this.weaponDrawn = compound.getBoolean("WeaponDrawn");
        this.forceReturn = compound.getBoolean("ForceReturn");
        if (this.forceReturn && compound.hasKey("ForceReturnX")) {
            this.forceReturnTarget = new BlockPos(
                compound.getInteger("ForceReturnX"),
                compound.getInteger("ForceReturnY"),
                compound.getInteger("ForceReturnZ"));
        }
        if (compound.hasKey("LeaderAction")) {
            try { this.leaderAssignedAction = LeaderAction.valueOf(compound.getString("LeaderAction")); }
            catch (IllegalArgumentException ignored) {}
        }
        if (compound.hasKey("LeaderPosX")) {
            this.leaderAssignedPosition = new BlockPos(
                compound.getInteger("LeaderPosX"),
                compound.getInteger("LeaderPosY"),
                compound.getInteger("LeaderPosZ"));
        }
        // Note: lastHitWhileEatingTime and isEatingDuringRetreat are runtime-only, not persisted
        updateCustomName();
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        if (this.clanName != null) {
            compound.setString("ClanName", this.clanName);
        }
        compound.setInteger("SoldierID", this.soldierID);
        if (this.buildingBlock != null) {
            compound.setString("BuildingBlock", this.buildingBlock);
        }
        compound.setInteger("BuildingBlockCount", this.buildingBlockCount);
        if (this.foodID != null) {
            compound.setString("FoodID", this.foodID);
        }
        compound.setInteger("FoodCount", this.foodCount);
        if (this.weapon != null) {
            compound.setString("Weapon", this.weapon);
        }
        compound.setBoolean("WeaponEnchanted", this.weaponEnchanted);
        compound.setInteger("WeaponDurability", this.weaponDurability);
        if (this.tool != null) {
            compound.setString("Tool", this.tool);
        }
        compound.setInteger("ToolDurability", this.toolDurability);
        compound.setBoolean("IsCaptain", this.isCaptain);
        compound.setBoolean("HordeMode", this.hordeMode);
        compound.setBoolean("PathfindThroughWater", this.pathfindThroughWater);
        if (this.captainUUID != null) {
            compound.setUniqueId("CaptainUUID", this.captainUUID);
        }
        if (this.squadSoldiers != null && !this.squadSoldiers.isEmpty()) {
            int[] squadArray = new int[this.squadSoldiers.size() * 4];
            for (int i = 0; i < this.squadSoldiers.size(); i++) {
                java.util.UUID uuid = this.squadSoldiers.get(i);
                squadArray[i * 4] = (int) (uuid.getMostSignificantBits() >> 32);
                squadArray[i * 4 + 1] = (int) uuid.getMostSignificantBits();
                squadArray[i * 4 + 2] = (int) (uuid.getLeastSignificantBits() >> 32);
                squadArray[i * 4 + 3] = (int) uuid.getLeastSignificantBits();
            }
            compound.setIntArray("SquadSoldiers", squadArray);
        }
        compound.setBoolean("IsMergedCaptain", this.isMergedCaptain);
        if (this.mergedSubCaptains != null && !this.mergedSubCaptains.isEmpty()) {
            int[] arr = new int[this.mergedSubCaptains.size() * 4];
            for (int i = 0; i < this.mergedSubCaptains.size(); i++) {
                java.util.UUID uuid = this.mergedSubCaptains.get(i);
                arr[i * 4] = (int) (uuid.getMostSignificantBits() >> 32);
                arr[i * 4 + 1] = (int) uuid.getMostSignificantBits();
                arr[i * 4 + 2] = (int) (uuid.getLeastSignificantBits() >> 32);
                arr[i * 4 + 3] = (int) uuid.getLeastSignificantBits();
            }
            compound.setIntArray("MergedSubCaptains", arr);
        }
        // Battle orders
        compound.setBoolean("WeaponDrawn", this.weaponDrawn);
        compound.setBoolean("ForceReturn", this.forceReturn);
        if (this.forceReturnTarget != null) {
            compound.setInteger("ForceReturnX", this.forceReturnTarget.getX());
            compound.setInteger("ForceReturnY", this.forceReturnTarget.getY());
            compound.setInteger("ForceReturnZ", this.forceReturnTarget.getZ());
        }
        if (this.leaderAssignedAction != null) {
            compound.setString("LeaderAction", this.leaderAssignedAction.name());
        }
        if (this.leaderAssignedPosition != null) {
            compound.setInteger("LeaderPosX", this.leaderAssignedPosition.getX());
            compound.setInteger("LeaderPosY", this.leaderAssignedPosition.getY());
            compound.setInteger("LeaderPosZ", this.leaderAssignedPosition.getZ());
        }
    }

    @Nullable
    public String getClanName() {
        return clanName;
    }

    public int getSoldierID() {
        return soldierID;
    }

    @Nullable
    public Clan getClan() {
        if (clanName == null) return null;
        return ClanManager.get(world).getClan(clanName);
    }

    public String getBuildingBlock() {
        return buildingBlock;
    }

    public void setBuildingBlock(String buildingBlock) {
        this.buildingBlock = buildingBlock;
    }

    public int getBuildingBlockCount() {
        return buildingBlockCount;
    }

    public void setBuildingBlockCount(int buildingBlockCount) {
        this.buildingBlockCount = buildingBlockCount;
    }

    public boolean useBuildingBlock() {
        if (buildingBlockCount > 0) {
            buildingBlockCount--;
            return true;
        }
        return false;
    }

    public String getFoodID() {
        return foodID;
    }

    public void setFoodID(String foodID) {
        this.foodID = foodID;
    }

    public int getFoodCount() {
        return foodCount;
    }

    public void setFoodCount(int foodCount) {
        this.foodCount = foodCount;
    }

    public String getWeapon() {
        return weapon;
    }

    public void setWeapon(String weapon) {
        this.weapon = weapon;
    }

    public boolean isWeaponEnchanted() {
        return weaponEnchanted;
    }

    public void setWeaponEnchanted(boolean weaponEnchanted) {
        this.weaponEnchanted = weaponEnchanted;
    }

    public int getWeaponDurability() {
        return weaponDurability;
    }

    public void setWeaponDurability(int weaponDurability) {
        this.weaponDurability = weaponDurability;
    }

    public void damageWeapon(int damage) {
        if (this.weaponDurability > 0) {
            this.weaponDurability -= damage;
            if (this.weaponDurability <= 0) {
                // Weapon broke
                this.weapon = null;
                this.weaponEnchanted = false;
                this.weaponDurability = 0;
            }
        }
    }

    public String getTool() {
        return tool;
    }

    public void setTool(String tool) {
        this.tool = tool;
    }

    public int getToolDurability() {
        return toolDurability;
    }

    public void setToolDurability(int toolDurability) {
        this.toolDurability = toolDurability;
    }

    /** Reduce tool durability by {@code damage}; clears the tool when it breaks. */
    public void damageTool(int damage) {
        if (this.tool == null) return;
        if (this.toolDurability > 0) {
            this.toolDurability -= damage;
            if (this.toolDurability <= 0) {
                this.tool = null;
                this.toolDurability = 0;
            }
        }
    }

    @Override
    public boolean canPickUpLoot() {
        return true;
    }

    /**
     * Soldiers have default reach for attacks
     */
    public double getAttackReachDistance() {
        return 2.0D; // Default reach (reduced by 1.0 blocks)
    }

    public boolean isCaptain() {
        return isCaptain;
    }

    public void setCaptain(boolean captain) {
        this.isCaptain = captain;
        if (!world.isRemote) {
            updateCustomName();
        }
    }

    public long getLastHitWhileEatingTime() {
        return lastHitWhileEatingTime;
    }

    public void setLastHitWhileEatingTime(long time) {
        this.lastHitWhileEatingTime = time;
    }

    public boolean isEatingDuringRetreat() {
        return isEatingDuringRetreat;
    }

    public void setEatingDuringRetreat(boolean eating) {
        this.isEatingDuringRetreat = eating;
    }

    public boolean isBreakingBlock() {
        return isBreakingBlock;
    }

    public void setBreakingBlock(boolean breaking) {
        this.isBreakingBlock = breaking;
    }

    public BlockPos getLeaderAssignedPosition() {
        return leaderAssignedPosition;
    }

    public void setLeaderAssignedPosition(BlockPos pos) {
        this.leaderAssignedPosition = pos;
    }

    public LeaderAction getLeaderAssignedAction() {
        return leaderAssignedAction;
    }

    public void setLeaderAssignedAction(LeaderAction action) {
        this.leaderAssignedAction = action;
    }

    public boolean isForceReturn() { return forceReturn; }
    public BlockPos getForceReturnTarget() { return forceReturnTarget; }
    public void setForceReturn(boolean val, BlockPos target) {
        this.forceReturn       = val;
        this.forceReturnTarget = target;
    }

    /**
     * Check if soldier can eat (not on cooldown from being hit)
     */
    public boolean hasCombatHealTrigger() {
        return combatHealTriggered;
    }

    public void consumeCombatHealTrigger() {
        combatHealTriggered = false;
    }

    public boolean canEatFood() {
        long currentTime = world.getTotalWorldTime();
        long cooldownTicks = 100; // 5 seconds
        return (currentTime - lastHitWhileEatingTime) > cooldownTicks;
    }

    public boolean isHordeMode() {
        return hordeMode;
    }

    public void setHordeMode(boolean hordeMode) {
        this.hordeMode = hordeMode;
    }

    public boolean isWeaponDrawn() { return weaponDrawn; }
    public void setWeaponDrawn(boolean weaponDrawn) { this.weaponDrawn = weaponDrawn; }

    public boolean isPathfindThroughWater() {
        return pathfindThroughWater;
    }

    public void setPathfindThroughWater(boolean pathfindThroughWater) {
        this.pathfindThroughWater = pathfindThroughWater;
    }

    @Nullable
    public java.util.UUID getCaptainUUID() {
        return captainUUID;
    }

    public void setCaptainUUID(java.util.UUID captainUUID) {
        this.captainUUID = captainUUID;
    }

    @Nullable
    public java.util.List<java.util.UUID> getSquadSoldiers() {
        return squadSoldiers;
    }

    public void addSquadSoldier(java.util.UUID soldierUUID) {
        if (this.squadSoldiers == null) {
            this.squadSoldiers = new java.util.ArrayList<>();
        }
        if (!this.squadSoldiers.contains(soldierUUID)) {
            this.squadSoldiers.add(soldierUUID);
        }
    }

    public void removeSquadSoldier(java.util.UUID soldierUUID) {
        if (this.squadSoldiers != null) {
            this.squadSoldiers.remove(soldierUUID);
        }
    }

    /**
     * Get the captain entity this soldier serves
     * Returns null if no captain assigned or captain not found
     */
    @Nullable
    public EntitySoldierBase getCaptain() {
        if (captainUUID == null) {
            return null;
        }

        // Search for captain entity in loaded entities
        java.util.List<Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);
        for (Entity entity : entityList) {
            if (entity.getUniqueID().equals(captainUUID) && entity instanceof EntitySoldierBase) {
                return (EntitySoldierBase) entity;
            }
        }

        return null;
    }

    protected abstract String getRace();
}
