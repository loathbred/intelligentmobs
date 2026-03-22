/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.client.Minecraft
 *  net.minecraft.client.renderer.entity.RenderGuardian
 *  net.minecraft.client.renderer.entity.RenderPotion
 *  net.minecraft.client.renderer.entity.RenderShulkerBullet
 *  net.minecraft.client.renderer.entity.RenderSnowball
 *  net.minecraft.client.renderer.entity.RenderTNTPrimed
 *  net.minecraft.init.Items
 *  net.minecraft.util.ResourceLocation
 *  net.minecraftforge.fml.client.registry.RenderingRegistry
 *  net.minecraftforge.fml.common.registry.EntityRegistry
 *  net.minecraftforge.fml.relauncher.Side
 *  net.minecraftforge.fml.relauncher.SideOnly
 */
package com.flemmli97.improvedmobs.entity;

import com.flemmli97.improvedmobs.ImprovedMobs;
import com.flemmli97.improvedmobs.entity.EntityGuardianBoat;
import com.flemmli97.improvedmobs.entity.EntityMobBullet;
import com.flemmli97.improvedmobs.entity.EntityMobSplash;
import com.flemmli97.improvedmobs.entity.EntitySnowBallNew;
import com.flemmli97.improvedmobs.entity.EntityTntNew;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderGuardian;
import net.minecraft.client.renderer.entity.RenderPotion;
import net.minecraft.client.renderer.entity.RenderShulkerBullet;
import net.minecraft.client.renderer.entity.RenderSnowball;
import net.minecraft.client.renderer.entity.RenderTNTPrimed;
import net.minecraft.init.Items;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class InitEntities {
    public static void initEntities() {
        int entityID = 0;
        EntityRegistry.registerModEntity((ResourceLocation)new ResourceLocation("improvedmobs", "snowBall"), EntitySnowBallNew.class, (String)"snowBall", (int)(++entityID), (Object)ImprovedMobs.instance, (int)64, (int)3, (boolean)true);
        EntityRegistry.registerModEntity((ResourceLocation)new ResourceLocation("improvedmobs", "mobTnt"), EntityTntNew.class, (String)"mobTnt", (int)(++entityID), (Object)ImprovedMobs.instance, (int)64, (int)3, (boolean)true);
        EntityRegistry.registerModEntity((ResourceLocation)new ResourceLocation("improvedmobs", "mobSplash"), EntityMobSplash.class, (String)"mobSplash", (int)(++entityID), (Object)ImprovedMobs.instance, (int)64, (int)3, (boolean)true);
        EntityRegistry.registerModEntity((ResourceLocation)new ResourceLocation("improvedmobs", "guardianBoat"), EntityGuardianBoat.class, (String)"mobBoat", (int)(++entityID), (Object)ImprovedMobs.instance, (int)64, (int)3, (boolean)true);
        EntityRegistry.registerModEntity((ResourceLocation)new ResourceLocation("improvedmobs", "mobBullet"), EntityMobBullet.class, (String)"mobBullet", (int)(++entityID), (Object)ImprovedMobs.instance, (int)64, (int)3, (boolean)true);
    }

    @SideOnly(value=Side.CLIENT)
    public static void initRender() {
        RenderingRegistry.registerEntityRenderingHandler(EntitySnowBallNew.class, manager -> new RenderSnowball(manager, Items.field_151126_ay, Minecraft.func_71410_x().func_175599_af()));
        RenderingRegistry.registerEntityRenderingHandler(EntityTntNew.class, RenderTNTPrimed::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityMobSplash.class, manager -> new RenderPotion(manager, Minecraft.func_71410_x().func_175599_af()));
        RenderingRegistry.registerEntityRenderingHandler(EntityGuardianBoat.class, RenderGuardian::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityMobBullet.class, RenderShulkerBullet::new);
    }
}

