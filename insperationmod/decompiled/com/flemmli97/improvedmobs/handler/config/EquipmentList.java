/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.flemmli97.tenshilib.api.config.ExtendedItemStackWrapper
 *  com.flemmli97.tenshilib.common.item.ItemUtil
 *  com.flemmli97.tenshilib.common.javahelper.ReflectionUtils
 *  com.google.common.collect.Lists
 *  com.google.common.collect.Maps
 *  com.google.gson.Gson
 *  com.google.gson.GsonBuilder
 *  com.google.gson.JsonElement
 *  com.google.gson.JsonObject
 *  com.google.gson.stream.JsonWriter
 *  net.minecraft.block.Block
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.init.Blocks
 *  net.minecraft.init.Items
 *  net.minecraft.inventory.EntityEquipmentSlot
 *  net.minecraft.item.Item
 *  net.minecraft.item.ItemArmor
 *  net.minecraft.item.ItemArmor$ArmorMaterial
 *  net.minecraft.item.ItemAxe
 *  net.minecraft.item.ItemBow
 *  net.minecraft.item.ItemPotion
 *  net.minecraft.item.ItemShield
 *  net.minecraft.item.ItemStack
 *  net.minecraft.item.ItemSword
 *  net.minecraft.item.ItemTool
 *  net.minecraft.nbt.JsonToNBT
 *  net.minecraft.nbt.NBTException
 *  net.minecraft.nbt.NBTTagCompound
 *  net.minecraft.util.ResourceLocation
 *  net.minecraft.util.WeightedRandom
 *  net.minecraft.util.WeightedRandom$Item
 *  net.minecraftforge.fml.common.registry.ForgeRegistries
 *  org.silvercatcher.reforged.items.weapons.ItemBlowGun
 *  org.silvercatcher.reforged.items.weapons.ItemBlunderbuss
 *  org.silvercatcher.reforged.items.weapons.ItemCrossbow
 *  org.silvercatcher.reforged.items.weapons.ItemJavelin
 *  techguns.items.guns.GenericGun
 */
package com.flemmli97.improvedmobs.handler.config;

import com.flemmli97.improvedmobs.ImprovedMobs;
import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import com.flemmli97.improvedmobs.handler.helper.AIUseHelper;
import com.flemmli97.tenshilib.api.config.ExtendedItemStackWrapper;
import com.flemmli97.tenshilib.common.item.ItemUtil;
import com.flemmli97.tenshilib.common.javahelper.ReflectionUtils;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityLiving;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemShield;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.WeightedRandom;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.silvercatcher.reforged.items.weapons.ItemBlowGun;
import org.silvercatcher.reforged.items.weapons.ItemBlunderbuss;
import org.silvercatcher.reforged.items.weapons.ItemCrossbow;
import org.silvercatcher.reforged.items.weapons.ItemJavelin;
import techguns.items.guns.GenericGun;

public class EquipmentList {
    private static final Map<EntityEquipmentSlot, WeightedItemstackList> equips = Maps.newHashMap();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static Field techGunDmg;
    private static Field techgunAIAttackTime;
    private static Field techgunAIBurstCount;
    private static Field techgunAIburstAttackTime;
    private static final List<String> defaultZeroWeight;

    public static ItemStack getEquip(EntityLiving e, EntityEquipmentSlot slot) {
        WeightedItemstackList eq = equips.get(slot);
        if (eq == null || eq.list.isEmpty() || eq.totalWeight == 0) {
            return ItemStack.field_190927_a;
        }
        int totalWeight = eq.totalWeight;
        return ((WeightedItemstack)WeightedRandom.func_76273_a((Random)e.field_70170_p.field_73012_v, (List)eq.list, (int)totalWeight)).getItem();
    }

