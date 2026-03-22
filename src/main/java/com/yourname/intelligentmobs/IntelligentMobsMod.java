package com.yourname.intelligentmobs;

import com.yourname.intelligentmobs.ai.GhoulBreakableBlocks;
import com.yourname.intelligentmobs.block.BlockNavSolid;
import com.yourname.intelligentmobs.block.BlockNavSolidGlass;
import com.yourname.intelligentmobs.command.CommandClan;
import com.yourname.intelligentmobs.item.ItemCrudeArmor;
import com.yourname.intelligentmobs.command.CommandClanResource;
import com.yourname.intelligentmobs.command.CommandDebug;
import com.yourname.intelligentmobs.command.CommandDigShaft;
import com.yourname.intelligentmobs.command.CommandLeaderGuardMode;
import com.yourname.intelligentmobs.command.CommandNightOrders;
import com.yourname.intelligentmobs.command.CommandOrder;
import com.yourname.intelligentmobs.command.CommandPromoteCaptain;
import com.yourname.intelligentmobs.command.CommandSoldierSettings;
import com.yourname.intelligentmobs.command.CommandSpawnLeader;
import com.yourname.intelligentmobs.command.CommandSpawnSoldier;
import com.yourname.intelligentmobs.command.CommandTask;
import com.yourname.intelligentmobs.entity.*;
import com.yourname.intelligentmobs.handler.NightSettingsHandler;
import com.yourname.intelligentmobs.task.ShaftProject;
import com.yourname.intelligentmobs.network.PacketHandler;
import com.yourname.intelligentmobs.handler.SpawnEventHandler;
import com.yourname.intelligentmobs.handler.SwordEquipmentHandler;
import com.yourname.intelligentmobs.proxy.CommonProxy;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import org.apache.logging.log4j.Logger;

@Mod(modid = IntelligentMobsMod.MODID, name = IntelligentMobsMod.NAME, version = IntelligentMobsMod.VERSION)
public class IntelligentMobsMod {
    public static final String MODID = "intelligentmobs";
    public static final String NAME = "Intelligent Mobs";
    public static final String VERSION = "1.0.0";

    @Mod.Instance(MODID)
    public static IntelligentMobsMod instance;

    public static Logger logger;
    
    private static int entityID = 0;
    
    @SidedProxy(clientSide = "com.yourname.intelligentmobs.proxy.ClientProxy", serverSide = "com.yourname.intelligentmobs.proxy.CommonProxy")
    public static CommonProxy proxy;

    @EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        logger = event.getModLog();
        
        registerEntity("zombie_leader", EntityZombieLeader.class);
        registerEntity("zombie_soldier", EntityZombieSoldier.class);
        registerEntity("husk_leader", EntityHuskLeader.class);
        registerEntity("husk_soldier", EntityHuskSoldier.class);
        registerEntity("skeleton_leader", EntitySkeletonLeader.class);
        registerEntity("skeleton_soldier", EntitySkeletonSoldier.class);
        registerEntity("stray_leader", EntityStrayLeader.class);
        registerEntity("stray_soldier", EntityStraySoldier.class);
        registerEntity("ghoul", EntityGhoul.class);
        EntityRegistry.registerEgg(new ResourceLocation(MODID, "ghoul"), 0x3A5C27, 0x6B0000);

        PacketHandler.register();

        ForgeChunkManager.setForcedChunkLoadingCallback(instance, (tickets, world) -> {});

        // Set registry names early so ClientProxy can use them for model registration.
        // Actual Forge registry.register() calls happen in the RegistryEvent handler below.
        ItemCrudeArmor.CHESTPLATE.setRegistryName(new ResourceLocation(MODID, "crude_chestplate"));
        com.yourname.intelligentmobs.item.ItemParrySword.CRUDE_SWORD
            .setRegistryName(new ResourceLocation(MODID, "crude_sword"))
            .setTranslationKey("crude_sword");
        BlockNavSolid.INSTANCE.setRegistryName(new ResourceLocation(MODID, "nav_solid"))
                               .setTranslationKey("nav_solid")
                               .setCreativeTab(ModCreativeTab.TAB);
        BlockNavSolidGlass.INSTANCE.setRegistryName(new ResourceLocation(MODID, "nav_solid_glass"))
                                    .setTranslationKey("nav_solid_glass")
                                    .setCreativeTab(ModCreativeTab.TAB);

