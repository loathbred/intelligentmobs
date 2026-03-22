/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.flemmli97.tenshilib.common.config.ConfigUtils$LoadState
 *  com.flemmli97.tenshilib.common.events.PathFindInitEvent
 *  com.flemmli97.tenshilib.common.javahelper.ReflectionUtils
 *  com.google.common.collect.Lists
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityCreature
 *  net.minecraft.entity.EntityList
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.entity.IEntityOwnable
 *  net.minecraft.entity.SharedMonsterAttributes
 *  net.minecraft.entity.ai.EntityAIAttackMelee
 *  net.minecraft.entity.ai.EntityAIBase
 *  net.minecraft.entity.ai.EntityAINearestAttackableTarget
 *  net.minecraft.entity.ai.EntityAITarget
 *  net.minecraft.entity.ai.EntityAITasks
 *  net.minecraft.entity.ai.EntityAITasks$EntityAITaskEntry
 *  net.minecraft.entity.ai.attributes.IAttribute
 *  net.minecraft.entity.ai.attributes.IAttributeInstance
 *  net.minecraft.entity.item.EntityItem
 *  net.minecraft.entity.monster.EntityEnderman
 *  net.minecraft.entity.monster.EntityMob
 *  net.minecraft.entity.monster.EntityPigZombie
 *  net.minecraft.entity.passive.EntityVillager
 *  net.minecraft.entity.player.EntityPlayer
 *  net.minecraft.init.Enchantments
 *  net.minecraft.inventory.EntityEquipmentSlot
 *  net.minecraft.inventory.IInventory
 *  net.minecraft.item.ItemArmor
 *  net.minecraft.item.ItemStack
 *  net.minecraft.pathfinding.NodeProcessor
 *  net.minecraft.pathfinding.Path
 *  net.minecraft.pathfinding.PathFinder
 *  net.minecraft.pathfinding.PathNavigate
 *  net.minecraft.pathfinding.PathNavigateClimber
 *  net.minecraft.pathfinding.PathNavigateGround
 *  net.minecraft.pathfinding.PathNavigateSwimmer
 *  net.minecraft.tileentity.TileEntity
 *  net.minecraft.util.DamageSource
 *  net.minecraft.util.EnumHand
 *  net.minecraft.util.EnumParticleTypes
 *  net.minecraft.util.ResourceLocation
 *  net.minecraft.world.EnumSkyBlock
 *  net.minecraftforge.common.capabilities.ICapabilityProvider
 *  net.minecraftforge.event.AttachCapabilitiesEvent
 *  net.minecraftforge.event.entity.EntityEvent$EntityConstructing
 *  net.minecraftforge.event.entity.EntityJoinWorldEvent
 *  net.minecraftforge.event.entity.living.LivingAttackEvent
 *  net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent
 *  net.minecraftforge.event.entity.living.LivingEvent
 *  net.minecraftforge.event.entity.living.LivingHurtEvent
 *  net.minecraftforge.event.entity.living.LivingSpawnEvent$CheckSpawn
 *  net.minecraftforge.event.entity.player.PlayerInteractEvent$EntityInteract
 *  net.minecraftforge.event.entity.player.PlayerInteractEvent$RightClickBlock
 *  net.minecraftforge.fml.client.event.ConfigChangedEvent$OnConfigChangedEvent
 *  net.minecraftforge.fml.common.ObfuscationReflectionHelper
 *  net.minecraftforge.fml.common.eventhandler.Event$Result
 *  net.minecraftforge.fml.common.eventhandler.SubscribeEvent
 *  techguns.entities.ai.EntityAIRangedAttack
 *  techguns.items.guns.GenericGun
 */
package com.flemmli97.improvedmobs.handler;