    public static void initEquip(File confFolder) throws InvalidItemNameException {
        try {
            ForgeRegistries.ITEMS.forEach(item -> {
                AIUseHelper.ItemAI ai;
                if (ConfigHandler.useTGunsMod && item instanceof GenericGun) {
                    equips.compute(EntityEquipmentSlot.MAINHAND, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))})) : l.add(new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))));
                }
                if (ConfigHandler.useReforgedMod && (item instanceof ItemBlowGun || item instanceof ItemJavelin)) {
                    equips.compute(EntityEquipmentSlot.MAINHAND, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))})) : l.add(new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))));
                }
                if (item instanceof ItemBow) {
                    equips.compute(EntityEquipmentSlot.MAINHAND, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))})) : l.add(new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))));
                }
                if ((ai = AIUseHelper.getAI(item)) != null) {
                    switch (ai.prefHand()) {
                        case BOTH: {
                            if (ai.type() == AIUseHelper.ItemType.NONSTRAFINGITEM) {
                                WeightedItemstack val = new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item));
                                if (equips.get(EntityEquipmentSlot.MAINHAND).list.contains(val)) break;
                                equips.compute(EntityEquipmentSlot.OFFHAND, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{val})) : l.add(val));
                                break;
                            }
                            if (item == Items.field_185155_bH) {
                                String potionItem = item.getRegistryName().toString() + "{Potion:\"minecraft:harming\"}";
                                equips.compute(EntityEquipmentSlot.MAINHAND, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack(potionItem, EquipmentList.getDefaultWeight(item), Lists.newArrayList())})) : l.add(new WeightedItemstack(potionItem, EquipmentList.getDefaultWeight(item), Lists.newArrayList())));
                                break;
                            }
                            equips.compute(EntityEquipmentSlot.MAINHAND, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))})) : l.add(new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))));
                            break;
                        }
                        case MAIN: {
                            equips.compute(EntityEquipmentSlot.MAINHAND, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))})) : l.add(new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))));
                            break;
                        }
                        case OFF: {
                            equips.compute(EntityEquipmentSlot.OFFHAND, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))})) : l.add(new WeightedItemstack((Item)item, EquipmentList.getDefaultWeight(item))));
                        }
                    }
                }
            });
            for (Item item2 : ItemUtil.getList((EntityEquipmentSlot)EntityEquipmentSlot.FEET)) {
                equips.compute(EntityEquipmentSlot.FEET, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack(item2, EquipmentList.getDefaultWeight(item2))})) : l.add(new WeightedItemstack(item2, EquipmentList.getDefaultWeight(item2))));
            }
            for (Item item2 : ItemUtil.getList((EntityEquipmentSlot)EntityEquipmentSlot.CHEST)) {
                equips.compute(EntityEquipmentSlot.CHEST, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack(item2, EquipmentList.getDefaultWeight(item2))})) : l.add(new WeightedItemstack(item2, EquipmentList.getDefaultWeight(item2))));
            }
            for (Item item2 : ItemUtil.getList((EntityEquipmentSlot)EntityEquipmentSlot.HEAD)) {
                equips.compute(EntityEquipmentSlot.HEAD, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack(item2, EquipmentList.getDefaultWeight(item2))})) : l.add(new WeightedItemstack(item2, EquipmentList.getDefaultWeight(item2))));
            }
            for (Item item2 : ItemUtil.getList((EntityEquipmentSlot)EntityEquipmentSlot.LEGS)) {
                equips.compute(EntityEquipmentSlot.LEGS, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack(item2, EquipmentList.getDefaultWeight(item2))})) : l.add(new WeightedItemstack(item2, EquipmentList.getDefaultWeight(item2))));
            }
            for (Item item2 : ItemUtil.getList((EntityEquipmentSlot)EntityEquipmentSlot.MAINHAND)) {
                if (EquipmentList.defaultBlackLists(item2)) continue;
                equips.compute(EntityEquipmentSlot.MAINHAND, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack(item2, EquipmentList.getDefaultWeight(item2))})) : l.add(new WeightedItemstack(item2, EquipmentList.getDefaultWeight(item2))));
            }
            if (ConfigHandler.useReforgedMod) {
                AIUseHelper.initReforgedStuff();
            }
            File conf = new File(confFolder, "equipment.json");
            JsonObject confObj = new JsonObject();
            if (!conf.exists()) {
                conf.createNewFile();
            } else {
                equips.clear();
                FileReader reader = new FileReader(conf);
                confObj = (JsonObject)GSON.fromJson((Reader)reader, JsonObject.class);
                if (confObj == null) {
                    confObj = new JsonObject();
                }
                reader.close();
                ArrayList errors = Lists.newArrayList();
                for (EntityEquipmentSlot key : EntityEquipmentSlot.values()) {
                    if (!confObj.has(key.toString())) continue;
                    JsonObject obj = (JsonObject)confObj.get(key.toString());
                    if (!obj.entrySet().isEmpty()) {
                        obj.entrySet().forEach(ent -> {
                            int weight = ((JsonElement)ent.getValue()).getAsInt();
                            equips.compute(key, (s, l) -> l == null ? new WeightedItemstackList(Lists.newArrayList((Object[])new WeightedItemstack[]{new WeightedItemstack((String)ent.getKey(), weight, errors)})) : l.add(new WeightedItemstack((String)ent.getKey(), weight, errors)));
                        });
                        continue;
                    }
                    equips.put(key, new WeightedItemstackList(Lists.newArrayList()));
                }
                if (!errors.isEmpty()) {
                    throw new InvalidItemNameException("Invalid item names for following values: " + errors);
                }
            }
            for (EntityEquipmentSlot key : EntityEquipmentSlot.values()) {
                JsonObject eq = confObj.has(key.toString()) ? (JsonObject)confObj.get(key.toString()) : new JsonObject();
                equips.get(key).list.forEach(w -> eq.addProperty(w.configString, (Number)w.field_76292_a));
                JsonObject sorted = new JsonObject();
                ArrayList member = Lists.newArrayList();
                eq.entrySet().forEach(ent -> member.add(ent.getKey()));
                Collections.sort(member);
                member.forEach(s -> sorted.addProperty(s, (Number)eq.get(s).getAsInt()));
                confObj.add(key.toString(), (JsonElement)sorted);
                equips.get(key).finishList();
            }
            conf.delete();
            conf.createNewFile();
            JsonWriter wr = GSON.newJsonWriter((Writer)new FileWriter(conf));
            GSON.toJson((Object)confObj, JsonObject.class, wr);
            wr.close();
        }
        catch (IOException e) {
            ImprovedMobs.logger.error("Error initializing equipment");
        }
    }

    private static boolean defaultBlackLists(Item item) {
        if (item instanceof ItemTool && !(item instanceof ItemAxe)) {
            return true;
        }
        return item.getRegistryName().func_110624_b().equals("mobbattle");
    }

    private static int getDefaultWeight(Item item) {
        int weight = 1000;
        if (item instanceof ItemArmor) {
            ItemArmor armor = (ItemArmor)item;
            float fullProt = armor.func_82812_d().func_78044_b(EntityEquipmentSlot.HEAD) + armor.func_82812_d().func_78044_b(EntityEquipmentSlot.CHEST) + armor.func_82812_d().func_78044_b(EntityEquipmentSlot.LEGS) + armor.func_82812_d().func_78044_b(EntityEquipmentSlot.FEET);
            float averageDurability = (float)(armor.func_82812_d().func_78046_a(EntityEquipmentSlot.HEAD) + armor.func_82812_d().func_78046_a(EntityEquipmentSlot.CHEST) + armor.func_82812_d().func_78046_a(EntityEquipmentSlot.LEGS) + armor.func_82812_d().func_78046_a(EntityEquipmentSlot.FEET)) / 4.0f;
            if (averageDurability < 0.0f) {
                averageDurability = 0.0f;
            }
            float ench = armor.func_77619_b();
            float rep = armor.isRepairable() ? 0.9f : 1.15f;
            float vanillaMulti = armor.func_82812_d() == ItemArmor.ArmorMaterial.LEATHER || armor.func_82812_d() == ItemArmor.ArmorMaterial.GOLD || armor.func_82812_d() == ItemArmor.ArmorMaterial.CHAIN || armor.func_82812_d() == ItemArmor.ArmorMaterial.IRON || armor.func_82812_d() == ItemArmor.ArmorMaterial.DIAMOND ? 0.8f : 1.1f;
            weight = (int)((double)weight - ((double)fullProt * 3.3 + (double)averageDurability * 0.8 + (double)ench) * (double)rep * (double)vanillaMulti);
        } else if (item instanceof ItemSword) {
            float dmg = 10.0f + ((ItemSword)item).func_150931_i();
            weight = (int)((float)weight - dmg * dmg);
        } else if (item instanceof ItemTool) {
            ItemStack def = new ItemStack(item);
            double dmg = 12.0 + ItemUtil.damage((ItemStack)def);
            weight = (int)((double)weight - dmg * dmg);
        } else if (ConfigHandler.useTGunsMod && item instanceof GenericGun) {
            float range = ((GenericGun)item).getAI_attackRange();
            if (techGunDmg == null) {
                techGunDmg = ReflectionUtils.getField(GenericGun.class, (String)"damageMin");
            }
            if (techgunAIAttackTime == null) {
                techgunAIAttackTime = ReflectionUtils.getField(GenericGun.class, (String)"AI_attackTime");
            }
            if (techgunAIBurstCount == null) {
                techgunAIBurstCount = ReflectionUtils.getField(GenericGun.class, (String)"AI_burstCount");
            }
            if (techgunAIburstAttackTime == null) {
                techgunAIburstAttackTime = ReflectionUtils.getField(GenericGun.class, (String)"AI_burstAttackTime");
            }
            float dmg = ((Float)ReflectionUtils.getFieldValue((Field)techGunDmg, (Object)item)).floatValue();
            int attackTime = (Integer)ReflectionUtils.getFieldValue((Field)techgunAIAttackTime, (Object)item);
            int burstCount = (Integer)ReflectionUtils.getFieldValue((Field)techgunAIBurstCount, (Object)item);
            int burstAttackTime = (Integer)ReflectionUtils.getFieldValue((Field)techgunAIburstAttackTime, (Object)item);
            weight = (int)((double)weight - (2.0 * ((double)range * 0.75 + (double)(dmg * 14.0f) + (double)attackTime * 0.1 + (double)(burstCount * 13) + (double)(burstAttackTime * 9)) + 300.0));
        } else if (item == Items.field_151033_d) {
            weight = 700;
        } else if (item instanceof ItemShield) {
            weight = 850;
        } else if (item == Items.field_151129_at) {
            weight = 400;
        } else if (item == Items.field_151079_bi) {
            weight = 600;
        } else if (item == Items.field_151126_ay) {
            weight = 900;
        } else if (item instanceof ItemPotion) {
            weight = 750;
        } else if (item instanceof ItemBow) {
            weight = 850;
        } else if (item == Items.field_151134_bR) {
            weight = 800;
        } else if (item == Item.func_150898_a((Block)Blocks.field_150335_W)) {
            weight = 600;
        } else if (ConfigHandler.useReforgedMod) {
            if (item instanceof ItemBlowGun) {
                weight = 720;
            } else if (item instanceof ItemJavelin) {
                weight = 760;
            } else if (item instanceof ItemCrossbow) {
                weight = 800;
            } else if (item instanceof ItemBlunderbuss) {
                weight = 740;
            }
        }
        return defaultZeroWeight.contains(item.getRegistryName().toString()) ? 0 : Math.max(weight, 1);
    }

    static {
        defaultZeroWeight = Lists.newArrayList((Object[])new String[]{"techguns:nucleardeathray", "techguns:grenadelauncher", "techguns:tfg", "techguns:guidedmissilelauncher", "techguns:rocketlauncher"});
    }

    public static class InvalidItemNameException
    extends Exception {
        private static final long serialVersionUID = -6736627280613384759L;

        public InvalidItemNameException(String message) {
            super(message);
        }
    }

    public static class WeightedItemstackList {
        private List<WeightedItemstack> list;
        private int totalWeight;

        public WeightedItemstackList(List<WeightedItemstack> list) {
            this.list = list;
            this.list.removeIf(w -> ((WeightedItemstack)w).item == null);
            this.calculateTotalWeight();
        }

        private void calculateTotalWeight() {
            this.totalWeight = WeightedRandom.func_76272_a(this.list);
        }

        public void finishList() {
            this.list.removeIf(w -> w.field_76292_a == 0 || this.modBlacklist(((WeightedItemstack)w).item.getItem()));
            this.calculateTotalWeight();
        }

        private boolean modBlacklist(Item item) {
            if (ConfigHandler.equipmentModWhitelist) {
                for (String s : ConfigHandler.equipmentModBlacklist) {
                    if (!item.getRegistryName().func_110624_b().equals(s)) continue;
                    return false;
                }
                return true;
            }
            for (String s : ConfigHandler.equipmentModBlacklist) {
                if (!item.getRegistryName().func_110624_b().equals(s)) continue;
                return true;
            }
            return false;
        }

        public WeightedItemstackList add(WeightedItemstack item) {
            if (item.item == null) {
                return this;
            }
            this.list.remove(item);
            this.list.add(item);
            return this;
        }

        public String toString() {
            return String.format("TotalWeight: %d ; [%s]", this.totalWeight, this.list.toString());
        }
    }

    public static class WeightedItemstack
    extends WeightedRandom.Item
    implements Comparable<WeightedItemstack> {
        private ExtendedItemStackWrapper item;
        public final String configString;

        public WeightedItemstack(Item item, int itemWeight) {
            super(itemWeight);
            this.item = new ExtendedItemStackWrapper(item);
            this.configString = item.getRegistryName().toString();
        }

        public WeightedItemstack(String item, int itemWeight, List<String> errors) {
            super(itemWeight);
            Item it;
            this.configString = item;
            String itemReg = item;
            NBTTagCompound nbt = null;
            if (item.contains("{")) {
                int idx = item.indexOf("{");
                itemReg = item.substring(0, idx);
                try {
                    nbt = JsonToNBT.func_180713_a((String)item.substring(idx));
                }
                catch (NBTException e) {
                    ImprovedMobs.logger.error("Error reading nbt from config {}", (Object)item.substring(idx));
                    e.printStackTrace();
                }
            }
            if ((it = (Item)ForgeRegistries.ITEMS.getValue(new ResourceLocation(itemReg))) == null) {
                errors.add(itemReg);
                this.item = null;
            } else {
                this.item = new ExtendedItemStackWrapper(it).setNBT(nbt);
            }
        }

        public ItemStack getItem() {
            return this.item.getStack();
        }

        public boolean equals(Object other) {
            if (other == this) {
                return true;
            }
            if (other instanceof WeightedItemstack) {
                WeightedItemstack oth = (WeightedItemstack)other;
                if (!this.item.getItem().getRegistryName().equals((Object)oth.item.getItem().getRegistryName())) {
                    return false;
                }
                if (this.item.getTag() == null && oth.item.getTag() != null) {
                    return false;
                }
                return this.item.getTag() == null || this.item.getTag().equals((Object)oth.item.getTag());
            }
            return false;
        }

        public int hashCode() {
            return (this.item.getItem().getRegistryName() + (this.item.getTag() != null ? this.item.getTag().toString() : "")).hashCode();
        }

        @Override
        public int compareTo(WeightedItemstack o) {
            return this.item.getItem().getRegistryName().toString().compareTo(o.item.getItem().getRegistryName().toString());
        }

        public String toString() {
            return String.format("Item: %s; Weight: %d", this.item.getItem().getRegistryName().toString(), this.field_76292_a);
        }
    }
}

