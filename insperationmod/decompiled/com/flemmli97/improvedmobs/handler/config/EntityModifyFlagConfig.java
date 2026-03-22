/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.flemmli97.tenshilib.api.config.IConfigArrayValue
 *  com.flemmli97.tenshilib.common.javahelper.ArrayUtils
 *  com.google.common.collect.Maps
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityList
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.IEntityOwnable
 *  net.minecraft.entity.monster.EntityGhast
 *  net.minecraft.entity.monster.EntityMob
 *  net.minecraft.entity.monster.EntitySlime
 *  net.minecraft.util.ResourceLocation
 *  net.minecraftforge.fml.common.registry.EntityEntry
 *  net.minecraftforge.fml.common.registry.ForgeRegistries
 */
package com.flemmli97.improvedmobs.handler.config;

import com.flemmli97.tenshilib.api.config.IConfigArrayValue;
import com.flemmli97.tenshilib.common.javahelper.ArrayUtils;
import com.google.common.collect.Maps;
import java.util.EnumSet;
import java.util.Map;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.monster.EntityGhast;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

public class EntityModifyFlagConfig
implements IConfigArrayValue<EntityModifyFlagConfig> {
    private Map<String, EnumSet<Flags>> map = Maps.newHashMap();

    public EntityModifyFlagConfig() {
        for (EntityEntry entry : ForgeRegistries.ENTITIES) {
            if (EntitySlime.class.isAssignableFrom(entry.getEntityClass()) || EntityGhast.class.isAssignableFrom(entry.getEntityClass()) || !EntityLiving.class.isAssignableFrom(entry.getEntityClass()) || EntityMob.class.isAssignableFrom(entry.getEntityClass()) && !IEntityOwnable.class.isAssignableFrom(entry.getEntityClass())) continue;
            ResourceLocation res = entry.getRegistryName();
            this.map.put(res.toString(), EnumSet.of(Flags.ALL));
        }
    }

    public boolean testForFlag(EntityLiving living, Flags flag, boolean reverse) {
        ResourceLocation res = EntityList.func_191301_a((Entity)living);
        if (res == null) {
            return false;
        }
        EnumSet<Flags> set = this.map.get(res.toString());
        if (set == null) {
            set = this.map.get(res.func_110624_b());
        }
        if (set != null) {
            return reverse ^ set.contains((Object)Flags.REVERSE) ^ (set.contains((Object)Flags.ALL) || set.contains((Object)flag));
        }
        return reverse;
    }

    public EntityModifyFlagConfig readFromString(String[] s) {
        this.map.clear();
        for (String val : s) {
            String[] subs = val.split("\\|");
            EnumSet<Flags> set = null;
            if (subs.length == 1) {
                set = EnumSet.of(Flags.ALL);
            } else {
                set = EnumSet.noneOf(Flags.class);
                for (int i = 1; i < subs.length; ++i) {
                    set.add(Flags.valueOf(subs[i].trim()));
                }
            }
            this.map.put(subs[0].trim(), set);
        }
        return this;
    }

    public String[] writeToString() {
        String[] s = new String[this.map.size()];
        int id = 0;
        for (String key : this.map.keySet()) {
            StringBuilder val = new StringBuilder(key);
            for (Flags f : this.map.get(key)) {
                if (f == Flags.ALL) continue;
                val.append("|").append(f.name());
            }
            s[id] = val.toString();
            ++id;
        }
        return s;
    }

    public String usage() {
        CharSequence[] str = new String[]{"<entity registry name> followed by any of:", "[" + ArrayUtils.arrayToString((Object[])Flags.values()) + "].", "Leave empty to apply them all and REVERSE to reverse all flags. Some flags do nothing for certain mobs!", "example: minecraft:sheep|REVERSE|ATTRIBUTES will add sheep to attributes modification (since default is a blacklist)", "or minecraft:sheep|ATTRIBUTES will add sheep to everything except attributes"};
        return String.join((CharSequence)"\n", str) + "\n";
    }

    public static enum Flags {
        ALL,
        ATTRIBUTES,
        ARMOR,
        HELDITEMS,
        BLOCKBREAK,
        USEITEM,
        LADDER,
        STEAL,
        SWIMMRIDE,
        TARGETVILLAGER,
        REVERSE;

    }
}

