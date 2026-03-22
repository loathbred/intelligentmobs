package com.yourname.intelligentmobs.entity;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.ai.EntityAIAttackMeleeExtended;
import com.yourname.intelligentmobs.ai.EntityAICombatBlockBreaking;
import com.yourname.intelligentmobs.battle.LeaderBattleManager;
import com.yourname.intelligentmobs.ai.EntityAICombatHealLeader;
import com.yourname.intelligentmobs.ai.EntityAIDebugPathfinding;
import com.yourname.intelligentmobs.ai.EntityAILeaderFormation;
import com.yourname.intelligentmobs.ai.EntityAIEatFoodLeader;
import com.yourname.intelligentmobs.ai.EntityAIPassiveHerbCollect;
import com.yourname.intelligentmobs.ai.EntityAIWorkTask;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.handler.ClanManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.*;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;

public abstract class EntityLeaderBase extends EntityMob {
    protected String clanName;
    protected ForgeChunkManager.Ticket chunkTicket;
    protected Set<ChunkPos> loadedChunks;
    protected String foodID;
    protected int foodCount;
    protected String weapon; // Weapon ID (e.g., "minecraft:wooden_sword")
    protected boolean weaponEnchanted;
    protected int weaponDurability;
    protected String tool; // Tool ID (e.g., "minecraft:iron_hoe") — drives break-speed bonus
    protected int toolDurability;
    protected boolean guardMode; // Periodically calls soldiers to return
    protected int ticksAlive; // Tracks ticks since spawn for delayed night/storm check
    private static final java.util.UUID WATER_SPEED_MODIFIER_UUID = java.util.UUID.fromString("8e4f5037-db74-5410-cd64-2d8f2d7f8f9b");
    private EntityAIDebugPathfinding debugPathfindingAI; // Debug pathfinding AI task (accessed by command)

    // Day/night transition tracking
    private boolean wasDaytime;
    private boolean dayNightInitialized;

    // Melee damage tracking (for combat heal trigger)
    private long lastMeleeDamageTime;
    private boolean combatHealTriggered = false;

    // Eating-during-retreat state (mirrors EntitySoldierBase — used by CombatHealLeader + BattleManager)
    private boolean isEatingDuringRetreat = false;
    private long    lastHitWhileEatingTime = 0;

    // Formation captain: the squad captain this leader follows via EntityAILeaderFormation
    private java.util.UUID formationCaptainUUID = null;

    // Soldier-scatter cache: updated every 40 ticks, read cheaply by retreat AIs each tick
    private boolean soldiersScattered = false;
    private static final double SOLDIER_SCATTER_THRESHOLD = 15.0; // blocks

    // Hive-mind: manages formation and combat assignments for all clan soldiers
    private LeaderBattleManager battleManager;

    // Water exit nudge (prevents edge bobbing when exiting water)
    private boolean wasInWater;
    private static final double WATER_EXIT_NUDGE_STRENGTH = 0.15D;

    public EntityLeaderBase(World worldIn) {
        super(worldIn);
        this.loadedChunks = new HashSet<>();
        this.experienceValue = 20;
        this.foodID = "minecraft:bread";
        this.foodCount = 10; // Default food count
        this.weapon = null; // No weapon by default
        this.weaponEnchanted = false;
        this.weaponDurability = 0;
        this.tool = null;
        this.toolDurability = 0;
        this.guardMode = false;
        this.ticksAlive = 0;
        this.wasInWater = false;
        this.wasDaytime = false;
        this.dayNightInitialized = false;
        this.lastMeleeDamageTime = 0;
        this.battleManager = new LeaderBattleManager(this);
    }