        GhoulBreakableBlocks.getInstance().load();

        proxy.preInit(event);
    }

    @EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init(event);

        // Register event handlers
        MinecraftForge.EVENT_BUS.register(new SpawnEventHandler());
        MinecraftForge.EVENT_BUS.register(new com.yourname.intelligentmobs.handler.WorldEventHandler());
        MinecraftForge.EVENT_BUS.register(new com.yourname.intelligentmobs.handler.ParryHandler());
    }
    
    @EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandClan());
        event.registerServerCommand(new CommandSpawnLeader());
        event.registerServerCommand(new CommandSpawnSoldier());
        event.registerServerCommand(new CommandTask());
        event.registerServerCommand(new CommandOrder());
        event.registerServerCommand(new CommandDebug());
        event.registerServerCommand(new CommandPromoteCaptain());
        event.registerServerCommand(new CommandSoldierSettings());
        event.registerServerCommand(new CommandLeaderGuardMode());
        event.registerServerCommand(new CommandNightOrders());
        event.registerServerCommand(new CommandClanResource());
        event.registerServerCommand(new CommandDigShaft());
    }

    private void registerEntity(String name, Class entityClass) {
        ResourceLocation resourceLocation = new ResourceLocation(MODID, name);
        EntityRegistry.registerModEntity(resourceLocation, entityClass, name, entityID++, this, 80, 3, true);
    }
    
    @EventBusSubscriber(modid = MODID)
    public static class RegistrationHandler {

        @SubscribeEvent
        public static void registerBlocks(RegistryEvent.Register<Block> event) {
            event.getRegistry().registerAll(
                BlockNavSolid.INSTANCE,
                BlockNavSolidGlass.INSTANCE
            );
        }

        @SubscribeEvent
        public static void registerItems(RegistryEvent.Register<Item> event) {
            ItemCrudeArmor.CHESTPLATE.setTranslationKey("crude_chestplate").setCreativeTab(ModCreativeTab.TAB);

            // ItemBlock for BlockNavSolid — lets players hold and place it
            ItemBlock navSolidItem = new ItemBlock(BlockNavSolid.INSTANCE);
            navSolidItem.setRegistryName(BlockNavSolid.INSTANCE.getRegistryName());
            navSolidItem.setCreativeTab(ModCreativeTab.TAB);

            // ItemBlock for BlockNavSolidGlass
            ItemBlock navSolidGlassItem = new ItemBlock(BlockNavSolidGlass.INSTANCE);
            navSolidGlassItem.setRegistryName(BlockNavSolidGlass.INSTANCE.getRegistryName());
            navSolidGlassItem.setCreativeTab(ModCreativeTab.TAB);

            event.getRegistry().registerAll(
                ItemCrudeArmor.CHESTPLATE,
                com.yourname.intelligentmobs.item.ItemParrySword.CRUDE_SWORD,
                navSolidItem,
                navSolidGlassItem
            );
        }

        @SubscribeEvent
        public static void onWorldTick(TickEvent.WorldTickEvent event) {
            if (event.phase == TickEvent.Phase.END && !event.world.isRemote) {
                // Update all active orders every 20 ticks (1 second)
                if (event.world.getTotalWorldTime() % 20 == 0) {
                    CommandOrder.updateAllOrders(event.world);
                    com.yourname.intelligentmobs.order.Day0Plan.updateAll(event.world);
                    com.yourname.intelligentmobs.order.NightPlan.updateAll(event.world);
                    com.yourname.intelligentmobs.order.DayPlan.updateAllPlans(event.world);
                }

                // Auto-equip swords just before nightfall (check every 10 ticks)
                if (event.world.getTotalWorldTime() % 10 == 0 && SwordEquipmentHandler.shouldAutoEquip(event.world)) {
                    SwordEquipmentHandler.autoEquipAllClans(event.world);
                }

                // Auto-enable/disable night settings (check every 2 seconds)
                if (event.world.getTotalWorldTime() % 40 == 0) {
                    NightSettingsHandler.updateSettings(event.world);
                }

                // Shaft project: check soldier positions every 5 seconds
                if (event.world.getTotalWorldTime() % 100 == 0) {
                    ShaftProject.tickAllProjects(event.world);
                }
            }
        }
    }
}
