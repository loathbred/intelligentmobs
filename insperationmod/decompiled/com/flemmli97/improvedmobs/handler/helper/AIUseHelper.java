/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.google.common.collect.Maps
 *  javax.annotation.Nullable
 *  net.minecraft.block.Block
 *  net.minecraft.block.BlockLiquid
 *  net.minecraft.block.material.Material
 *  net.minecraft.block.properties.IProperty
 *  net.minecraft.block.state.IBlockState
 *  net.minecraft.enchantment.Enchantment
 *  net.minecraft.enchantment.EnchantmentHelper
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.entity.item.EntityEnderPearl
 *  net.minecraft.entity.monster.EntityMob
 *  net.minecraft.entity.projectile.EntityArrow
 *  net.minecraft.entity.projectile.EntityArrow$PickupStatus
 *  net.minecraft.entity.projectile.EntityEvokerFangs
 *  net.minecraft.entity.projectile.EntityThrowable
 *  net.minecraft.entity.projectile.EntityTippedArrow
 *  net.minecraft.init.Blocks
 *  net.minecraft.init.Enchantments
 *  net.minecraft.init.Items
 *  net.minecraft.init.SoundEvents
 *  net.minecraft.inventory.EntityEquipmentSlot
 *  net.minecraft.item.Item
 *  net.minecraft.item.ItemArrow
 *  net.minecraft.item.ItemBlock
 *  net.minecraft.item.ItemBow
 *  net.minecraft.item.ItemLingeringPotion
 *  net.minecraft.item.ItemShield
 *  net.minecraft.item.ItemSplashPotion
 *  net.minecraft.item.ItemStack
 *  net.minecraft.potion.Potion
 *  net.minecraft.potion.PotionEffect
 *  net.minecraft.potion.PotionUtils
 *  net.minecraft.util.EnumHand
 *  net.minecraft.util.SoundCategory
 *  net.minecraft.util.math.BlockPos
 *  net.minecraft.util.math.MathHelper
 *  net.minecraft.util.math.Vec3d
 *  net.minecraft.world.EnumDifficulty
 *  net.minecraft.world.IBlockAccess
 *  net.minecraft.world.World
 *  org.apache.commons.lang3.tuple.Pair
 *  org.silvercatcher.reforged.api.ReforgedAdditions
 *  org.silvercatcher.reforged.entities.EntityBulletBlunderbuss
 *  org.silvercatcher.reforged.entities.EntityBulletMusket
 *  org.silvercatcher.reforged.entities.EntityCrossbowBolt
 *  org.silvercatcher.reforged.entities.EntityDart
 *  org.silvercatcher.reforged.entities.EntityJavelin
 *  org.silvercatcher.reforged.items.others.ItemDart
 *  org.silvercatcher.reforged.items.weapons.ItemBlowGun
 *  org.silvercatcher.reforged.items.weapons.ItemCrossbow
 *  org.silvercatcher.reforged.items.weapons.ItemJavelin
 *  org.silvercatcher.reforged.items.weapons.ItemMusket
 *  org.silvercatcher.reforged.util.Helpers
 */
package com.flemmli97.improvedmobs.handler.helper;

import com.flemmli97.improvedmobs.entity.EntityMobBullet;
import com.flemmli97.improvedmobs.entity.EntityMobSplash;
import com.flemmli97.improvedmobs.entity.EntitySnowBallNew;
import com.flemmli97.improvedmobs.entity.EntityTntNew;
import com.google.common.collect.Maps;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityEvokerFangs;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.entity.projectile.EntityTippedArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArrow;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemLingeringPotion;
import net.minecraft.item.ItemShield;
import net.minecraft.item.ItemSplashPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import org.apache.commons.lang3.tuple.Pair;
import org.silvercatcher.reforged.api.ReforgedAdditions;
import org.silvercatcher.reforged.entities.EntityBulletBlunderbuss;
import org.silvercatcher.reforged.entities.EntityBulletMusket;
import org.silvercatcher.reforged.entities.EntityCrossbowBolt;
import org.silvercatcher.reforged.entities.EntityDart;
import org.silvercatcher.reforged.entities.EntityJavelin;
import org.silvercatcher.reforged.items.others.ItemDart;
import org.silvercatcher.reforged.items.weapons.ItemBlowGun;
import org.silvercatcher.reforged.items.weapons.ItemCrossbow;
import org.silvercatcher.reforged.items.weapons.ItemJavelin;
import org.silvercatcher.reforged.items.weapons.ItemMusket;
import org.silvercatcher.reforged.util.Helpers;

