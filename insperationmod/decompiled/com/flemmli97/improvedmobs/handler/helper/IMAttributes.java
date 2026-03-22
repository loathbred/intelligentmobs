/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.entity.ai.attributes.IAttribute
 *  net.minecraft.entity.ai.attributes.RangedAttribute
 */
package com.flemmli97.improvedmobs.handler.helper;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.RangedAttribute;

public class IMAttributes {
    public static final IAttribute MAGIC_RES = new RangedAttribute(null, "im.magicRes", 0.0, 0.0, 1.0).func_111117_a("Magic Resistance");
    public static final IAttribute PROJ_BOOST = new RangedAttribute(null, "im.projBoost", 0.0, 0.0, 100.0).func_111117_a("Projectile DMG");

    public static void apply(EntityLivingBase e) {
        e.func_110140_aT().func_111150_b(MAGIC_RES);
        e.func_110140_aT().func_111150_b(PROJ_BOOST);
    }
}

