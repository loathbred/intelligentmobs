package com.yourname.intelligentmobs.network;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Tells the client to set its local attackStrengthTicker to a specific value. */
public class PacketSetAttackTicker implements IMessage {

    int ticker;

    public PacketSetAttackTicker() {}

    public PacketSetAttackTicker(int ticker) {
        this.ticker = ticker;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        ticker = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(ticker);
    }

    public static class Handler implements IMessageHandler<PacketSetAttackTicker, IMessage> {
        @Override
        public IMessage onMessage(PacketSetAttackTicker msg, MessageContext ctx) {
            IntelligentMobsMod.proxy.handleSetAttackTicker(msg.ticker);
            return null;
        }
    }
}
