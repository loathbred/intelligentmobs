/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.nbt.NBTBase
 *  net.minecraft.nbt.NBTTagCompound
 *  net.minecraft.util.EnumFacing
 *  net.minecraftforge.common.capabilities.Capability
 *  net.minecraftforge.common.capabilities.Capability$IStorage
 */
package com.flemmli97.improvedmobs.handler.tilecap;

import com.flemmli97.improvedmobs.handler.tilecap.ITileOpened;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;

public class TileCapNetwork
implements Capability.IStorage<ITileOpened> {
    public NBTBase writeNBT(Capability<ITileOpened> capability, ITileOpened instance, EnumFacing side) {
        NBTTagCompound compound = new NBTTagCompound();
        instance.writeToNBT(compound);
        return compound;
    }

    public void readNBT(Capability<ITileOpened> capability, ITileOpened instance, EnumFacing side, NBTBase nbt) {
        instance.readFromNBT((NBTTagCompound)nbt);
    }
}

