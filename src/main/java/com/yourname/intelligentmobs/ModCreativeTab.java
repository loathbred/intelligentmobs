package com.yourname.intelligentmobs;

import com.yourname.intelligentmobs.item.ItemCrudeArmor;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;

public class ModCreativeTab extends CreativeTabs {

    public static final ModCreativeTab TAB = new ModCreativeTab();

    private ModCreativeTab() {
        super("intelligentmobs");
    }

    @Override
    public ItemStack createIcon() {
        return new ItemStack(ItemCrudeArmor.CHESTPLATE);
    }
}