import com.flemmli97.improvedmobs.entity.ai.EntityAIBlockBreaking;
import com.flemmli97.improvedmobs.entity.ai.EntityAIClimbLadder;
import com.flemmli97.improvedmobs.entity.ai.EntityAIRideBoat;
import com.flemmli97.improvedmobs.entity.ai.EntityAISteal;
import com.flemmli97.improvedmobs.entity.ai.EntityAITechGuns;
import com.flemmli97.improvedmobs.entity.ai.EntityAIUseItem;
import com.flemmli97.improvedmobs.entity.ai.NewWalkNodeProcessor;
import com.flemmli97.improvedmobs.handler.DifficultyData;
import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import com.flemmli97.improvedmobs.handler.config.EntityModifyFlagConfig;
import com.flemmli97.improvedmobs.handler.helper.GeneralHelperMethods;
import com.flemmli97.improvedmobs.handler.helper.IMAttributes;
import com.flemmli97.improvedmobs.handler.packet.PacketHandler;
import com.flemmli97.improvedmobs.handler.packet.PathDebugging;
import com.flemmli97.improvedmobs.handler.tilecap.ITileOpened;
import com.flemmli97.improvedmobs.handler.tilecap.TileCapProvider;
import com.flemmli97.tenshilib.common.config.ConfigUtils;
import com.flemmli97.tenshilib.common.events.PathFindInitEvent;
import com.flemmli97.tenshilib.common.javahelper.ReflectionUtils;
import com.google.common.collect.Lists;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIAttackMelee;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAINearestAttackableTarget;
import net.minecraft.entity.ai.EntityAITarget;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityEnderman;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Enchantments;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.NodeProcessor;
import net.minecraft.pathfinding.Path;
import net.minecraft.pathfinding.PathFinder;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.pathfinding.PathNavigateClimber;
import net.minecraft.pathfinding.PathNavigateGround;
import net.minecraft.pathfinding.PathNavigateSwimmer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.EnumSkyBlock;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import techguns.entities.ai.EntityAIRangedAttack;
import techguns.items.guns.GenericGun;

public class EventHandlerAI {
    public static final ResourceLocation TileCap = new ResourceLocation("improvedmobs", "openedFlag");
    public static final String breaker = "improvedmobs:Breaker";
    private static final String modifyArmor = "improvedmobs:InitArmor";
    private static final String modifyHeld = "improvedmobs:InitHeld";
    private static final String modifyAttributes = "improvedmobs:InitAttr";
    private static final String enchanted = "improvedmobs:Enchanted";
    private Field entity;
    private Field nodeProcessor;
    private Field targetClass;
    private Field shouldCheckSight;

    @SubscribeEvent
    public void attachCapability(AttachCapabilitiesEvent<TileEntity> event) {
        if (event.getObject() instanceof IInventory) {
            event.addCapability(TileCap, (ICapabilityProvider)new TileCapProvider());
        }
    }

    @SubscribeEvent
    public void config(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (event.getModID().equals("improvedmobs")) {
            ConfigHandler.load(ConfigUtils.LoadState.SYNC);
        }
    }

    @SubscribeEvent
    public void modifyPathfinder(PathFindInitEvent event) {
        if (this.entity == null) {
            this.entity = ObfuscationReflectionHelper.findField(PathNavigate.class, (String)"field_75515_a");
        }
        if (this.nodeProcessor == null) {
            this.nodeProcessor = ObfuscationReflectionHelper.findField(PathNavigate.class, (String)"field_179695_a");
        }
        if (event.getNavigator() instanceof PathNavigateGround) {
            NewWalkNodeProcessor walkNode = new NewWalkNodeProcessor();
            EntityLiving entity = (EntityLiving)ReflectionUtils.getFieldValue((Field)this.entity, (Object)event.getNavigator());
            walkNode.setBreakBlocks(entity.func_184216_O().contains(breaker));
            walkNode.func_186317_a(true);
            walkNode.func_186321_b(true);
            ReflectionUtils.setFieldValue((Field)this.nodeProcessor, (Object)event.getNavigator(), (Object)((Object)walkNode));
            event.setPathFinder(new PathFinder((NodeProcessor)walkNode));
        }
    }

