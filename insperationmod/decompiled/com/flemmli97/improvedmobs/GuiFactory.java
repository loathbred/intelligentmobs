/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.flemmli97.tenshilib.common.config.ConfigUtils
 *  net.minecraft.client.Minecraft
 *  net.minecraft.client.gui.GuiScreen
 *  net.minecraftforge.common.config.Configuration
 *  net.minecraftforge.fml.client.IModGuiFactory
 *  net.minecraftforge.fml.client.IModGuiFactory$RuntimeOptionCategoryElement
 *  net.minecraftforge.fml.client.config.GuiConfig
 */
package com.flemmli97.improvedmobs;

import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import com.flemmli97.tenshilib.common.config.ConfigUtils;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.client.IModGuiFactory;
import net.minecraftforge.fml.client.config.GuiConfig;

public class GuiFactory
implements IModGuiFactory {
    public void initialize(Minecraft minecraftInstance) {
    }

    public boolean hasConfigGui() {
        return true;
    }

    public GuiScreen createConfigGui(GuiScreen parentScreen) {
        return new GuiConfig(parentScreen, ConfigUtils.list((Configuration[])new Configuration[]{ConfigHandler.config}), "improvedmobs", false, false, "Improved Mobs");
    }

    public Set<IModGuiFactory.RuntimeOptionCategoryElement> runtimeGuiCategories() {
        return null;
    }
}