public class AIUseHelper {
    private static final String[] potionEffects = new String[]{"minecraft:regeneration", "minecraft:speed", "minecraft:strength", "minecraft:invisibility", "minecraft:resistance", "minecraft:fire_resistance"};
    private static final Map<Class<? extends Item>, ItemAI> clssMap = Maps.newHashMap();
    private static final Map<Item, ItemAI> itemMap = Maps.newHashMap();

    private static void setHeadingToPosition(EntityThrowable e, double x, double y, double z, float velocity, float inaccuracy) {
        Vec3d dir = new Vec3d(x - e.field_70165_t, y - e.field_70163_u, z - e.field_70161_v).func_186678_a((double)(1.0f / velocity));
        e.func_70186_c(dir.field_72450_a, dir.field_72448_b, dir.field_72449_c, velocity, inaccuracy);
    }

    public static void attackWithArrows(EntityArrow arrow, EntityLivingBase theEntity, EntityLivingBase target, float distanceFactor) {
        ItemStack itemstack;
        double d0 = target.field_70165_t - theEntity.field_70165_t;
        double d1 = target.func_174813_aQ().field_72338_b + (double)(target.field_70131_O / 3.0f) - arrow.field_70163_u;
        if ((double)target.field_70131_O < 0.5) {
            d1 = target.func_174813_aQ().field_72338_b - arrow.field_70163_u;
        }
        double d2 = target.field_70161_v - theEntity.field_70161_v;
        double d3 = MathHelper.func_76133_a((double)(d0 * d0 + d2 * d2));
        arrow.func_70186_c(d0, d1 + d3 * (double)0.2f, d2, 1.6f, (float)(14 - theEntity.field_70170_p.func_175659_aa().func_151525_a() * 4));
        int i = EnchantmentHelper.func_185284_a((Enchantment)Enchantments.field_185309_u, (EntityLivingBase)theEntity);
        int j = EnchantmentHelper.func_185284_a((Enchantment)Enchantments.field_185310_v, (EntityLivingBase)theEntity);
        arrow.func_70239_b((double)(distanceFactor * 2.0f) + theEntity.field_70170_p.field_73012_v.nextGaussian() * 0.25 + (double)((float)theEntity.field_70170_p.func_175659_aa().func_151525_a() * 0.11f));
        if (i > 0) {
            arrow.func_70239_b(arrow.func_70242_d() + (double)i * 0.5 + 0.5);
        }
        if (j > 0) {
            arrow.func_70240_a(j);
        }
        boolean flag = theEntity.func_70027_ad() && theEntity.field_70170_p.func_175659_aa() == EnumDifficulty.HARD && theEntity.field_70170_p.field_73012_v.nextBoolean();
        boolean bl = flag = flag || EnchantmentHelper.func_185284_a((Enchantment)Enchantments.field_185311_w, (EntityLivingBase)theEntity) > 0;
        if (flag) {
            arrow.func_70015_d(100);
        }
        if ((itemstack = theEntity.func_184586_b(EnumHand.OFF_HAND)) != null && itemstack.func_77973_b() == Items.field_185167_i && arrow instanceof EntityTippedArrow) {
            EntityTippedArrow tippedArrow = (EntityTippedArrow)arrow;
            tippedArrow.func_184555_a(itemstack);
        }
        theEntity.func_184185_a(SoundEvents.field_187866_fi, 1.0f, 1.0f / (theEntity.func_70681_au().nextFloat() * 0.4f + 0.8f));
        theEntity.field_70170_p.func_72838_d((Entity)arrow);
    }

    private static boolean tryPlaceLava(World worldIn, BlockPos posIn) {
        IBlockState iblockstate = worldIn.func_180495_p(posIn);
        Material material = iblockstate.func_185904_a();
        boolean flag = !material.func_76220_a();
        boolean flag1 = iblockstate.func_177230_c().func_176200_f((IBlockAccess)worldIn, posIn);
        if (!(worldIn.func_175623_d(posIn) || flag || flag1)) {
            return false;
        }
        if (!worldIn.field_72995_K && (flag || flag1) && !material.func_76224_d()) {
            worldIn.func_175655_b(posIn, true);
        }
        worldIn.func_184133_a(null, posIn, SoundEvents.field_187627_L, SoundCategory.BLOCKS, 1.0f, 1.0f);
        worldIn.func_180501_a(posIn, Blocks.field_150356_k.func_176223_P().func_177226_a((IProperty)BlockLiquid.field_176367_b, (Comparable)Integer.valueOf(1)), 11);
        return true;
    }