    @SubscribeEvent
    public void entityProps(EntityEvent.EntityConstructing e) {
        if (e.getEntity().field_70170_p != null && !e.getEntity().field_70170_p.field_72995_K && e.getEntity() instanceof EntityLiving) {
            EntityLiving living = (EntityLiving)e.getEntity();
            if (DifficultyData.getDifficulty(living.field_70170_p, living) >= ConfigHandler.difficultyBreak && ConfigHandler.breakerChance != 0.0f && e.getEntity().field_70170_p.field_73012_v.nextFloat() < ConfigHandler.breakerChance && !ConfigHandler.entityBlacklist.testForFlag(living, EntityModifyFlagConfig.Flags.BLOCKBREAK, ConfigHandler.mobListBreakWhitelist)) {
                e.getEntity().func_184211_a(breaker);
            }
            if (!ConfigHandler.entityBlacklist.testForFlag(living, EntityModifyFlagConfig.Flags.ARMOR, ConfigHandler.armorMobWhitelist)) {
                living.getEntityData().func_74757_a(modifyArmor, false);
            }
            if (!ConfigHandler.entityBlacklist.testForFlag(living, EntityModifyFlagConfig.Flags.HELDITEMS, ConfigHandler.heldMobWhitelist)) {
                living.getEntityData().func_74757_a(modifyHeld, false);
            }
            if (!ConfigHandler.entityBlacklist.testForFlag(living, EntityModifyFlagConfig.Flags.ATTRIBUTES, ConfigHandler.mobAttributeWhitelist)) {
                living.getEntityData().func_74757_a(modifyAttributes, false);
                IMAttributes.apply((EntityLivingBase)living);
            }
        }
    }

    @SubscribeEvent
    public void entityProps(LivingSpawnEvent.CheckSpawn e) {
        if (e.getEntityLiving() instanceof EntityLiving && !e.getWorld().field_72995_K && GeneralHelperMethods.isMobInList((EntityLiving)e.getEntityLiving(), ConfigHandler.mobListLight, ConfigHandler.mobListLightBlackList)) {
            int light = e.getWorld().func_175642_b(EnumSkyBlock.BLOCK, e.getEntity().func_180425_c());
            if (light >= ConfigHandler.light) {
                e.setResult(Event.Result.DENY);
            } else {
                e.setResult(Event.Result.ALLOW);
            }
        }
    }

