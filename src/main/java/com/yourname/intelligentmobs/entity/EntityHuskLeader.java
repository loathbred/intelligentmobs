package com.yourname.intelligentmobs.entity;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class EntityHuskLeader extends EntityLeaderBase {

    public EntityHuskLeader(World worldIn) {
        super(worldIn);
        this.setSize(0.6F, 1.95F);
    }

    @Override
    protected String getRace() {
        return "husk";
    }

    @Override
    protected ItemStack getLeaderHelmet() {
        ItemStack helmet = new ItemStack(Items.GOLDEN_HELMET);
        if (!helmet.hasTagCompound()) {
            helmet.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        }
        helmet.getTagCompound().setString("LeaderType", "husk");
        return helmet;
    }

    protected boolean isValidLightLevel() {
        return true;
    }

    public boolean getCanSpawnHere() {
        return this.world.getDifficulty() != net.minecraft.world.EnumDifficulty.PEACEFUL;
    }
}
