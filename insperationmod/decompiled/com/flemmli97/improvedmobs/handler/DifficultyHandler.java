/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.client.Minecraft
 *  net.minecraft.client.gui.FontRenderer
 *  net.minecraft.client.renderer.GlStateManager
 *  net.minecraft.entity.player.EntityPlayer
 *  net.minecraft.entity.player.EntityPlayerMP
 *  net.minecraftforge.client.event.RenderGameOverlayEvent$ElementType
 *  net.minecraftforge.client.event.RenderGameOverlayEvent$Post
 *  net.minecraftforge.event.entity.EntityJoinWorldEvent
 *  net.minecraftforge.fml.common.eventhandler.SubscribeEvent
 *  net.minecraftforge.fml.common.gameevent.TickEvent$Phase
 *  net.minecraftforge.fml.common.gameevent.TickEvent$WorldTickEvent
 *  net.minecraftforge.fml.relauncher.Side
 *  net.minecraftforge.fml.relauncher.SideOnly
 */
package com.flemmli97.improvedmobs.handler;

import com.flemmli97.improvedmobs.handler.DifficultyData;
import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import com.flemmli97.improvedmobs.handler.packet.PacketDifficulty;
import com.flemmli97.improvedmobs.handler.packet.PacketHandler;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class DifficultyHandler {
    @SubscribeEvent
    public void worldJoin(EntityJoinWorldEvent event) {
        if (event.getEntity() instanceof EntityPlayer && !event.getEntity().field_70170_p.field_72995_K) {
            PacketHandler.sendTo(new PacketDifficulty(DifficultyData.get(event.getEntity().field_70170_p)), (EntityPlayerMP)event.getEntity());
        }
    }

    @SubscribeEvent
    public void increaseDifficulty(TickEvent.WorldTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.world != null && !e.world.field_72995_K && e.world.field_73011_w.getDimension() == 0) {
            boolean shouldIncrease = (ConfigHandler.ignorePlayers || !e.world.func_73046_m().func_184103_al().func_181057_v().isEmpty()) && e.world.func_72820_D() > (long)ConfigHandler.difficultyDelay;
            DifficultyData data = DifficultyData.get(e.world);
            if (ConfigHandler.shouldPunishTimeSkip) {
                long timeDiff = (int)Math.abs(e.world.func_72820_D() - data.getPrevTime());
                if (timeDiff > 2400L) {
                    long i = timeDiff / 2400L;
                    i = timeDiff - i * 2400L < (i + 1L) * 2400L - timeDiff ? (i *= 2400L) : (i *= 4800L);
                    data.increaseDifficultyBy(shouldIncrease ? (e.world.func_82736_K().func_82766_b("doIMDifficulty") ? (float)i / 24000.0f : 0.0f) : 0.0f, e.world.func_72820_D());
                }
            } else if (e.world.func_72820_D() - data.getPrevTime() > 2400L) {
                data.increaseDifficultyBy(shouldIncrease ? (e.world.func_82736_K().func_82766_b("doIMDifficulty") ? 0.1f : 0.0f) : 0.0f, e.world.func_72820_D());
            }
        }
    }

    @SideOnly(value=Side.CLIENT)
    @SubscribeEvent
    public void showDifficulty(RenderGameOverlayEvent.Post e) {
        if (e.isCancelable() || e.getType() != RenderGameOverlayEvent.ElementType.EXPERIENCE) {
            return;
        }
        DifficultyData data = DifficultyData.get(Minecraft.func_71410_x().field_71439_g.field_70170_p);
        if (data != null) {
            GlStateManager.func_179094_E();
            FontRenderer font = Minecraft.func_71410_x().field_71466_p;
            float scale = ConfigHandler.scale;
            GlStateManager.func_179152_a((float)scale, (float)scale, (float)scale);
            GlStateManager.func_179131_c((float)1.0f, (float)1.0f, (float)1.0f, (float)1.0f);
            GlStateManager.func_179140_f();
            font.func_78276_b(ConfigHandler.color + "Difficulty " + String.format(Locale.US, "%.1f", Float.valueOf(data.getDifficulty())), ConfigHandler.guiX, ConfigHandler.guiY, 0);
            GlStateManager.func_179121_F();
        }
    }
}