    @SubscribeEvent
    public void onEntityLoad(EntityJoinWorldEvent e) {
        if (this.targetClass == null) {
            this.targetClass = ObfuscationReflectionHelper.findField(EntityAINearestAttackableTarget.class, (String)"field_75307_b");
        }
        if (this.shouldCheckSight == null) {
            this.shouldCheckSight = ObfuscationReflectionHelper.findField(EntityAITarget.class, (String)"field_75297_f");
        }
        if (e.getWorld().field_72995_K) {
            return;
        }
        boolean mobGriefing = e.getWorld().func_82736_K().func_82766_b("mobGriefing");
        if (e.getEntity() instanceof EntityLiving) {
            EntityLiving living2 = (EntityLiving)e.getEntity();
            this.applyAttributesAndItems(living2);
            if (living2.func_184216_O().contains(breaker)) {
                living2.field_70715_bh.field_75782_a.forEach(t -> {
                    EntityAINearestAttackableTarget aiNearestTarget;
                    Class targetCls;
                    if (t.field_75733_a instanceof EntityAINearestAttackableTarget && (targetCls = (Class)ReflectionUtils.getFieldValue((Field)this.targetClass, (Object)(aiNearestTarget = (EntityAINearestAttackableTarget)t.field_75733_a))) == EntityPlayer.class) {
                        ReflectionUtils.setFieldValue((Field)this.shouldCheckSight, (Object)aiNearestTarget, (Object)false);
                    }
                });
                if (mobGriefing) {
                    living2.field_70714_bg.func_75776_a(1, (EntityAIBase)new EntityAIBlockBreaking(living2));
                    ItemStack stack = ConfigHandler.breakingItem.getStack();
                    if (!ConfigHandler.shouldDropEquip) {
                        stack.func_77966_a(Enchantments.field_190940_C, 1);
                    }
                    living2.func_184201_a(EntityEquipmentSlot.OFFHAND, stack);
                }
            }
            if (!ConfigHandler.entityBlacklist.testForFlag(living2, EntityModifyFlagConfig.Flags.USEITEM, ConfigHandler.mobListUseWhitelist)) {
                living2.field_70714_bg.func_75776_a(1, (EntityAIBase)new EntityAIUseItem(living2, 15.0f));
                EntityAITechGuns.applyAI(living2);
            }
            if (!(ConfigHandler.entityBlacklist.testForFlag(living2, EntityModifyFlagConfig.Flags.SWIMMRIDE, ConfigHandler.mobListBoatWhitelist) || living2.func_70648_aU() || living2.func_70661_as() instanceof PathNavigateSwimmer)) {
                living2.field_70714_bg.func_75776_a(6, (EntityAIBase)new EntityAIRideBoat(living2));
            }
            if (!ConfigHandler.entityBlacklist.testForFlag(living2, EntityModifyFlagConfig.Flags.LADDER, ConfigHandler.mobListLadderWhitelist) && !(living2.func_70661_as() instanceof PathNavigateClimber)) {
                living2.field_70714_bg.func_75776_a(4, (EntityAIBase)new EntityAIClimbLadder(living2));
            }
        }
        if (e.getEntity() instanceof EntityCreature) {
            List<Class<? extends EntityLiving>> clssL;
            boolean neutral;
            EntityCreature creature = (EntityCreature)e.getEntity();
            if (DifficultyData.getDifficulty(creature.field_70170_p, (EntityLiving)creature) >= ConfigHandler.difficultySteal && mobGriefing && ConfigHandler.stealerChance != 0.0f && e.getEntity().field_70170_p.field_73012_v.nextFloat() < ConfigHandler.stealerChance && !ConfigHandler.entityBlacklist.testForFlag((EntityLiving)creature, EntityModifyFlagConfig.Flags.STEAL, ConfigHandler.mobListStealWhitelist)) {
                creature.field_70714_bg.func_75776_a(5, (EntityAIBase)new EntityAISteal(creature));
            }
            boolean villager = false;
            boolean bl = neutral = creature instanceof EntityEnderman || creature instanceof EntityPigZombie;
            if (!ConfigHandler.entityBlacklist.testForFlag((EntityLiving)creature, EntityModifyFlagConfig.Flags.TARGETVILLAGER, ConfigHandler.targetVillagerWhitelist)) {
                villager = true;
                if (!neutral) {
                    creature.field_70715_bh.func_75776_a(2, (EntityAIBase)new EntityAINearestAttackableTarget(creature, EntityVillager.class, !creature.func_184216_O().contains("Breaker") && (double)creature.field_70170_p.field_73012_v.nextFloat() <= 0.5));
                }
            }
            if (ConfigHandler.neutralAggressiv != 0.0f && creature.field_70170_p.field_73012_v.nextFloat() <= ConfigHandler.neutralAggressiv && neutral) {
                creature.field_70715_bh.func_75776_a(1, (EntityAIBase)new EntityAINearestAttackableTarget(creature, EntityPlayer.class, !creature.func_184216_O().contains("Breaker") && (double)creature.field_70170_p.field_73012_v.nextFloat() <= 0.5));
                if (villager) {
                    creature.field_70715_bh.func_75776_a(2, (EntityAIBase)new EntityAINearestAttackableTarget(creature, EntityVillager.class, !creature.func_184216_O().contains("Breaker") && (double)creature.field_70170_p.field_73012_v.nextFloat() <= 0.5));
                }
            }
            if ((clssL = ConfigHandler.autoTargets.get(EntityList.func_191301_a((Entity)creature))) != null) {
                creature.field_70715_bh.func_75776_a(3, (EntityAIBase)new EntityAINearestAttackableTarget(creature, EntityLiving.class, 10, !creature.func_184216_O().contains("Breaker"), false, living -> clssL.contains(living.getClass())));
            }
        }
    }

