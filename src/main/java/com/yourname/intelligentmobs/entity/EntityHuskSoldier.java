package com.yourname.intelligentmobs.entity;

import net.minecraft.world.World;

public class EntityHuskSoldier extends EntitySoldierBase {

    public EntityHuskSoldier(World worldIn) {
        super(worldIn);
        this.setSize(0.6F, 1.95F);
    }

    @Override
    protected String getRace() {
        return "husk";
    }

    @Override
    protected boolean isValidLightLevel() {
        return true;
    }

    @Override
    public boolean getCanSpawnHere() {
        return this.world.getDifficulty() != net.minecraft.world.EnumDifficulty.PEACEFUL;
    }
}
