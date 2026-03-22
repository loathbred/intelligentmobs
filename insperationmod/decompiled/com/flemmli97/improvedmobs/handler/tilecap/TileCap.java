/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.nbt.NBTTagCompound
 *  net.minecraft.tileentity.TileEntity
 */
package com.flemmli97.improvedmobs.handler.tilecap;

import com.flemmli97.improvedmobs.handler.tilecap.ITileOpened;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

public class TileCap
implements ITileOpened {
    private boolean opened = false;

    @Override
    public boolean playerOpened() {
        return this.opened;
    }

    @Override
    public void setOpened(TileEntity tile) {
        this.opened = true;
        tile.func_70296_d();
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        compound.func_74757_a("HasBeenOpened", this.opened);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        this.opened = nbt.func_74767_n("HasBeenOpened");
    }
}

