package com.yourname.intelligentmobs.proxy;

import com.yourname.intelligentmobs.entity.*;
import com.yourname.intelligentmobs.render.*;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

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
    }

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
    }
}
