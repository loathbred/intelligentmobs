/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.nbt.NBTBase
 *  net.minecraft.util.EnumFacing
 *  net.minecraftforge.common.capabilities.Capability
 *  net.minecraftforge.common.capabilities.CapabilityInject
 *  net.minecraftforge.common.capabilities.ICapabilitySerializable
 */
package com.flemmli97.improvedmobs.handler.tilecap;

import com.flemmli97.improvedmobs.handler.tilecap.ITileOpened;
import net.minecraft.nbt.NBTBase;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;

public class TileCapProvider
implements ICapabilitySerializable<NBTBase> {
    @CapabilityInject(value=ITileOpened.class)
    public static final Capability<ITileOpened> OpenedCap = null;
    private ITileOpened instance = (ITileOpened)OpenedCap.getDefaultInstance();

    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        return capability == OpenedCap;
    }

    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        if (capability == OpenedCap) {
            return (T)OpenedCap.cast((Object)this.instance);
        }
        return null;
    }

    public NBTBase serializeNBT() {
        return OpenedCap.getStorage().writeNBT(OpenedCap, (Object)this.instance, null);
    }

    public void deserializeNBT(NBTBase nbt) {
        OpenedCap.getStorage().readNBT(OpenedCap, (Object)this.instance, null, nbt);
    }
}