    private static boolean isBadPotion(ItemStack stack) {
        for (PotionEffect effect : PotionUtils.func_185189_a((ItemStack)stack)) {
            if (effect.func_188419_a().func_76398_f()) continue;
            return false;
        }
        return true;
    }

    @Nullable
    public static ItemAI getAI(Item item) {
        ItemAI ai = itemMap.get(item);
        if (ai == null) {
            for (Class<? extends Item> clss : clssMap.keySet()) {
                if (!clss.isAssignableFrom(item.getClass())) continue;
                ai = clssMap.get(clss);
                break;
            }
        }
        return ai;
    }

    @Nullable
    public static Pair<ItemAI, EnumHand> getAI(EntityLiving entity) {
        ItemStack heldMain = entity.func_184614_ca();
        ItemStack heldOff = entity.func_184592_cb();
        if (heldMain.func_77973_b() instanceof ItemArrow && heldOff.func_77973_b() instanceof ItemBow) {
            entity.func_184201_a(EntityEquipmentSlot.MAINHAND, heldOff.func_77946_l());
            entity.func_184201_a(EntityEquipmentSlot.OFFHAND, heldMain.func_77946_l());
            heldMain = entity.func_184614_ca();
            heldOff = entity.func_184592_cb();
        }
        ItemAI ai = null;
        EnumHand hand = EnumHand.MAIN_HAND;
        ai = itemMap.get(heldMain.func_77973_b());
        if (ai == null) {
            ai = itemMap.get(heldOff.func_77973_b());
            hand = EnumHand.OFF_HAND;
        }
        if (ai == null) {
            for (Map.Entry<Class<? extends Item>, ItemAI> entry : clssMap.entrySet()) {
                if (entry.getKey().equals(heldMain.func_77973_b().getClass().getSuperclass()) && entry.getValue().prefHand() != Hand.OFF) {
                    ai = entry.getValue();
                    hand = EnumHand.MAIN_HAND;
                    if (ai != null) break;
                }
                if (entry.getKey().equals(heldMain.func_77973_b().getClass().getSuperclass()) && entry.getValue().prefHand() != Hand.MAIN) {
                    ai = entry.getValue();
                    hand = EnumHand.OFF_HAND;
                    if (ai != null) break;
                }
                if (entry.getKey().isAssignableFrom(heldMain.func_77973_b().getClass()) && entry.getValue().prefHand() != Hand.OFF) {
                    ai = entry.getValue();
                    hand = EnumHand.MAIN_HAND;
                    if (ai != null) break;
                }
                if (!entry.getKey().isAssignableFrom(heldOff.func_77973_b().getClass()) || entry.getValue().prefHand() == Hand.MAIN) continue;
                ai = entry.getValue();
                hand = EnumHand.OFF_HAND;
                if (ai == null) continue;
                break;
            }
        }
        return Pair.of((Object)ai, (Object)hand);
    }

