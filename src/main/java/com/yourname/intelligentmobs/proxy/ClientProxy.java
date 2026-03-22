package com.yourname.intelligentmobs.proxy;

import com.yourname.intelligentmobs.block.BlockNavSolid;
import com.yourname.intelligentmobs.block.BlockNavSolidGlass;
import com.yourname.intelligentmobs.client.BattleMapOverlay;
import com.yourname.intelligentmobs.client.DebugHudOverlay;
import com.yourname.intelligentmobs.client.ParryClientState;
import com.yourname.intelligentmobs.entity.*;
import com.yourname.intelligentmobs.handler.ParryClientHandler;
import com.yourname.intelligentmobs.item.ItemCrudeArmor;
import com.yourname.intelligentmobs.item.ItemParrySword;
import com.yourname.intelligentmobs.render.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

public class ClientProxy extends CommonProxy {

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        super.preInit(event);

        // Register entity renderers
        RenderingRegistry.registerEntityRenderingHandler(EntityZombieLeader.class, RenderZombieLeader::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityZombieSoldier.class, RenderZombieSoldier::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityHuskLeader.class, RenderHuskLeader::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityHuskSoldier.class, RenderHuskSoldier::new);
        RenderingRegistry.registerEntityRenderingHandler(EntitySkeletonLeader.class, RenderSkeletonLeader::new);
        RenderingRegistry.registerEntityRenderingHandler(EntitySkeletonSoldier.class, RenderSkeletonSoldier::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityStrayLeader.class, RenderStrayLeader::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityStraySoldier.class, RenderStraySoldier::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityGhoul.class, RenderGhoul::new);

        // Register the parrying property so the model JSON predicate can switch textures
        ItemParrySword.CRUDE_SWORD.addPropertyOverride(
            new ResourceLocation("intelligentmobs", "parrying"),
            (stack, world, entity) ->
                ParryClientState.isParryActive && entity != null
                    && entity == Minecraft.getMinecraft().player ? 1.0f : 0.0f);

        // Model registration happens in onModelRegistry (fires after item registry is locked)
        MinecraftForge.EVENT_BUS.register(ClientProxy.class);

        // Register F8 key binding for the AI debug overlay
        DebugHudOverlay.registerKeyBinding();
    }

    @SubscribeEvent
    public static void onModelRegistry(ModelRegistryEvent event) {
        ModelLoader.setCustomModelResourceLocation(ItemCrudeArmor.CHESTPLATE, 0,
            new ModelResourceLocation("intelligentmobs:crude_chestplate", "inventory"));
        ModelLoader.setCustomModelResourceLocation(ItemParrySword.CRUDE_SWORD, 0,
            new ModelResourceLocation("intelligentmobs:crude_sword", "inventory"));
        ModelLoader.setCustomModelResourceLocation(
            Item.getItemFromBlock(BlockNavSolid.INSTANCE), 0,
            new ModelResourceLocation(BlockNavSolid.INSTANCE.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(
            Item.getItemFromBlock(BlockNavSolidGlass.INSTANCE), 0,
            new ModelResourceLocation(BlockNavSolidGlass.INSTANCE.getRegistryName(), "inventory"));
    }

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);

        MinecraftForge.EVENT_BUS.register(new DebugHudOverlay());
        MinecraftForge.EVENT_BUS.register(new BattleMapOverlay());
        MinecraftForge.EVENT_BUS.register(new ParryClientHandler());
    }

    /** Schedules the parry state update onto the main client thread. */
    @Override
    public void handleParryState(boolean active) {
        Minecraft.getMinecraft().addScheduledTask(() -> ParryClientState.isParryActive = active);
    }

    /** Overrides the main-hand swing with an offhand swing for the local player. */
    @Override
    public void handleSetAttackTicker(int ticker) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(() -> {
            EntityPlayerSP player = mc.player;
            if (player == null) return;
            // swingProgressInt < 0 bypasses the isSwingInProgress guard in swingArm(),
            // replacing whatever arm is currently mid-swing with the offhand.
            player.swingProgressInt = -1;
            player.swingArm(EnumHand.OFF_HAND);
        });
    }
}