    @Override
    protected void initEntityAI() {
        this.debugPathfindingAI = new EntityAIDebugPathfinding(this);
        this.tasks.addTask(0,  new EntityAISwimming(this));
        this.tasks.addTask(1,  this.debugPathfindingAI); // Debug pathfinding (highest priority after swimming)
        this.tasks.addTask(2,  new EntityAILeaderFormation(this)); // Follow captain with most soldiers
        this.tasks.addTask(4,  new EntityAICombatHealLeader(this)); // Combat heal: flee + eat after melee hit
        this.tasks.addTask(5,  new EntityAICombatBlockBreaking(this)); // Break any obstructing block when chasing
        this.tasks.addTask(6,  new EntityAIBreakDoor(this));
        this.tasks.addTask(7,  new EntityAIAttackMeleeExtended(this, 1.0D, false)); // Attack with extended reach
        this.tasks.addTask(8,  new EntityAIEatFoodLeader(this)); // Passive eat (out of combat only)
        this.tasks.addTask(9,  new EntityAIMoveTowardsRestriction(this, 1.0D));
        this.tasks.addTask(14, new EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        this.tasks.addTask(14, new EntityAILookIdle(this));
        this.tasks.addTask(15, new EntityAIPassiveHerbCollect(this));

        this.targetTasks.addTask(1, new EntityAIHurtByTarget(this, false));
        this.targetTasks.addTask(2, new EntityAINearestAttackableTarget(this, EntityPlayer.class, true));
        this.targetTasks.addTask(3, new EntityAINearestAttackableTarget(this, EntityGhoul.class, true));
    }

    /**
     * Get the debug pathfinding AI task for command access
     */
    public EntityAIDebugPathfinding getDebugPathfindingAI() {
        return debugPathfindingAI;
    }

    /**
     * Get the battle manager — used by orders and siege logic to push soldier assignments.
     */
    public LeaderBattleManager getBattleManager() {
        return battleManager;
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(64.0D);
        this.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.275D); // 10% speed increase (0.25 * 1.1)
        this.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(3.0D);
        this.getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(2.0D);
        this.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(30.0D);
        // Note: 2x attack speed is handled by custom AI cooldown (ATTACK_SPEED doesn't exist for mobs in 1.12.2)
    }

    @Override
    public void onEntityUpdate() {
        super.onEntityUpdate();

        if (!world.isRemote) {
            // Hive-mind: update soldier assignments
            battleManager.update(world);

            // Track ticks alive for spawn delay
            ticksAlive++;

            // Check for night orders 1 second after spawn
            if (ticksAlive == 20) {
                if (!world.isDaytime()) {
                    activateNightOrders();
                } else {
                    activateDayOrders();
                }
                wasDaytime = world.isDaytime();
                dayNightInitialized = true;
            }

            // Update soldier-scatter cache every 2 seconds
            if (ticksAlive % 40 == 0) {
                updateSoldierScatterCache();
            }

            // Detect day/night transitions (check every 2 seconds after initialization)
            if (dayNightInitialized && ticksAlive % 40 == 0) {
                boolean isDaytime = world.isDaytime();
                if (isDaytime && !wasDaytime) {
                    // Night -> Day transition
                    activateDayOrders();
                } else if (!isDaytime && wasDaytime) {
                    // Day -> Night transition
                    activateNightOrders();
                }
                wasDaytime = isDaytime;
            }

            updateChunkLoading();

            // Dynamic mainhand: weapon in combat, tool during work, empty otherwise
            updateMainhandItem();

            // Dynamic water pathfinding - enable when in water, disable when on land
            net.minecraft.pathfinding.PathNavigate navigator = this.getNavigator();
            if (navigator instanceof net.minecraft.pathfinding.PathNavigateGround) {
                net.minecraft.pathfinding.PathNavigateGround groundNav = (net.minecraft.pathfinding.PathNavigateGround) navigator;
                // Enable swimming while in water to allow navigation out
                // Disable when on land to make entity avoid water in pathfinding
                groundNav.setCanSwim(this.isInWater());
            }

            // Apply 20% water movement speed increase when in water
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

            // Water exit nudge - prevents edge bobbing by pushing entity away from water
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

        if (this.getAttackTarget() != null && weapon != null) {
            // Combat: show weapon
            desired = buildItemStack(weapon, weaponDurability);
        } else if (tool != null && com.yourname.intelligentmobs.task.SingleBlockTask.getTaskForSoldier(this.getUniqueID()) != null) {
            // Working: show tool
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

    public void setClanName(String clanName) {
        this.clanName = clanName;
        if (!world.isRemote) {
            updateCustomName();
        }
    }

    protected void updateCustomName() {
        if (clanName != null) {
            String displayName = net.minecraft.util.text.TextFormatting.GOLD + "John " +
                               net.minecraft.util.text.TextFormatting.AQUA + "{" + clanName + "}";
            this.setCustomNameTag(displayName);
            this.setAlwaysRenderNameTag(true);
        }
    }

    public void equipHelmet() {
        ItemStack helmet = getLeaderHelmet();
        if (!helmet.hasTagCompound()) {
            helmet.setTagCompound(new NBTTagCompound());
        }
        helmet.getTagCompound().setBoolean("Unbreakable", true);
        this.setItemStackToSlot(EntityEquipmentSlot.HEAD, helmet);
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();

        if (!world.isRemote && clanName != null) {
            requestChunkLoading();
            updateCustomName();
        }
    }

    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        releaseChunkLoading();
    }

    @Override
    public void onDeath(DamageSource cause) {
        super.onDeath(cause);

        if (!world.isRemote && clanName != null) {
            ClanManager manager = ClanManager.get(world);
            manager.destroyClan(clanName);
        }

        releaseChunkLoading();
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean result = super.attackEntityFrom(source, amount);

        // Track melee damage for combat heal trigger
        // Melee = the immediate source IS the true source (direct hit, not projectile)
        if (result && !world.isRemote && source.getTrueSource() != null
            && source.getImmediateSource() == source.getTrueSource()) {
            lastMeleeDamageTime = world.getTotalWorldTime();
            combatHealTriggered = true;
            // Interrupt eating (mirrors soldier behaviour)
            if (isEatingDuringRetreat) {
                lastHitWhileEatingTime = world.getTotalWorldTime();
                isEatingDuringRetreat  = false;
            }
        }

        return result;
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
        }

        return result;
    }

    protected void requestChunkLoading() {
        if (chunkTicket == null) {
            chunkTicket = ForgeChunkManager.requestTicket(
                IntelligentMobsMod.instance, 
                world, 
                ForgeChunkManager.Type.ENTITY
            );
            
            if (chunkTicket != null) {
                chunkTicket.bindEntity(this);
                updateChunkLoading();
            }
        }
    }

    protected void updateChunkLoading() {
        if (chunkTicket == null) return;

        ChunkPos currentChunk = new ChunkPos(this.getPosition());
        Set<ChunkPos> chunksToLoad = new HashSet<>();

        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                ChunkPos chunkPos = new ChunkPos(currentChunk.x + x, currentChunk.z + z);
                chunksToLoad.add(chunkPos);
            }
        }