    public static void initReforgedStuff() {
        itemMap.put(ReforgedAdditions.BLUNDERBUSS, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                Helpers.playSound((World)entity.field_70170_p, (Entity)entity, (String)"shotgun_shoot", (float)1.0f, (float)1.0f);
                for (int i = 1; i < 12; ++i) {
                    entity.field_70170_p.func_72838_d((Entity)new EntityBulletBlunderbuss(entity.field_70170_p, (EntityLivingBase)entity, entity.func_184586_b(hand)));
                }
            }

            @Override
            public int cooldown() {
                return 60;
            }

            @Override
            public ItemType type() {
                return ItemType.STRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
        clssMap.put(ItemMusket.class, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                Helpers.playSound((World)entity.field_70170_p, (Entity)entity, (String)"musket_shoot", (float)1.0f, (float)1.0f);
                if (!entity.field_70170_p.field_72995_K) {
                    entity.field_70170_p.func_72838_d((Entity)new EntityBulletMusket(entity.field_70170_p, (EntityLivingBase)entity, entity.func_184586_b(hand)));
                }
            }

            @Override
            public int cooldown() {
                return 45;
            }

            @Override
            public ItemType type() {
                return ItemType.STRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
        clssMap.put(ItemBlowGun.class, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                if (!entity.field_70170_p.field_72995_K) {
                    ItemStack stack = entity.func_184592_cb();
                    EntityDart dart = null;
                    dart = stack.func_77973_b() instanceof ItemDart ? new EntityDart(entity.field_70170_p, (EntityLivingBase)entity, stack.func_77946_l()) : new EntityDart(entity.field_70170_p, (EntityLivingBase)entity, new ItemStack(ReforgedAdditions.DART_NORMAL));
                    entity.field_70170_p.func_72838_d((Entity)dart);
                }
            }

            @Override
            public int cooldown() {
                return 55;
            }

            @Override
            public ItemType type() {
                return ItemType.STRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.MAIN;
            }
        });
        clssMap.put(ItemCrossbow.class, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                Helpers.playSound((World)entity.field_70170_p, (Entity)entity, (String)"crossbow_shoot", (float)1.0f, (float)1.0f);
                if (!entity.field_70170_p.field_72995_K) {
                    EntityCrossbowBolt a = new EntityCrossbowBolt(entity.field_70170_p, (EntityLivingBase)entity);
                    a.setAim((Entity)entity, entity.field_70125_A, entity.field_70177_z, 0.0f, ItemBow.func_185059_b((int)40) * 3.0f, 1.0f);
                    a.pickupStatus = EntityArrow.PickupStatus.func_188795_a((int)new Random().nextInt(2));
                    a.setDamage(8.0);
                    entity.field_70170_p.func_72838_d((Entity)a);
                }
            }

            @Override
            public int cooldown() {
                return 45;
            }

            @Override
            public ItemType type() {
                return ItemType.STRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
        clssMap.put(ItemJavelin.class, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                entity.field_70170_p.func_184148_a(null, entity.field_70165_t, entity.field_70163_u, entity.field_70161_v, SoundEvents.field_187737_v, SoundCategory.MASTER, 0.5f, 0.4f / (entity.func_70681_au().nextFloat() * 0.4f + 0.8f));
                if (!entity.field_70170_p.field_72995_K) {
                    ItemStack stack = entity.func_184586_b(hand);
                    entity.field_70170_p.func_72838_d((Entity)new EntityJavelin(entity.field_70170_p, (EntityLivingBase)entity, stack, stack.func_77988_m() - entity.func_184605_cv()));
                }
            }

            @Override
            public int cooldown() {
                return 35;
            }

            @Override
            public ItemType type() {
                return ItemType.NONSTRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
    }

    static {
        clssMap.put(ItemSplashPotion.class, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                ItemStack stack = entity.func_184586_b(hand);
                if (AIUseHelper.isBadPotion(stack)) {
                    double dis = entity.func_174791_d().func_72438_d(target.func_174791_d());
                    entity.field_70170_p.func_184148_a(null, entity.field_70165_t, entity.field_70163_u, entity.field_70161_v, SoundEvents.field_187827_fP, SoundCategory.NEUTRAL, 0.5f, 0.4f / (entity.field_70170_p.field_73012_v.nextFloat() * 0.4f + 0.8f));
                    if (!entity.field_70170_p.field_72995_K) {
                        EntityMobSplash entitypotion = new EntityMobSplash(entity.field_70170_p, (EntityLivingBase)entity, stack);
                        entitypotion.func_184538_a((Entity)entity, entity.field_70125_A, entity.field_70177_z, -30.0f, 0.2f + (float)(dis * 0.05), 1.2f);
                        entity.field_70170_p.func_72838_d((Entity)entitypotion);
                    }
                }
            }

            @Override
            public int cooldown() {
                return 85;
            }

            @Override
            public ItemType type() {
                return ItemType.STRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
        clssMap.put(ItemLingeringPotion.class, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                ItemStack stack = entity.func_184586_b(hand);
                if (AIUseHelper.isBadPotion(stack)) {
                    double dis = entity.func_174791_d().func_72438_d(target.func_174791_d());
                    entity.field_70170_p.func_184148_a(null, entity.field_70165_t, entity.field_70163_u, entity.field_70161_v, SoundEvents.field_187827_fP, SoundCategory.NEUTRAL, 0.5f, 0.4f / (entity.field_70170_p.field_73012_v.nextFloat() * 0.4f + 0.8f));
                    if (!entity.field_70170_p.field_72995_K) {
                        EntityMobSplash entitypotion = new EntityMobSplash(entity.field_70170_p, (EntityLivingBase)entity, stack);
                        entitypotion.func_184538_a((Entity)entity, entity.field_70125_A, entity.field_70177_z, -30.0f, 0.2f + (float)(dis * 0.05), 1.2f);
                        entity.field_70170_p.func_72838_d((Entity)entitypotion);
                    }
                }
            }

            @Override
            public int cooldown() {
                return 85;
            }

            @Override
            public ItemType type() {
                return ItemType.STRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
        itemMap.put(Items.field_151126_ay, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                entity.field_70170_p.func_184148_a(null, entity.field_70165_t, entity.field_70163_u, entity.field_70161_v, SoundEvents.field_187797_fA, SoundCategory.NEUTRAL, 0.5f, 0.4f / (entity.field_70170_p.field_73012_v.nextFloat() * 0.4f + 0.8f));
                if (!entity.field_70170_p.field_72995_K) {
                    EntitySnowBallNew entitysnowball = new EntitySnowBallNew(entity.field_70170_p, (EntityLivingBase)entity);
                    entitysnowball.func_184538_a((Entity)entity, entity.field_70125_A, entity.field_70177_z, 0.0f, 1.5f, 1.0f);
                    entity.field_70170_p.func_72838_d((Entity)entitysnowball);
                }
            }

            @Override
            public int cooldown() {
                return 25;
            }

            @Override
            public ItemType type() {
                return ItemType.STRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
        itemMap.put(Items.field_151079_bi, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                double dis = entity.func_174791_d().func_72438_d(target.func_174791_d());
                if (dis > 16.0) {
                    entity.field_70170_p.func_184148_a(null, entity.field_70165_t, entity.field_70163_u, entity.field_70161_v, SoundEvents.field_187797_fA, SoundCategory.NEUTRAL, 0.5f, 0.4f / (entity.field_70170_p.field_73012_v.nextFloat() * 0.4f + 0.8f));
                    if (!entity.field_70170_p.field_72995_K) {
                        Vec3d v1 = entity.func_174791_d().func_178788_d(target.func_174791_d()).func_72432_b().func_186678_a(16.0);
                        double x = 0.0;
                        double y = 0.0;
                        double z = 0.0;
                        if (entity.func_174791_d().func_178788_d(target.func_174791_d()).func_72433_c() > 16.0) {
                            x = v1.field_72450_a;
                            y = v1.field_72448_b;
                            z = v1.field_72449_c;
                        }
                        EntityEnderPearl pearl = new EntityEnderPearl(entity.field_70170_p, (EntityLivingBase)entity);
                        AIUseHelper.setHeadingToPosition((EntityThrowable)pearl, target.field_70165_t - x, target.field_70163_u - y, target.field_70161_v - z, 1.5f, 3.0f);
                        entity.field_70170_p.func_72838_d((Entity)pearl);
                    }
                }
            }

            @Override
            public int cooldown() {
                return 35;
            }

            @Override
            public ItemType type() {
                return ItemType.NONSTRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
        itemMap.put(Items.field_151129_at, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                double dis = entity.func_174791_d().func_72438_d(target.func_174791_d());
                if (dis < 8.0 && AIUseHelper.tryPlaceLava(entity.field_70170_p, new BlockPos(target.field_70165_t - 2.0 + (double)entity.field_70170_p.field_73012_v.nextInt(4), target.field_70163_u - 1.0 + (double)entity.field_70170_p.field_73012_v.nextInt(2), target.field_70161_v - 2.0 + (double)entity.field_70170_p.field_73012_v.nextInt(4)))) {
                    entity.func_70690_d(new PotionEffect(Potion.func_180142_b((String)"minecraft:fire_resistance"), 240, 1, true, false));
                }
            }

            @Override
            public int cooldown() {
                return 80;
            }

            @Override
            public ItemType type() {
                return ItemType.NONSTRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
        itemMap.put(Items.field_151033_d, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                double dis = entity.func_174791_d().func_72438_d(target.func_174791_d());
                if (dis < (double)(entity.field_70130_N + target.field_70130_N) + 0.5 && !target.func_70027_ad()) {
                    target.func_70015_d(4);
                }
            }

            @Override
            public int cooldown() {
                return 25;
            }

            @Override
            public ItemType type() {
                return ItemType.NONSTRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
        itemMap.put(ItemBlock.func_150898_a((Block)Blocks.field_150335_W), new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                double dis = entity.func_174791_d().func_72438_d(target.func_174791_d());
                if (!entity.field_70170_p.field_72995_K) {
                    EntityTntNew tnt = new EntityTntNew(entity.field_70170_p, entity.field_70165_t, entity.field_70163_u, entity.field_70161_v, (EntityLivingBase)entity);
                    tnt.setHeadingFromThrower((Entity)entity, entity.field_70125_A, entity.field_70177_z, -20.0f, 0.2f + (float)(dis * 0.05), 1.0f);
                    entity.field_70170_p.func_72838_d((Entity)tnt);
                }
            }

            @Override
            public int cooldown() {
                return 65;
            }

            @Override
            public ItemType type() {
                return ItemType.STRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
        itemMap.put(Items.field_151134_bR, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                block7: {
                    if (entity.field_70170_p.field_72995_K) break block7;
                    List nearby = entity.field_70170_p.func_72839_b((Entity)entity, entity.func_174813_aQ().func_186662_g(8.0));
                    List nearTarget = entity.field_70170_p.func_72839_b((Entity)entity.func_70638_az(), entity.func_70638_az().func_174813_aQ().func_186662_g(2.0));
                    if (nearby.isEmpty() || nearby.size() == 1 && nearby.get(0) == entity.func_70638_az() || entity.field_70170_p.field_73012_v.nextInt(3) <= 1) {
                        if (nearTarget.isEmpty()) {
                            for (int x = -1; x <= 1; ++x) {
                                for (int z = -1; z <= 1; ++z) {
                                    if (x != 0 && z != 0) continue;
                                    EntityEvokerFangs fang = new EntityEvokerFangs(entity.field_70170_p, target.field_70165_t + (double)x + target.field_70159_w, target.field_70163_u, target.field_70161_v + (double)z + target.field_70179_y, 0.0f, 5, (EntityLivingBase)entity);
                                    entity.field_70170_p.func_72838_d((Entity)fang);
                                }
                            }
                        } else {
                            EntityMobBullet entityBullet = new EntityMobBullet(entity.field_70170_p, entity, (Entity)entity.func_70638_az(), entity.func_174811_aO().func_176740_k());
                            entity.field_70170_p.func_72838_d((Entity)entityBullet);
                        }
                    } else {
                        for (int i = 0; i < nearby.size(); ++i) {
                            Entity entityRand = (Entity)nearby.get(entity.field_70170_p.field_73012_v.nextInt(nearby.size()));
                            if (!(entityRand instanceof EntityMob) || entityRand == entity.func_70638_az()) continue;
                            EntityMob mob = (EntityMob)entityRand;
                            mob.func_70690_d(new PotionEffect(Potion.func_180142_b((String)potionEffects[mob.field_70170_p.field_73012_v.nextInt(6)]), 3600, 1));
                            entity.field_70170_p.func_184148_a(null, entity.field_70165_t, entity.field_70163_u, entity.field_70161_v, SoundEvents.field_187514_aD, SoundCategory.NEUTRAL, 2.0f, 1.0f);
                            return;
                        }
                    }
                }
            }

            @Override
            public int cooldown() {
                return 90;
            }

            @Override
            public ItemType type() {
                return ItemType.STRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }
        });
        clssMap.put(ItemBow.class, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
                AIUseHelper.attackWithArrows((EntityArrow)new EntityTippedArrow(entity.field_70170_p, (EntityLivingBase)entity), (EntityLivingBase)entity, target, ItemBow.func_185059_b((int)entity.func_184612_cw()));
            }

            @Override
            public int cooldown() {
                return 30;
            }

            @Override
            public ItemType type() {
                return ItemType.STRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.BOTH;
            }

            @Override
            public boolean useHand() {
                return true;
            }
        });
        clssMap.put(ItemShield.class, new ItemAI(){

            @Override
            public void attack(EntityLiving entity, EntityLivingBase target, EnumHand hand) {
            }

            @Override
            public int cooldown() {
                return 80;
            }

            @Override
            public ItemType type() {
                return ItemType.NONSTRAFINGITEM;
            }

            @Override
            public Hand prefHand() {
                return Hand.OFF;
            }

            @Override
            public boolean useHand() {
                return true;
            }

            @Override
            public int maxUseCount() {
                return 70;
            }
        });
    }

    public static enum Hand {
        MAIN,
        OFF,
        BOTH;

    }

    public static enum ItemType {
        NONSTRAFINGITEM,
        STRAFINGITEM;

    }

    public static interface ItemAI {
        public void attack(EntityLiving var1, EntityLivingBase var2, EnumHand var3);

        public int cooldown();

        public ItemType type();

        public Hand prefHand();

        default public boolean useHand() {
            return false;
        }

        default public int maxUseCount() {
            return 20;
        }
    }
}

