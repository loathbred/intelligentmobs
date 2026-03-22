/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.flemmli97.tenshilib.common.config.ConfigUtils$LoadState
 *  net.minecraft.entity.player.EntityPlayer
 *  net.minecraft.util.IThreadListener
 *  net.minecraft.world.WorldServer
 *  net.minecraftforge.common.MinecraftForge
 *  net.minecraftforge.common.capabilities.Capability$IStorage
 *  net.minecraftforge.common.capabilities.CapabilityManager
 *  net.minecraftforge.fml.common.Loader
 *  net.minecraftforge.fml.common.event.FMLInitializationEvent
 *  net.minecraftforge.fml.common.event.FMLPostInitializationEvent
 *  net.minecraftforge.fml.common.event.FMLPreInitializationEvent
 *  net.minecraftforge.fml.common.network.simpleimpl.MessageContext
 */
package com.flemmli97.improvedmobs;

import com.flemmli97.improvedmobs.entity.InitEntities;
import com.flemmli97.improvedmobs.handler.DifficultyHandler;
import com.flemmli97.improvedmobs.handler.EventHandlerAI;
import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import com.flemmli97.improvedmobs.handler.packet.PacketHandler;
import com.flemmli97.improvedmobs.handler.tilecap.ITileOpened;
import com.flemmli97.improvedmobs.handler.tilecap.TileCap;
import com.flemmli97.improvedmobs.handler.tilecap.TileCapNetwork;
import com.flemmli97.tenshilib.common.config.ConfigUtils;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.IThreadListener;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

public class CommonProxy {
    public void preInit(FMLPreInitializationEvent e) {
        ConfigHandler.load(ConfigUtils.LoadState.PREINIT);
        InitEntities.initEntities();
        PacketHandler.registerPackets();
    }

    public void init(FMLInitializationEvent e) {
        CapabilityManager.INSTANCE.register(ITileOpened.class, (Capability.IStorage)new TileCapNetwork(), TileCap::new);
        MinecraftForge.EVENT_BUS.register((Object)new EventHandlerAI());
        ConfigHandler.useScalingHealthMod = ConfigHandler.useScalingHealthMod && Loader.isModLoaded((String)"scalinghealth");
        ConfigHandler.useTGunsMod = ConfigHandler.useTGunsMod && Loader.isModLoaded((String)"techguns");
        ConfigHandler.useReforgedMod = ConfigHandler.useReforgedMod && Loader.isModLoaded((String)"reforged");
        boolean bl = ConfigHandler.useCoroUtil = ConfigHandler.useCoroUtil && Loader.isModLoaded((String)"coroutil");
        if (ConfigHandler.enableDifficultyScaling && !ConfigHandler.useScalingHealthMod) {
            MinecraftForge.EVENT_BUS.register((Object)new DifficultyHandler());
        }
    }

    public void postInit(FMLPostInitializationEvent e) {
        ConfigHandler.load(ConfigUtils.LoadState.POSTINIT);
    }

    public IThreadListener getListener(MessageContext ctx) {
        return (WorldServer)ctx.getServerHandler().field_147369_b.field_70170_p;
    }

    public EntityPlayer getPlayerEntity(MessageContext ctx) {
        return ctx.getServerHandler().field_147369_b;
    }
}