        Set<ChunkPos> toUnload = new HashSet<>(loadedChunks);
        toUnload.removeAll(chunksToLoad);
        for (ChunkPos chunk : toUnload) {
            ForgeChunkManager.unforceChunk(chunkTicket, chunk);
        }

        Set<ChunkPos> toLoad = new HashSet<>(chunksToLoad);
        toLoad.removeAll(loadedChunks);
        for (ChunkPos chunk : toLoad) {
            ForgeChunkManager.forceChunk(chunkTicket, chunk);
        }

        loadedChunks = chunksToLoad;
    }

    protected void releaseChunkLoading() {
        if (chunkTicket != null) {
            for (ChunkPos chunk : loadedChunks) {
                ForgeChunkManager.unforceChunk(chunkTicket, chunk);
            }
            ForgeChunkManager.releaseTicket(chunkTicket);
            chunkTicket = null;
            loadedChunks.clear();
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        if (compound.hasKey("ClanName")) {
            this.clanName = compound.getString("ClanName");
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
        if (compound.hasKey("GuardMode")) {
            this.guardMode = compound.getBoolean("GuardMode");
        }
        if (compound.hasKey("TicksAlive")) {
            this.ticksAlive = compound.getInteger("TicksAlive");
        }
        if (compound.hasKey("DayNightInitialized")) {
            this.dayNightInitialized = compound.getBoolean("DayNightInitialized");
            this.wasDaytime = compound.getBoolean("WasDaytime");
        }
        if (compound.hasKey("FormationCaptainUUIDMost")) {
            this.formationCaptainUUID = compound.getUniqueId("FormationCaptainUUID");
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        if (this.clanName != null) {
            compound.setString("ClanName", this.clanName);
        }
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
        compound.setBoolean("GuardMode", this.guardMode);
        compound.setInteger("TicksAlive", this.ticksAlive);
        compound.setBoolean("WasDaytime", this.wasDaytime);
        compound.setBoolean("DayNightInitialized", this.dayNightInitialized);
        if (this.formationCaptainUUID != null) {
            compound.setUniqueId("FormationCaptainUUID", this.formationCaptainUUID);
        }
    }

    @Nullable
    public String getClanName() {
        return clanName;
    }

    @Nullable
    public Clan getClan() {
        if (clanName == null) return null;
        return ClanManager.get(world).getClan(clanName);
    }

    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return true;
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

    /**
     * Leaders have same reach as soldiers
     */
    public double getAttackReachDistance() {
        return 2.0D; // Same as soldiers (reduced by 1.0 blocks)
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

    public boolean isGuardMode() {
        return guardMode;
    }

    public void setGuardMode(boolean guardMode) {
        this.guardMode = guardMode;
    }

    public long getLastMeleeDamageTime() {
        return lastMeleeDamageTime;
    }

    public boolean hasCombatHealTrigger() {
        return combatHealTriggered;
    }

    public void consumeCombatHealTrigger() {
        combatHealTriggered = false;
    }

    public int getTicksAlive() {
        return ticksAlive;
    }

    /**
     * Activate day orders - disable guard mode.
     * Work orders (getwood, digshaft) must be issued manually via commands.
     */
    private void activateDayOrders() {
        Clan clan = getClan();
        if (clan == null) return;

        // Disable guard mode during day
        this.guardMode = false;

        // Start Day-0 spawn plan on first ever activation (Day0Plan guards against re-runs)
        com.yourname.intelligentmobs.order.Day0Plan.startIfNeeded(clan, world);

        announceToNearbyPlayers("The sun rises. Soldiers, begin your work.", net.minecraft.util.text.TextFormatting.YELLOW);

        IntelligentMobsMod.logger.info(
            clan.getClanName() + " leader activated day orders: guard mode OFF"
        );
    }

    /**
     * Activate night orders when night begins
     * - Cancels day plan and all work tasks
     * - Enables all combat modifiers (horde mode, guard formation, avoid clumping)
     * - Equips weapons for unarmed soldiers
     */
    private void activateNightOrders() {
        Clan clan = getClan();
        if (clan == null) return;

        // Cancel active day plans
        com.yourname.intelligentmobs.order.DayPlan.cancelPlan(clan.getClanName(), world);
        com.yourname.intelligentmobs.order.Day0Plan.cancel(clan.getClanName(), world);

        // Cancel any active shaft projects for this clan's soldiers — ShaftDigTask.isCompleted()
        // checks project.isActive(), so removeTask alone is not enough to stop the AI.
        for (java.util.UUID soldierUUID : clan.getSoldiers()) {
            com.yourname.intelligentmobs.task.SingleBlockTask task =
                com.yourname.intelligentmobs.task.SingleBlockTask.getTaskForSoldier(soldierUUID);
            if (task instanceof com.yourname.intelligentmobs.task.ShaftDigTask) {
                com.yourname.intelligentmobs.task.ShaftProject project =
                    com.yourname.intelligentmobs.task.ShaftProject.getProject(
                        ((com.yourname.intelligentmobs.task.ShaftDigTask) task).getProjectId());
                if (project != null) {
                    project.cancel("night orders");
                }
            }
        }

        // Cancel all active orders for this clan (getwood, digshaft, etc.)
        java.util.List<com.yourname.intelligentmobs.order.Order> clanOrders =
            com.yourname.intelligentmobs.command.CommandOrder.ACTIVE_ORDERS.get(clan.getClanName());
        int ordersCancelled = 0;
        if (clanOrders != null && !clanOrders.isEmpty()) {
            for (com.yourname.intelligentmobs.order.Order order : clanOrders) {
                order.cancelOrder();
                ordersCancelled++;
            }
            clanOrders.clear();
        }

        int unarmedCount = 0;
        int totalSoldiers = 0;
        int tasksCleared = 0;

        // Enable combat modifiers and clear tasks for all soldiers
        for (java.util.UUID soldierUUID : clan.getSoldiers()) {
            EntitySoldierBase soldier = findSoldierByUUID(soldierUUID);
            if (soldier != null) {
                totalSoldiers++;

                // Clear any work tasks
                if (com.yourname.intelligentmobs.task.SingleBlockTask.getTaskForSoldier(soldierUUID) != null) {
                    com.yourname.intelligentmobs.task.SingleBlockTask.removeTask(soldierUUID);
                    tasksCleared++;
                }

                soldier.setHordeMode(true);

                // Check if soldier is unarmed
                if (soldier.getHeldItemMainhand().isEmpty()) {
                    unarmedCount++;
                }
            }
        }

        announceToNearbyPlayers("Night falls! All soldiers, to arms!", net.minecraft.util.text.TextFormatting.RED);

        // Equip swords if soldiers are unarmed
        if (unarmedCount > 0) {
            int equippedCount = com.yourname.intelligentmobs.handler.SwordEquipmentHandler.equipSoldiers(world, clan);
            IntelligentMobsMod.logger.info(
                clan.getClanName() + " leader activated night orders: " +
                totalSoldiers + " soldiers ready, " + equippedCount + " equipped with weapons, " +
                tasksCleared + " tasks cleared, " + ordersCancelled + " orders cancelled"
            );
        } else {
            IntelligentMobsMod.logger.info(
                clan.getClanName() + " leader activated night orders: " +
                totalSoldiers + " soldiers ready, " +
                tasksCleared + " tasks cleared, " + ordersCancelled + " orders cancelled"
            );
        }
    }

    /**
     * Returns true when more than half of this clan's loaded soldiers are
     * farther than {@code SOLDIER_SCATTER_THRESHOLD} blocks away.
     * Value is refreshed every 40 ticks; safe to read every tick.
     */
    public boolean isSoldiersScattered() {
        return soldiersScattered;
    }

    private void updateSoldierScatterCache() {
        Clan clan = getClan();
        if (clan == null) { soldiersScattered = false; return; }
        java.util.Set<java.util.UUID> soldierIds = clan.getSoldiers();
        if (soldierIds.isEmpty()) { soldiersScattered = false; return; }

        int loaded = 0, distant = 0;
        for (net.minecraft.entity.Entity e : world.loadedEntityList) {
            if (!(e instanceof EntitySoldierBase)) continue;
            if (!soldierIds.contains(e.getUniqueID())) continue;
            loaded++;
            if (getDistance(e) > SOLDIER_SCATTER_THRESHOLD) distant++;
        }
        soldiersScattered = loaded > 0 && distant * 2 > loaded;
    }

    /**
     * Find soldier entity by UUID
     */
    private EntitySoldierBase findSoldierByUUID(java.util.UUID uuid) {
        for (net.minecraft.entity.Entity entity : world.loadedEntityList) {
            if (entity.getUniqueID().equals(uuid) && entity instanceof EntitySoldierBase) {
                return (EntitySoldierBase) entity;
            }
        }
        return null;
    }

    /**
     * Broadcast a chat message from this leader to all players within 64 blocks.
     */
    public void announceToNearbyPlayers(String message, net.minecraft.util.text.TextFormatting color) {
        if (world.isRemote || clanName == null) return;
        String fullMessage = color + "[" + clanName + " Leader]: "
            + net.minecraft.util.text.TextFormatting.WHITE + message;
        net.minecraft.util.text.TextComponentString text =
            new net.minecraft.util.text.TextComponentString(fullMessage);
        for (net.minecraft.entity.player.EntityPlayer player : world.playerEntities) {
            if (player.getDistance(this) <= 64.0) {
                player.sendMessage(text);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Eating-during-retreat (mirrors EntitySoldierBase)
    // -------------------------------------------------------------------------

    public boolean isEatingDuringRetreat() { return isEatingDuringRetreat; }
    public void    setEatingDuringRetreat(boolean val) { isEatingDuringRetreat = val; }

    /** Returns true when enough time has passed since the last interrupted-eat hit (5 s cooldown). */
    public boolean canEatFood() {
        return (world.getTotalWorldTime() - lastHitWhileEatingTime) > 100L;
    }

    // -------------------------------------------------------------------------
    // Formation captain (set by LeaderBattleManager, read by EntityAILeaderFormation)
    // -------------------------------------------------------------------------

    public java.util.UUID getFormationCaptainUUID() { return formationCaptainUUID; }
    public void           setFormationCaptainUUID(java.util.UUID uuid) { formationCaptainUUID = uuid; }

    protected abstract String getRace();
    protected abstract ItemStack getLeaderHelmet();
}
