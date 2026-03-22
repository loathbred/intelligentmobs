/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.nbt.NBTTagCompound
 *  net.minecraft.tileentity.TileEntity
 */
package com.flemmli97.improvedmobs.handler.tilecap;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

public interface ITileOpened {
    public boolean playerOpened();

    public void setOpened(TileEntity var1);

    public void writeToNBT(NBTTagCompound var1);

    public void readFromNBT(NBTTagCompound var1);
}

