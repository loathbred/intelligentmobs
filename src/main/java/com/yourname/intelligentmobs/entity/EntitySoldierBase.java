package com.yourname.intelligentmobs.entity;

import com.yourname.intelligentmobs.ai.EntityAIAttackMeleeExtended;
import com.yourname.intelligentmobs.ai.EntityAIAvoidClumping;
import com.yourname.intelligentmobs.ai.EntityAICaptainGuardLeader;
import com.yourname.intelligentmobs.ai.EntityAIEatFood;
import com.yourname.intelligentmobs.ai.EntityAIGetOutOfWater;
import com.yourname.intelligentmobs.ai.EntityAIGuardLeaderFormation;
import com.yourname.intelligentmobs.ai.EntityAIGuardModeReturn;
import com.yourname.intelligentmobs.ai.EntityAIHordeAvoidance;
import com.yourname.intelligentmobs.ai.EntityAIRetreatToLeader;
import com.yourname.intelligentmobs.ai.EntityAISoldierFormation;
import com.yourname.intelligentmobs.ai.EntityAIStayNearLeader;
import com.yourname.intelligentmobs.ai.EntityAIWanderConditional;
import com.yourname.intelligentmobs.ai.EntityAIWorkTask;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.handler.ClanManager;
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
    protected long lastHitWhileEatingTime; // Timestamp when hit while eating (for cooldown)
    protected boolean isEatingDuringRetreat; // Track if currently eating during retreat
    protected boolean isCaptain; // Whether this soldier is a squad captain
    protected boolean hordeMode; // Switch aggro to closest hostile after each hit
    protected boolean avoidClumping; // Maintain 1-block spacing from other soldiers
    protected boolean guardLeaderFormation; // Form evenly spaced formation around leader
    protected boolean pathfindThroughWater; // Allow pathfinding through water (still escapes if knocked in)
    protected java.util.UUID captainUUID; // Captain this soldier serves (null for captains and soldiers without captain)
    protected java.util.List<java.util.UUID> squadSoldiers; // Soldiers this captain commands (null for non-captains)
    private static final java.util.UUID WATER_SPEED_MODIFIER_UUID = java.util.UUID.fromString("7f3f4926-ca63-4299-bc53-1c7e1c6e7e8a");

    // Stuck detection (for water edge bobbing and general pathfinding issues)
    private BlockPos lastPos;
    private int stuckTicks;
    private static final int STUCK_TIMEOUT = 40; // 2 seconds - clear path if stuck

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
        this.lastHitWhileEatingTime = 0;
        this.isEatingDuringRetreat = false;
        this.isCaptain = false;
        this.hordeMode = true;
        this.avoidClumping = true;
        this.guardLeaderFormation = false;
        this.pathfindThroughWater = false;
        this.captainUUID = null;
        this.squadSoldiers = new java.util.ArrayList<>();
        this.lastPos = null;
        this.stuckTicks = 0;
    }

    @Override
    protected void initEntityAI() {
        // Priority 0: Swimming (highest - always active)
        this.tasks.addTask(0, new EntityAISwimming(this));

        // Priority 1: Get out of water (escape water immediately, pathfind 3+ blocks from water edge)
        this.tasks.addTask(1, new EntityAIGetOutOfWater(this, 1.2D));

        // Priority 2: Captain guard formation (captains surround leader in guard mode)
        this.tasks.addTask(2, new EntityAICaptainGuardLeader(this));

        // Priority 3: Soldier formation (soldiers stay near their captain)
        this.tasks.addTask(3, new EntityAISoldierFormation(this));

        // Priority 4: Horde avoidance (retreat from large groups of enemies while attacking)
        this.tasks.addTask(4, new EntityAIHordeAvoidance(this, 1.0D));

        // Priority 5: Retreat to leader (low health or too far)
        this.tasks.addTask(5, new EntityAIRetreatToLeader(this));

        // Priority 6: Guard mode return (leader calls soldiers back, can attack while moving)
        this.tasks.addTask(6, new EntityAIGuardModeReturn(this));

        // Priority 7: Work tasks (orders supersede combat)
        this.tasks.addTask(7, new EntityAIWorkTask(this));

        // Priority 8: Attack melee (extended reach)
        this.tasks.addTask(8, new EntityAIAttackMeleeExtended(this, 1.0D, false));

        // Priority 9: Eat food to heal
        this.tasks.addTask(9, new EntityAIEatFood(this));

        // Priority 10: Move towards restriction
        this.tasks.addTask(10, new EntityAIMoveTowardsRestriction(this, 1.0D));

        // Priority 11: Stay near leader (passive)
        this.tasks.addTask(11, new EntityAIStayNearLeader(this));

        // Priority 12: Wander (disabled during formations)
        this.tasks.addTask(12, new EntityAIWanderConditional(this, 1.0D));

        // Priority 13: Watch and look around
        this.tasks.addTask(13, new EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        this.tasks.addTask(13, new EntityAILookIdle(this));

        // Priority 14: Avoid clumping (low-cost, only if enabled)
        this.tasks.addTask(14, new EntityAIAvoidClumping(this));

        // Priority 15: Guard leader formation (low-cost, only if enabled)
        this.tasks.addTask(15, new EntityAIGuardLeaderFormation(this));

        // Targeting tasks
        this.targetTasks.addTask(1, new EntityAIHurtByTarget(this, false));
        this.targetTasks.addTask(2, new EntityAINearestAttackableTarget(this, EntityPlayer.class, true));
        this.targetTasks.addTask(3, new EntityAINearestAttackableTarget(this, EntityGhoul.class, true));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(35.0D);
        this.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.253D); // 10% speed increase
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

        // Auto-equip assigned weapon
        if (!world.isRemote && weapon != null) {
            ItemStack currentWeapon = this.getHeldItemMainhand();

            // Check if we need to equip the weapon
            boolean needsEquip = false;
            if (currentWeapon.isEmpty()) {
                needsEquip = true;
            } else {
                // Check if current weapon matches assigned weapon
                ResourceLocation currentItemRL = currentWeapon.getItem().getRegistryName();
                String currentItemID = currentItemRL != null ? currentItemRL.toString() : "";
                if (!currentItemID.equals(weapon)) {
                    needsEquip = true;
                }
            }

            if (needsEquip) {
                equipAssignedWeapon();
            }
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

        // Stuck detection - fixes water edge bobbing and captain spinning
        if (!world.isRemote && this.getNavigator().getPath() != null) {
            BlockPos currentPos = this.getPosition();

            if (lastPos != null && lastPos.equals(currentPos)) {
                // Entity hasn't moved - increment stuck counter
                stuckTicks++;

                if (stuckTicks >= STUCK_TIMEOUT) {
                    // Entity is stuck - clear navigation and move away from water if near it
                    this.getNavigator().clearPath();

                    // Check if stuck near water - if so, actively move away
                    if (isNearWater(currentPos)) {
                        BlockPos awayFromWater = findPositionAwayFromWater(currentPos);
                        if (awayFromWater != null) {
                            this.getNavigator().tryMoveToXYZ(awayFromWater.getX(), awayFromWater.getY(), awayFromWater.getZ(), 1.2D);
                        }
                    }

                    stuckTicks = 0;
                    lastPos = null;
                }
            } else {
                // Entity has moved - reset stuck counter
                stuckTicks = 0;
                lastPos = currentPos;
            }
        } else {
            // No active path - reset stuck detection
            stuckTicks = 0;
            lastPos = null;
        }
    }

    /**
     * Check if entity is near water (within 3 blocks)
     */
    private boolean isNearWater(BlockPos pos) {
        for (int x = -3; x <= 3; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -3; z <= 3; z++) {
                    BlockPos checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).getMaterial() == net.minecraft.block.material.Material.WATER) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Find a position away from water when stuck at water edge
     */
    private BlockPos findPositionAwayFromWater(BlockPos currentPos) {
        // Calculate direction away from water center
        double totalWaterX = 0;
        double totalWaterZ = 0;
        int waterCount = 0;

        // Find all nearby water blocks
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                BlockPos checkPos = currentPos.add(x, 0, z);
                if (world.getBlockState(checkPos).getMaterial() == net.minecraft.block.material.Material.WATER) {
                    totalWaterX += checkPos.getX();
                    totalWaterZ += checkPos.getZ();
                    waterCount++;
                }
            }
        }

        if (waterCount == 0) {
            return null; // No water nearby
        }

        // Calculate water center
        double waterCenterX = totalWaterX / waterCount;
        double waterCenterZ = totalWaterZ / waterCount;

        // Move away from water center
        double awayX = currentPos.getX() - waterCenterX;
        double awayZ = currentPos.getZ() - waterCenterZ;
        double distance = Math.sqrt(awayX * awayX + awayZ * awayZ);

        if (distance < 0.1) {
            // Directly above/below water - pick random direction
            awayX = (rand.nextDouble() - 0.5) * 2;
            awayZ = (rand.nextDouble() - 0.5) * 2;
            distance = Math.sqrt(awayX * awayX + awayZ * awayZ);
        }

        // Normalize and move 4 blocks away
        awayX = (awayX / distance) * 4.0;
        awayZ = (awayZ / distance) * 4.0;

        return new BlockPos(currentPos.getX() + awayX, currentPos.getY(), currentPos.getZ() + awayZ);
    }

    private void equipAssignedWeapon() {
        if (weapon == null) return;

        Item weaponItem = Item.REGISTRY.getObject(new ResourceLocation(weapon));
        if (weaponItem == null) return;

        ItemStack weaponStack = new ItemStack(weaponItem);

        // Set durability
        if (weaponDurability > 0) {
            int maxDamage = weaponStack.getMaxDamage();
            int damage = maxDamage - weaponDurability;
            weaponStack.setItemDamage(damage);
        }

        // Make unbreakable if enchanted (placeholder for enchantments)
        if (weaponEnchanted) {
            if (!weaponStack.hasTagCompound()) {
                weaponStack.setTagCompound(new NBTTagCompound());
            }
            // Enchantments will be added here later
        }

        this.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, weaponStack);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean result = super.attackEntityFrom(source, amount);

        // If hit while eating during retreat, drop food and set cooldown
        if (result && !world.isRemote && isEatingDuringRetreat && foodCount > 0) {
            // Drop one food item
            Item foodItem = Item.REGISTRY.getObject(new ResourceLocation(foodID));
            if (foodItem != null) {
                this.entityDropItem(new ItemStack(foodItem, 1), 0.0F);
                foodCount--;
            }

            // Set eating cooldown (5 seconds)
            lastHitWhileEatingTime = world.getTotalWorldTime();

            // Stop eating
            isEatingDuringRetreat = false;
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

            // If this is a captain, reassign their squad to the closest captain
            if (isCaptain && squadSoldiers != null && !squadSoldiers.isEmpty()) {
                reassignSquadToClosestCaptain();
            }

            ClanManager manager = ClanManager.get(world);
            manager.removeSoldierFromClan(getUniqueID());
        }
    }

    /**
     * Reassign this captain's squad to the closest remaining captain
     * Called when a captain dies
     */
    private void reassignSquadToClosestCaptain() {
        Clan clan = getClan();
        if (clan == null) return;

        // Find closest captain
        EntitySoldierBase closestCaptain = null;
        double closestDistance = Double.MAX_VALUE;

        java.util.List<Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);
        for (Entity entity : entityList) {
            if (entity instanceof EntitySoldierBase && entity != this) {
                EntitySoldierBase soldier = (EntitySoldierBase) entity;

                // Check if same clan and is a captain
                if (soldier.getClanName() != null && soldier.getClanName().equals(clanName) && soldier.isCaptain()) {
                    double distance = this.getDistance(soldier);
                    if (distance < closestDistance) {
                        closestDistance = distance;
                        closestCaptain = soldier;
                    }
                }
            }
        }

        // Reassign squad to closest captain
        if (closestCaptain != null) {
            int reassignedCount = 0;
            for (java.util.UUID soldierUUID : new java.util.ArrayList<>(squadSoldiers)) {
                // Find soldier entity
                for (Entity entity : entityList) {
                    if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                        EntitySoldierBase squadMember = (EntitySoldierBase) entity;

                        // Reassign to closest captain
                        squadMember.setCaptainUUID(closestCaptain.getUniqueID());
                        closestCaptain.addSquadSoldier(soldierUUID);
                        reassignedCount++;
                        break;
                    }
                }
            }

            com.yourname.intelligentmobs.IntelligentMobsMod.logger.info(
                "Captain " + soldierID + " died. Reassigned " + reassignedCount +
                " soldiers to closest captain (ID: " + closestCaptain.getSoldierID() + ")"
            );
        } else {
            com.yourname.intelligentmobs.IntelligentMobsMod.logger.warn(
                "Captain " + soldierID + " died but no other captain found to reassign " +
                squadSoldiers.size() + " soldiers"
            );
        }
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
        if (compound.hasKey("IsCaptain")) {
            this.isCaptain = compound.getBoolean("IsCaptain");
        }
        if (compound.hasKey("HordeMode")) {
            this.hordeMode = compound.getBoolean("HordeMode");
        }
        if (compound.hasKey("AvoidClumping")) {
            this.avoidClumping = compound.getBoolean("AvoidClumping");
        }
        if (compound.hasKey("GuardLeaderFormation")) {
            this.guardLeaderFormation = compound.getBoolean("GuardLeaderFormation");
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
        compound.setBoolean("IsCaptain", this.isCaptain);
        compound.setBoolean("HordeMode", this.hordeMode);
        compound.setBoolean("AvoidClumping", this.avoidClumping);
        compound.setBoolean("GuardLeaderFormation", this.guardLeaderFormation);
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

    /**
     * Check if soldier can eat (not on cooldown from being hit)
     */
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

    public boolean isAvoidClumping() {
        return avoidClumping;
    }

    public void setAvoidClumping(boolean avoidClumping) {
        this.avoidClumping = avoidClumping;
    }

    public boolean isGuardLeaderFormation() {
        return guardLeaderFormation;
    }

    public void setGuardLeaderFormation(boolean guardLeaderFormation) {
        this.guardLeaderFormation = guardLeaderFormation;
    }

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
