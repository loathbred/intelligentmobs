/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.command.ICommand
 *  net.minecraft.world.GameRules$ValueType
 *  net.minecraftforge.fml.common.Mod
 *  net.minecraftforge.fml.common.Mod$EventHandler
 *  net.minecraftforge.fml.common.Mod$Instance
 *  net.minecraftforge.fml.common.SidedProxy
 *  net.minecraftforge.fml.common.event.FMLInitializationEvent
 *  net.minecraftforge.fml.common.event.FMLPostInitializationEvent
 *  net.minecraftforge.fml.common.event.FMLPreInitializationEvent
 *  net.minecraftforge.fml.common.event.FMLServerStartingEvent
 *  org.apache.logging.log4j.LogManager
 *  org.apache.logging.log4j.Logger
 */
package com.flemmli97.improvedmobs;

import com.flemmli97.improvedmobs.CommonProxy;
import com.flemmli97.improvedmobs.handler.CommandIMDifficulty;
import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import net.minecraft.command.ICommand;
import net.minecraft.world.GameRules;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(modid="improvedmobs", name="Improved Mobs", version="1.6.10", guiFactory="com.flemmli97.improvedmobs.GuiFactory", dependencies="required:tenshilib@[1.2.3,);", acceptedMinecraftVersions="[1.12.2]")
public class ImprovedMobs {
    public static final String MODID = "improvedmobs";
    public static final String MODNAME = "Improved Mobs";
    public static final String VERSION = "1.6.10";
    public static final Logger logger = LogManager.getLogger((String)"improvedmobs");
    @Mod.Instance
    public static ImprovedMobs instance = new ImprovedMobs();
    @SidedProxy(clientSide="com.flemmli97.improvedmobs.ClientProxy", serverSide="com.flemmli97.improvedmobs.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent e) {
        proxy.preInit(e);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        proxy.init(e);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent e) {
        proxy.postInit(e);
    }

    @Mod.EventHandler
    public void serverLoad(FMLServerStartingEvent event) {
        if (ConfigHandler.enableDifficultyScaling) {
            event.registerServerCommand((ICommand)new CommandIMDifficulty());
        }
        if (!event.getServer().func_71218_a(0).func_82736_K().func_82765_e("doIMDifficulty")) {
            event.getServer().func_71218_a(0).func_82736_K().func_180262_a("doIMDifficulty", "true", GameRules.ValueType.BOOLEAN_VALUE);
        }
    }
}

