package com.yourname.intelligentmobs.network;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

public class PacketParryState implements IMessage {

    boolean active;

    public PacketParryState() {}

    public PacketParryState(boolean active) {
        this.active = active;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        active = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(active);
    }

    /** Runs on the client thread — delegates to the proxy to avoid client-only imports here. */
    public static class Handler implements IMessageHandler<PacketParryState, IMessage> {
        @Override
        public IMessage onMessage(PacketParryState msg, MessageContext ctx) {
            IntelligentMobsMod.proxy.handleParryState(msg.active);
            return null;
        }
    }
}
