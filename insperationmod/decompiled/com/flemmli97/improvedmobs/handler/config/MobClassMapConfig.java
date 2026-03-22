/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.flemmli97.tenshilib.api.config.IConfigArrayValue
 *  com.google.common.collect.Lists
 *  com.google.common.collect.Maps
 *  javax.annotation.Nullable
 *  net.minecraft.entity.EntityList
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.util.ResourceLocation
 */
package com.flemmli97.improvedmobs.handler.config;

import com.flemmli97.improvedmobs.ImprovedMobs;
import com.flemmli97.tenshilib.api.config.IConfigArrayValue;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.ResourceLocation;

public class MobClassMapConfig
implements IConfigArrayValue<MobClassMapConfig> {
    private Map<ResourceLocation, List<Class<? extends EntityLiving>>> map = Maps.newLinkedHashMap();
    public Map<ResourceLocation, Predicate<Class<? extends EntityLiving>>> preds = Maps.newHashMap();

    public MobClassMapConfig(String[] s) {
        this.readFromString(s);
    }

    @Nullable
    public List<Class<? extends EntityLiving>> get(ResourceLocation res) {
        return this.map.get(res);
    }

    public MobClassMapConfig readFromString(String[] ss) {
        this.map.clear();
        for (String s : ss) {
            String[] sub = s.replace(" ", "").split("-");
            Class<? extends EntityLiving> clss = null;
            try {
                clss = this.findClass(sub[1]);
            }
            catch (ClassNotFoundException e1) {
                try {
                    clss = this.findClass("net.minecraft.entity.monster." + sub[1]);
                }
                catch (ClassNotFoundException e2) {
                    try {
                        clss = this.findClass("net.minecraft.entity.passive." + sub[1]);
                    }
                    catch (ClassNotFoundException e3) {
                        ImprovedMobs.logger.error("No Class for {}!", (Object)sub[1]);
                    }
                }
            }
            if (clss == null) continue;
            this.map.put(new ResourceLocation(sub[0]), this.add(this.map.getOrDefault(new ResourceLocation(sub[0]), Lists.newArrayList()), clss));
        }
        return this;
    }

    private List<Class<? extends EntityLiving>> add(List<Class<? extends EntityLiving>> list, Class<? extends EntityLiving> val) {
        list.add(val);
        return list;
    }

    @Nullable
    private Class<? extends EntityLiving> findClass(String name) throws ClassNotFoundException {
        Class clss;
        if (name.contains(":") && (clss = EntityList.getClass((ResourceLocation)new ResourceLocation(name))) != null && EntityLiving.class.isAssignableFrom(clss)) {
            return clss;
        }
        clss = Class.forName(name);
        if (clss != null && EntityLiving.class.isAssignableFrom(clss)) {
            return clss;
        }
        return null;
    }

    public String[] writeToString() {
        ArrayList l = Lists.newArrayList();
        for (Map.Entry<ResourceLocation, List<Class<? extends EntityLiving>>> ent : this.map.entrySet()) {
            for (Class<? extends EntityLiving> clss : ent.getValue()) {
                l.add(ent.getKey().toString() + "-" + clss.getName());
            }
        }
        return l.toArray(new String[0]);
    }

    public String usage() {
        return "[mob id]-[mob id or class name] where second value is the target.\n e.g. minecraft:zombie-minecraft:skeleton makes all zombies target skeletons";
    }
}

