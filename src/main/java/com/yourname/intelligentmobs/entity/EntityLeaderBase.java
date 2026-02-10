package com.yourname.intelligentmobs.entity;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.ai.EntityAIAttackMeleeExtended;
import com.yourname.intelligentmobs.ai.EntityAIDebugPathfinding;
import com.yourname.intelligentmobs.ai.EntityAIEatFoodLeader;
import com.yourname.intelligentmobs.ai.EntityAIHordeAvoidance;
import com.yourname.intelligentmobs.ai.EntityAILeaderRetreat;
import com.yourname.intelligentmobs.ai.EntityAIProtectMe;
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
    protected boolean guardMode; // Periodically calls soldiers to return
    protected int ticksAlive; // Tracks ticks since spawn for delayed night/storm check
    private static final java.util.UUID WATER_SPEED_MODIFIER_UUID = java.util.UUID.fromString("8e4f5037-db74-5410-cd64-2d8f2d7f8f9b");
    private EntityAIDebugPathfinding debugPathfindingAI; // Debug pathfinding AI task (accessed by command)

    public EntityLeaderBase(World worldIn) {
        super(worldIn);
        this.loadedChunks = new HashSet<>();
        this.experienceValue = 20;
        this.foodID = "minecraft:bread";
        this.foodCount = 10; // Default food count
        this.weapon = null; // No weapon by default
        this.weaponEnchanted = false;
        this.weaponDurability = 0;
        this.guardMode = false;
        this.ticksAlive = 0;
    }

    @Override
    protected void initEntityAI() {
        this.debugPathfindingAI = new EntityAIDebugPathfinding(this);
        this.tasks.addTask(0, new EntityAISwimming(this));
        this.tasks.addTask(1, this.debugPathfindingAI); // Debug pathfinding (highest priority after swimming)
        this.tasks.addTask(2, new EntityAIHordeAvoidance(this, 1.0D)); // Retreat from large groups of enemies while attacking
        this.tasks.addTask(3, new EntityAIProtectMe(this)); // Highest priority - call for protection and retreat
        this.tasks.addTask(4, new EntityAILeaderRetreat(this)); // Retreat when guard mode enabled (fall back command)
        this.tasks.addTask(5, new EntityAIBreakDoor(this));
        this.tasks.addTask(6, new EntityAIAttackMeleeExtended(this, 1.0D, false)); // Attack with extended reach
        this.tasks.addTask(7, new EntityAIEatFoodLeader(this)); // Eat food to heal
        this.tasks.addTask(8, new EntityAIMoveTowardsRestriction(this, 1.0D));
        this.tasks.addTask(9, new EntityAIWander(this, 1.0D));
        this.tasks.addTask(10, new EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        this.tasks.addTask(10, new EntityAILookIdle(this));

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
            // Track ticks alive for spawn delay
            ticksAlive++;

            updateChunkLoading();

            // Auto-equip assigned weapon
            if (weapon != null) {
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
        }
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
        if (compound.hasKey("GuardMode")) {
            this.guardMode = compound.getBoolean("GuardMode");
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
        compound.setBoolean("GuardMode", this.guardMode);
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

    public boolean isGuardMode() {
        return guardMode;
    }

    public void setGuardMode(boolean guardMode) {
        this.guardMode = guardMode;
    }

    public int getTicksAlive() {
        return ticksAlive;
    }

    protected abstract String getRace();
    protected abstract ItemStack getLeaderHelmet();
}
