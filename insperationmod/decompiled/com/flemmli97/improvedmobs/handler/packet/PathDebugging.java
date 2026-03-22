/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  io.netty.buffer.ByteBuf
 *  net.minecraft.entity.player.EntityPlayer
 *  net.minecraft.nbt.NBTTagCompound
 *  net.minecraft.util.EnumParticleTypes
 *  net.minecraftforge.fml.common.network.ByteBufUtils
 *  net.minecraftforge.fml.common.network.simpleimpl.IMessage
 *  net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler
 *  net.minecraftforge.fml.common.network.simpleimpl.MessageContext
 */
package com.flemmli97.improvedmobs.handler.packet;

import com.flemmli97.improvedmobs.ImprovedMobs;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumParticleTypes;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

public class PathDebugging
implements IMessage {
    public int x;
    public int y;
    public int z;
    public int id;

    public PathDebugging() {
    }

    public PathDebugging(int particleId, int x, int y, int z) {
        this.id = particleId;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public void fromBytes(ByteBuf buf) {
        NBTTagCompound compound = ByteBufUtils.readTag((ByteBuf)buf);
        this.x = compound.func_74759_k("pos")[0];
        this.y = compound.func_74759_k("pos")[1];
        this.z = compound.func_74759_k("pos")[2];
        this.id = compound.func_74759_k("pos")[3];
    }

    public void toBytes(ByteBuf buf) {
        NBTTagCompound compound = new NBTTagCompound();
        compound.func_74783_a("pos", new int[]{this.x, this.y, this.z, this.id});
        ByteBufUtils.writeTag((ByteBuf)buf, (NBTTagCompound)compound);
    }

    public static class Handler
    implements IMessageHandler<PathDebugging, IMessage> {
        public IMessage onMessage(PathDebugging msg, MessageContext ctx) {
            EntityPlayer player = ImprovedMobs.proxy.getPlayerEntity(ctx);
            if (player != null) {
                player.field_70170_p.func_175682_a(EnumParticleTypes.func_179342_a((int)msg.id), true, (double)msg.x + 0.5, (double)msg.y + 0.2, (double)msg.z + 0.5, 0.0, 0.0, 0.0, new int[0]);
            }
            return null;
        }
    }
}

