package com.yourname.intelligentmobs.proxy;

import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

public class CommonProxy {
    
    public void preInit(FMLPreInitializationEvent event) {
    }
    
    public void init(FMLInitializationEvent event) {
    }

    /** Called on the client thread when a PacketParryState arrives. No-op on the server. */
    public void handleParryState(boolean active) {}

    /** Called on the client thread when a PacketSetAttackTicker arrives. No-op on the server. */
    public void handleSetAttackTicker(int ticker) {}
}
