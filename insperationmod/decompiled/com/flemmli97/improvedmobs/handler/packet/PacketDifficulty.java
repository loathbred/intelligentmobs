/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  io.netty.buffer.ByteBuf
 *  net.minecraft.nbt.NBTTagCompound
 *  net.minecraftforge.fml.common.network.ByteBufUtils
 *  net.minecraftforge.fml.common.network.simpleimpl.IMessage
 *  net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler
 *  net.minecraftforge.fml.common.network.simpleimpl.MessageContext
 */
package com.flemmli97.improvedmobs.handler.packet;

import com.flemmli97.improvedmobs.ImprovedMobs;
import com.flemmli97.improvedmobs.handler.DifficultyData;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

public class PacketDifficulty
implements IMessage {
    public NBTTagCompound compound;

    public PacketDifficulty() {
    }

    public PacketDifficulty(DifficultyData data) {
        this.compound = data.func_189551_b(new NBTTagCompound());
    }

    public void fromBytes(ByteBuf buf) {
        this.compound = ByteBufUtils.readTag((ByteBuf)buf);
    }

    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeTag((ByteBuf)buf, (NBTTagCompound)this.compound);
    }

    public static class Handler
    implements IMessageHandler<PacketDifficulty, IMessage> {
        public IMessage onMessage(PacketDifficulty msg, MessageContext ctx) {
            ImprovedMobs.proxy.getListener(ctx).func_152344_a(() -> DifficultyData.get(ImprovedMobs.proxy.getPlayerEntity((MessageContext)ctx).field_70170_p).func_76184_a(msg.compound));
            return null;
        }
    }
}

