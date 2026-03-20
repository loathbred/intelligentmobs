package com.yourname.intelligentmobs.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Client-side debug HUD overlay for AI performance monitoring.
 *
 * Toggle with the key bound in registerKeyBinding() (default: F8).
 *
 * Displays:
 *   - Estimated server TPS + average/peak tick time
 *   - Clan entity counts (soldiers, leaders)
 *   - Active task / order / shaft project counts
 *
 * Colors:
 *   - Green  = healthy (TPS ≥ 19.5, tick ≤ 50ms)
 *   - Yellow = warning  (TPS ≥ 15,   tick ≤ 100ms)
 *   - Red    = lagging  (TPS < 15,   tick > 100ms)
 */
public class DebugHudOverlay {

    public static boolean overlayVisible = false;
    public static KeyBinding toggleKey;

    // -------------------------------------------------------------------
    // Key binding registration (called from ClientProxy.preInit)
    // -------------------------------------------------------------------

    public static void registerKeyBinding() {
        toggleKey = new KeyBinding(
            "key.intelligentmobs.debugoverlay",
            Keyboard.KEY_F8,
            "key.categories.intelligentmobs"
        );
        ClientRegistry.registerKeyBinding(toggleKey);
    }

    // -------------------------------------------------------------------
    // Key input handler
    // -------------------------------------------------------------------

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (toggleKey != null && toggleKey.isPressed()) {
            overlayVisible = !overlayVisible;
        }
    }

    // -------------------------------------------------------------------
    // HUD render handler
    // -------------------------------------------------------------------

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        if (!overlayVisible) return;

        Minecraft mc  = Minecraft.getMinecraft();
        FontRenderer fr = mc.fontRenderer;
        ScaledResolution res = new ScaledResolution(mc);

        List<String> lines = buildLines();

        int lineH    = fr.FONT_HEIGHT + 2;
        int padX     = 4;
        int padY     = 3;
        int boxW     = 0;
        for (String s : lines) {
            int w = fr.getStringWidth(net.minecraft.util.text.TextFormatting.getTextWithoutFormattingCodes(s));
            if (w > boxW) boxW = w;
        }
        boxW += padX * 2;
        int boxH     = lines.size() * lineH + padY * 2;
        int boxX     = 4;
        int boxY     = res.getScaledHeight() - boxH - 4;  // bottom-left, 4px from edge

        // Semi-transparent black background
        Gui.drawRect(boxX, boxY, boxX + boxW, boxY + boxH, 0xBB000000);
        // 1px border
        Gui.drawRect(boxX,         boxY,         boxX + boxW,     boxY + 1,         0xFF444444);
        Gui.drawRect(boxX,         boxY + boxH - 1, boxX + boxW, boxY + boxH,       0xFF444444);
        Gui.drawRect(boxX,         boxY,         boxX + 1,        boxY + boxH,      0xFF444444);
        Gui.drawRect(boxX + boxW - 1, boxY,     boxX + boxW,     boxY + boxH,      0xFF444444);

        // Text lines
        int ty = boxY + padY;
        for (String line : lines) {
            fr.drawStringWithShadow(line, boxX + padX, ty, 0xFFFFFF);
            ty += lineH;
        }
    }

    // -------------------------------------------------------------------
    // Build display lines
    // -------------------------------------------------------------------

    private List<String> buildLines() {
        List<String> lines = new ArrayList<>();
        lines.add(TextFormatting.GOLD + "[ IM Debug ]  " + TextFormatting.DARK_GRAY + "F8 to hide");
        lines.add(TextFormatting.GRAY + "(Performance tracker removed)");
        return lines;
    }

}
