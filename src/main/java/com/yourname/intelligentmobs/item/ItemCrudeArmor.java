package com.yourname.intelligentmobs.item;

import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.EnumHelper;

/**
 * Crude armour - same protection as leather but half the durability.
 * Texture domain "intelligentmobs:crude" → textures/models/armor/crude_layer_1/2.png
 */
public class ItemCrudeArmor extends ItemArmor {

    public static final ArmorMaterial CRUDE_MATERIAL = EnumHelper.addArmorMaterial(
        "CRUDE",
        "intelligentmobs:crude",
        5,                                  // maxDamageFactor (durability overridden per-piece)
        new int[]{1, 6, 2, 1},             // protection per slot: HEAD, CHEST, LEGS, FEET
        15,                                 // enchantability (same as leather)
        SoundEvents.ITEM_ARMOR_EQUIP_LEATHER,
        0.0F                                // toughness
    );

    public static final ItemCrudeArmor CHESTPLATE = new ItemCrudeArmor(EntityEquipmentSlot.CHEST);

    private ItemCrudeArmor(EntityEquipmentSlot slot) {
        super(CRUDE_MATERIAL, 0, slot);
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return 60;
    }
}