    private void applyAttributesAndItems(EntityLiving living) {
        if (living.getEntityData().func_74764_b(modifyArmor) && !living.getEntityData().func_74767_n(modifyArmor)) {
            GeneralHelperMethods.equipArmor(living);
            living.getEntityData().func_74757_a(modifyArmor, true);
        }
        if (living.getEntityData().func_74764_b(modifyHeld) && !living.getEntityData().func_74767_n(modifyHeld)) {
            GeneralHelperMethods.equipHeld(living);
            living.getEntityData().func_74757_a(modifyHeld, true);
        }
        if (ConfigHandler.baseEnchantChance != 0.0f && !living.getEntityData().func_74764_b(enchanted)) {
            GeneralHelperMethods.enchantGear(living);
            living.getEntityData().func_74757_a(enchanted, true);
        }
        if (living.getEntityData().func_74764_b(modifyAttributes) && !living.getEntityData().func_74767_n(modifyAttributes)) {
            if (ConfigHandler.healthIncrease != 0.0f && !ConfigHandler.useScalingHealthMod) {
                GeneralHelperMethods.modifyAttr(living, SharedMonsterAttributes.field_111267_a, (double)ConfigHandler.healthIncrease * 0.016, ConfigHandler.healthMax, true);
                living.func_70606_j(living.func_110138_aP());
            }
            if (ConfigHandler.damageIncrease != 0.0f && !ConfigHandler.useScalingHealthMod) {
                GeneralHelperMethods.modifyAttr(living, SharedMonsterAttributes.field_111264_e, (double)ConfigHandler.damageIncrease * 0.008, ConfigHandler.damageMax, true);
            }
            if (ConfigHandler.speedIncrease != 0.0f) {
                GeneralHelperMethods.modifyAttr(living, SharedMonsterAttributes.field_111263_d, (double)ConfigHandler.speedIncrease * 8.0E-4, ConfigHandler.speedMax, false);
            }
            if (ConfigHandler.knockbackIncrease != 0.0f) {
                GeneralHelperMethods.modifyAttr(living, SharedMonsterAttributes.field_111266_c, (double)ConfigHandler.knockbackIncrease * 0.002, ConfigHandler.knockbackMax, false);
            }
            if (ConfigHandler.magicResIncrease != 0.0f) {
                GeneralHelperMethods.modifyAttr(living, IMAttributes.MAGIC_RES, (double)ConfigHandler.magicResIncrease * 0.0016, ConfigHandler.magicResMax, false);
            }
            if (ConfigHandler.projectileIncrease != 0.0f) {
                GeneralHelperMethods.modifyAttr(living, IMAttributes.PROJ_BOOST, (double)ConfigHandler.projectileIncrease * 0.008, ConfigHandler.projectileMax, false);
            }
            living.getEntityData().func_74757_a(modifyAttributes, true);
        }
    }

    @SubscribeEvent
    public void pathDebug(LivingEvent e) {
        Path path;
        if (ConfigHandler.debugPath && e.getEntityLiving() instanceof EntityLiving && !e.getEntityLiving().field_70170_p.field_72995_K && (path = ((EntityLiving)e.getEntityLiving()).func_70661_as().func_75505_d()) != null) {
            for (int i = 0; i < path.func_75874_d(); ++i) {
                PacketHandler.sendToAllAround(new PathDebugging(EnumParticleTypes.NOTE.func_179348_c(), path.func_75877_a((int)i).field_75839_a, path.func_75877_a((int)i).field_75837_b, path.func_75877_a((int)i).field_75838_c), 0, e.getEntityLiving().field_70165_t, e.getEntityLiving().field_70163_u, e.getEntityLiving().field_70161_v, 64.0);
            }
            PacketHandler.sendToAllAround(new PathDebugging(EnumParticleTypes.HEART.func_179348_c(), path.func_75870_c().field_75839_a, path.func_75870_c().field_75837_b, path.func_75870_c().field_75838_c), 0, e.getEntityLiving().field_70165_t, e.getEntityLiving().field_70163_u, e.getEntityLiving().field_70161_v, 64.0);
        }
    }

    @SubscribeEvent
    public void hurtEvent(LivingHurtEvent e) {
        DamageSource source = e.getSource();
        if (source.func_76352_a() && source.func_76346_g() instanceof EntityMob) {
            e.setAmount((float)((double)e.getAmount() * (1.0 + this.getAttValue((EntityMob)source.func_76346_g(), IMAttributes.PROJ_BOOST))));
        }
        if (e.getEntity() instanceof EntityMob && e.getSource().func_82725_o()) {
            e.setAmount((float)((double)e.getAmount() * (1.0 - this.getAttValue((EntityMob)e.getEntity(), IMAttributes.MAGIC_RES))));
        }
    }

    private double getAttValue(EntityMob mob, IAttribute att) {
        IAttributeInstance inst = mob.func_110148_a(att);
        if (inst != null) {
            return inst.func_111126_e();
        }
        return 0.0;
    }

