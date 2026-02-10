package com.yourname.intelligentmobs.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

public class BaseSourceBlock extends Block {
    
    public BaseSourceBlock() {
        super(Material.ROCK);
        this.setRegistryName("base_source_block");
        this.setHardness(50.0F);
        this.setResistance(2000.0F);
        this.setLightLevel(0.5F);
    }
}
