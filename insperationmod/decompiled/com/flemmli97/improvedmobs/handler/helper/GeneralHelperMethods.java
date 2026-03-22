/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.flemmli97.tenshilib.common.javahelper.MathUtils
 *  net.minecraft.block.material.Material
 *  net.minecraft.block.state.IBlockState
 *  net.minecraft.enchantment.EnchantmentHelper
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityList
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.entity.SharedMonsterAttributes
 *  net.minecraft.entity.ai.attributes.IAttribute
 *  net.minecraft.entity.ai.attributes.IAttributeInstance
 *  net.minecraft.init.Enchantments
 *  net.minecraft.inventory.EntityEquipmentSlot
 *  net.minecraft.inventory.EntityEquipmentSlot$Type
 *  net.minecraft.item.ItemStack
 *  net.minecraft.potion.Potion
 *  net.minecraft.util.ResourceLocation
 *  net.minecraft.util.math.BlockPos
 *  net.minecraft.world.World
 */
package com.flemmli97.improvedmobs.handler.helper;

import com.flemmli97.improvedmobs.entity.EntityGuardianBoat;
import com.flemmli97.improvedmobs.handler.DifficultyData;
import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import com.flemmli97.improvedmobs.handler.config.EquipmentList;
import com.flemmli97.tenshilib.common.javahelper.MathUtils;
import java.util.Random;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.init.Enchantments;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class GeneralHelperMethods {
    public static boolean isMobInList(EntityLiving living, String[] list, boolean reverse) {
        if (living instanceof EntityGuardianBoat) {
            return !reverse;
        }
        if (reverse) {
            return !GeneralHelperMethods.isMobInList(living, list, false);
        }
        for (String s : list) {
            ResourceLocation res = EntityList.func_191301_a((Entity)living);
            if (s.startsWith("@")) {
                return res != null && res.func_110624_b().equals(s.substring(1));
            }
            if (res == null || !res.toString().equals(s)) continue;
            return true;
        }
        return false;
    }

    public static boolean canHarvest(IBlockState block, ItemStack item) {
        return item != null && item.func_77973_b().canHarvestBlock(block, item) || block.func_185904_a().func_76229_l();
    }

    public static void equipArmor(EntityLiving living) {
        if (ConfigHandler.baseEquipChance != 0.0f) {
            float time = DifficultyData.getDifficulty(living.field_70170_p, living) * ConfigHandler.diffEquipAdd * 0.01f;
            if (living.func_70681_au().nextFloat() < ConfigHandler.baseEquipChance + time) {
                for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
                    ItemStack equip;
                    boolean shouldAdd;
                    if (slot.func_188453_a() == EntityEquipmentSlot.Type.HAND) continue;
                    boolean bl = shouldAdd = slot == EntityEquipmentSlot.HEAD || ConfigHandler.baseEquipChanceAdd != 0.0f && living.func_70681_au().nextFloat() < ConfigHandler.baseEquipChanceAdd + time;
                    if (!shouldAdd || !living.func_184582_a(slot).func_190926_b() || (equip = EquipmentList.getEquip(living, slot)).func_190926_b()) continue;
                    if (!ConfigHandler.shouldDropEquip) {
                        equip.func_77966_a(Enchantments.field_190940_C, 1);
                    }
                    living.func_184201_a(slot, equip);
                }
            }
        }
    }

    public static void equipHeld(EntityLiving living) {
        ItemStack stack;
        float add = DifficultyData.getDifficulty(living.field_70170_p, living) * ConfigHandler.diffWeaponChance * 0.01f;
        if (ConfigHandler.baseWeaponChance != 0.0f && living.func_70681_au().nextFloat() < ConfigHandler.baseWeaponChance + add && living.func_184614_ca().func_190926_b()) {
            stack = EquipmentList.getEquip(living, EntityEquipmentSlot.MAINHAND);
            if (!ConfigHandler.shouldDropEquip) {
                stack.func_77966_a(Enchantments.field_190940_C, 1);
            }
            living.func_184201_a(EntityEquipmentSlot.MAINHAND, stack);
        }
        add = DifficultyData.getDifficulty(living.field_70170_p, living) * ConfigHandler.diffItemChanceAdd * 0.01f;
        if (ConfigHandler.baseItemChance != 0.0f && living.func_70681_au().nextFloat() < ConfigHandler.baseItemChance + add && living.func_184592_cb().func_190926_b()) {
            stack = EquipmentList.getEquip(living, EntityEquipmentSlot.OFFHAND);
            if (!ConfigHandler.shouldDropEquip) {
                stack.func_77966_a(Enchantments.field_190940_C, 1);
            }
            living.func_184201_a(EntityEquipmentSlot.OFFHAND, stack);
        }
    }

    public static void enchantGear(EntityLiving living) {
        for (EntityEquipmentSlot entityequipmentslot : EntityEquipmentSlot.values()) {
            ItemStack itemstack = living.func_184582_a(entityequipmentslot);
            if (itemstack.func_190926_b() || !(living.func_70681_au().nextFloat() < ConfigHandler.baseEnchantChance + DifficultyData.getDifficulty(living.field_70170_p, living) * ConfigHandler.diffEnchantAdd * 0.01f)) continue;
            EnchantmentHelper.func_77504_a((Random)living.func_70681_au(), (ItemStack)itemstack, (int)(5 + living.func_70681_au().nextInt(25)), (boolean)true);
        }
    }

    public static float getBreakSpeed(EntityLiving entityLiving, ItemStack stack, IBlockState state) {
        int i;
        float f;
        float f2 = f = stack == null ? 1.0f : stack.func_77973_b().func_150893_a(stack, state);
        if (f > 1.0f && (i = EnchantmentHelper.func_185293_e((EntityLivingBase)entityLiving)) > 0 && stack != null) {
            float f1 = i * i + 1;
            boolean canHarvest = stack.func_150998_b(state);
            f = !canHarvest && f <= 1.0f ? (f += f1 * 0.08f) : (f += f1);
        }
        if (entityLiving.func_70644_a(Potion.func_180142_b((String)"minecraft:haste"))) {
            f *= 1.0f + (float)(entityLiving.func_70660_b(Potion.func_180142_b((String)"minecraft:haste")).func_76458_c() + 1) * 0.2f;
        }
        if (entityLiving.func_70644_a(Potion.func_180142_b((String)"minecraft:mining_fatigue"))) {
            f *= 1.0f - (float)(entityLiving.func_70660_b(Potion.func_180142_b((String)"minecraft:mining_fatigue")).func_76458_c() + 1) * 0.2f;
        }
        if (entityLiving.func_70055_a(Material.field_151586_h) && !EnchantmentHelper.func_185287_i((EntityLivingBase)entityLiving)) {
            f /= 5.0f;
        }
        if (!entityLiving.field_70122_E) {
            f /= 5.0f;
        }
        return f < 0.0f ? 0.0f : f;
    }

    public static float getBlockStrength(EntityLiving entityLiving, IBlockState state, World world, BlockPos pos) {
        float hardness = world.func_180495_p(pos).func_185887_b(world, pos);
        if (hardness < 0.0f) {
            return 0.0f;
        }
        ItemStack main = entityLiving.func_184614_ca();
        ItemStack off = entityLiving.func_184592_cb();
        if (GeneralHelperMethods.canHarvest(state, main)) {
            return GeneralHelperMethods.getBreakSpeed(entityLiving, main, state) / hardness / 30.0f;
        }
        if (GeneralHelperMethods.canHarvest(state, off)) {
            return GeneralHelperMethods.getBreakSpeed(entityLiving, off, state) / hardness / 30.0f;
        }
        return GeneralHelperMethods.getBreakSpeed(entityLiving, main, state) / hardness / 100.0f;
    }

    public static void modifyAttr(EntityLiving living, IAttribute att, double value, double max, boolean multiply) {
        IAttributeInstance inst = living.func_110140_aT().func_111151_a(att);
        if (inst == null) {
            return;
        }
        double oldValue = inst.func_111125_b();
        value *= (double)DifficultyData.getDifficulty(living.field_70170_p, living);
        if (multiply) {
            value = Math.min(value, max - 1.0);
            value = oldValue * (1.0 + value);
            if (att == SharedMonsterAttributes.field_111267_a) {
                value = ConfigHandler.roundHP > 0.0f ? MathUtils.roundTo((double)value, (double)ConfigHandler.roundHP) : value;
            }
        } else {
            value = Math.min(value, max);
            value = oldValue + value;
        }
        inst.func_111128_a(value);
    }
}