    @SubscribeEvent
    public void attackEvent(LivingAttackEvent e) {
        if (!ConfigHandler.friendlyFire && e.getEntityLiving() instanceof IEntityOwnable && !e.getEntityLiving().field_70170_p.field_72995_K) {
            IEntityOwnable pet = (IEntityOwnable)e.getEntityLiving();
            if (e.getSource().func_76346_g() != null && e.getSource().func_76346_g() == pet.func_70902_q() && !e.getSource().func_76346_g().func_70093_af()) {
                e.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void openTile(PlayerInteractEvent.RightClickBlock e) {
        ITileOpened cap;
        TileEntity tile;
        if (!e.getWorld().field_72995_K && !e.getEntityPlayer().func_70093_af() && (tile = e.getWorld().func_175625_s(e.getPos())) instanceof IInventory && (cap = (ITileOpened)tile.getCapability(TileCapProvider.OpenedCap, null)) != null) {
            cap.setOpened(tile);
        }
    }

    @SubscribeEvent
    public void equipPet(PlayerInteractEvent.EntityInteract e) {
        if (e.getHand() == EnumHand.MAIN_HAND && e.getTarget() instanceof EntityLiving && e.getTarget() instanceof IEntityOwnable && !e.getTarget().field_70170_p.field_72995_K && e.getEntityPlayer().func_70093_af() && !GeneralHelperMethods.isMobInList((EntityLiving)e.getTarget(), ConfigHandler.petArmorBlackList, ConfigHandler.petWhiteList)) {
            IEntityOwnable pet = (IEntityOwnable)e.getTarget();
            if (e.getEntityPlayer() == pet.func_70902_q()) {
                EntityLiving living = (EntityLiving)e.getTarget();
                ItemStack heldItem = e.getEntityPlayer().func_184614_ca();
                if (heldItem.func_77973_b() instanceof ItemArmor) {
                    ItemArmor armor = (ItemArmor)heldItem.func_77973_b();
                    EntityEquipmentSlot type = armor.field_77881_a;
                    switch (type) {
                        case HEAD: {
                            this.equipPetItem(e.getEntityPlayer(), living, heldItem, EntityEquipmentSlot.HEAD);
                            break;
                        }
                        case CHEST: {
                            this.equipPetItem(e.getEntityPlayer(), living, heldItem, EntityEquipmentSlot.CHEST);
                            break;
                        }
                        case LEGS: {
                            this.equipPetItem(e.getEntityPlayer(), living, heldItem, EntityEquipmentSlot.LEGS);
                            break;
                        }
                        case FEET: {
                            this.equipPetItem(e.getEntityPlayer(), living, heldItem, EntityEquipmentSlot.FEET);
                            break;
                        }
                    }
                    e.setCanceled(true);
                }
            }
        }
    }

    private void equipPetItem(EntityPlayer player, EntityLiving living, ItemStack stack, EntityEquipmentSlot slot) {
        ItemStack current = living.func_184582_a(slot);
        if (!current.func_190926_b() && !player.field_71075_bZ.field_75098_d) {
            EntityItem entityitem = new EntityItem(living.field_70170_p, living.field_70165_t, living.field_70163_u, living.field_70161_v, current);
            entityitem.func_174868_q();
            living.field_70170_p.func_72838_d((Entity)entityitem);
        }
        living.func_184201_a(slot, stack.func_77946_l());
        if (!player.field_71075_bZ.field_75098_d) {
            stack.func_190918_g(1);
        }
    }

    @SubscribeEvent
    public void techGunsChange(LivingEquipmentChangeEvent event) {
        if (ConfigHandler.useTGunsMod && !event.getEntity().field_70170_p.field_72995_K && event.getEntity() instanceof EntityMob && event.getSlot() == EntityEquipmentSlot.MAINHAND && event.getTo().func_77973_b() instanceof GenericGun) {
            EntityMob mob = (EntityMob)event.getEntity();
            boolean hadAI = false;
            ArrayList list = Lists.newArrayList();
            for (EntityAITasks.EntityAITaskEntry entry : mob.field_70714_bg.field_75782_a) {
                if (entry.field_75733_a instanceof EntityAITechGuns) {
                    list.add((EntityAITechGuns)entry.field_75733_a);
                }
                if (!(entry.field_75733_a instanceof EntityAIRangedAttack)) continue;
                hadAI = true;
            }
            list.forEach(arg_0 -> ((EntityAITasks)mob.field_70714_bg).func_85156_a(arg_0));
            if (!hadAI) {
                EntityAITechGuns.applyAI((EntityLiving)mob);
            }
        }
    }

    public static void removeAttackAI(EntityMob mob) {
        ArrayList list = Lists.newArrayList();
        mob.field_70714_bg.field_75782_a.forEach(entry -> {
            if (entry.field_75733_a instanceof EntityAIAttackMelee) {
                list.add((EntityAIAttackMelee)entry.field_75733_a);
            }
        });
        list.forEach(arg_0 -> ((EntityAITasks)mob.field_70714_bg).func_85156_a(arg_0));
    }
}

