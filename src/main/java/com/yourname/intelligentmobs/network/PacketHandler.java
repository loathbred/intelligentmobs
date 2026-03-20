package com.yourname.intelligentmobs.network;

import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

public class PacketHandler {

    public static final SimpleNetworkWrapper NETWORK =
        NetworkRegistry.INSTANCE.newSimpleChannel("intelligentmobs");

    public static void register() {
        NETWORK.registerMessage(PacketParryState.Handler.class, PacketParryState.class, 0, Side.CLIENT);
        NETWORK.registerMessage(PacketSetAttackTicker.Handler.class, PacketSetAttackTicker.class, 1, Side.CLIENT);
    }
}
