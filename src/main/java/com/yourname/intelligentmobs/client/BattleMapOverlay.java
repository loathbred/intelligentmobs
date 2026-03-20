package com.yourname.intelligentmobs.client;

import com.yourname.intelligentmobs.battle.BattleSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Client-side overlay that draws a top-down 2D battle map for a single clan.
 *
 * Toggle with:  /debug <clan> leaderorders
 *
 * Symbols:
 *   Green  filled dot  — leader (always at map centre)
 *   Red    filled square — horde (area ∝ risk)
 *   Blue   filled dot  — lone ghoul not in any horde
 *   Yellow outline square — non-leader squad captain (area ∝ power)
 *   Orange outline square — leader-squad captain
 */
public class BattleMapOverlay {

    /** Clan currently displayed, or null when the overlay is hidden. */
    public static volatile String watchedClan = null;

    private static final int    PANEL_SIZE  = 210;  // square panel in pixels
    private static final int    PANEL_PAD   = 10;   // distance from screen edge (top-right)
    /** World-space radius represented by half the map area. */
    private static final double MAP_RADIUS  = 32.0;

    // -------------------------------------------------------------------------
    // Command toggle
    // -------------------------------------------------------------------------

    public static void toggle(String clanName) {
        watchedClan = clanName.equals(watchedClan) ? null : clanName;
    }

    // -------------------------------------------------------------------------
    // Render
    // -------------------------------------------------------------------------

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        String clan = watchedClan;
        if (clan == null) return;

        BattleSnapshot snap = BattleSnapshot.SNAPSHOTS.get(clan);

        Minecraft mc  = Minecraft.getMinecraft();
        ScaledResolution res = new ScaledResolution(mc);

        // Panel anchored to top-right
        int panelX = res.getScaledWidth()  - PANEL_SIZE - PANEL_PAD;
        int panelY = PANEL_PAD;

        GlStateManager.pushMatrix();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();

        // Background + border
        Gui.drawRect(panelX, panelY, panelX + PANEL_SIZE, panelY + PANEL_SIZE, 0xCC111111);
        drawOutline(panelX, panelY, panelX + PANEL_SIZE, panelY + PANEL_SIZE, 0xFF777777);

        // Title row
        String statusTag = (snap == null) ? "§7no data"
            : snap.battleActive ? "§cBATTLE" : "§7idle";
        String orderTag  = (snap == null || snap.lastOrder.isEmpty()) ? ""
            : " §8· §f" + friendlyOrder(snap.lastOrder);
        mc.fontRenderer.drawStringWithShadow(
            "§e" + clan + " §r" + statusTag + orderTag,
            panelX + 4, panelY + 4, 0xFFFFFF);

        // Map area (below title, small margin on all sides)
        int mapX = panelX + 4;
        int mapY = panelY + 16;
        int mapW = PANEL_SIZE - 8;
        int mapH = PANEL_SIZE - 30;  // leave room for legend at bottom

        if (snap == null) {
            mc.fontRenderer.drawStringWithShadow("§8Waiting for scan...",
                mapX + 4, mapY + mapH / 2 - 4, 0xFFFFFF);
        } else {
            drawMap(mc, snap, mapX, mapY, mapW, mapH);
        }

        // Legend
        int legY = panelY + PANEL_SIZE - 11;
        mc.fontRenderer.drawStringWithShadow(
            "§c■ Horde  §9■ Lone  §eSquad  §aLeader",
            panelX + 4, legY, 0xFFFFFF);

        GlStateManager.enableDepth();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    private void drawMap(Minecraft mc, BattleSnapshot snap,
                         int mapX, int mapY, int mapW, int mapH) {

        // Clip area background
        Gui.drawRect(mapX, mapY, mapX + mapW, mapY + mapH, 0x44000000);

        int cx = mapX + mapW / 2;
        int cy = mapY + mapH / 2;

        // Subtle crosshair
        Gui.drawRect(cx - 1, mapY, cx + 1, mapY + mapH, 0x22FFFFFF);
        Gui.drawRect(mapX, cy - 1, mapX + mapW, cy + 1, 0x22FFFFFF);

        // Scale: world blocks → screen pixels
        double scaleX = mapW / (MAP_RADIUS * 2.0);
        double scaleZ = mapH / (MAP_RADIUS * 2.0);

        // --- Hordes: red filled squares scaled by risk ---
        for (BattleSnapshot.HordeSnap h : snap.hordes) {
            int sx   = cx + (int) ((h.cx - snap.leaderX) * scaleX);
            int sz   = cy + (int) ((h.cz - snap.leaderZ) * scaleZ);
            int half = clamp(2 + h.risk, 4, 16);
            if (!inBounds(sx, sz, mapX, mapY, mapW, mapH)) continue;
            Gui.drawRect(sx - half, sz - half, sx + half, sz + half, 0xBBCC1111);
            drawOutline(sx - half, sz - half, sx + half, sz + half, 0xFFFF3333);
        }

        // --- Lone ghouls: small blue filled dots ---
        for (BattleSnapshot.GhoulSnap g : snap.loneGhouls) {
            int sx = cx + (int) ((g.cx - snap.leaderX) * scaleX);
            int sz = cy + (int) ((g.cz - snap.leaderZ) * scaleZ);
            if (!inBounds(sx, sz, mapX, mapY, mapW, mapH)) continue;
            Gui.drawRect(sx - 2, sz - 2, sx + 2, sz + 2, 0xFF4488FF);
        }

        // --- Non-leader squads: yellow outline squares scaled by power ---
        for (BattleSnapshot.SquadSnap sq : snap.squads) {
            if (sq.isLeaderSquad) continue;
            int sx   = cx + (int) ((sq.cx - snap.leaderX) * scaleX);
            int sz   = cy + (int) ((sq.cz - snap.leaderZ) * scaleZ);
            int half = clamp(2 + sq.power, 4, 12);
            if (!inBounds(sx, sz, mapX, mapY, mapW, mapH)) continue;
            drawOutline(sx - half, sz - half, sx + half, sz + half, 0xFFDDDD00);
        }

        // --- Leader squad: orange outline ---
        for (BattleSnapshot.SquadSnap sq : snap.squads) {
            if (!sq.isLeaderSquad || sq.cx == snap.leaderX) continue; // skip if same pos as leader
            int sx   = cx + (int) ((sq.cx - snap.leaderX) * scaleX);
            int sz   = cy + (int) ((sq.cz - snap.leaderZ) * scaleZ);
            int half = clamp(2 + sq.power, 4, 12);
            if (!inBounds(sx, sz, mapX, mapY, mapW, mapH)) continue;
            drawOutline(sx - half, sz - half, sx + half, sz + half, 0xFFFFAA00);
        }

        // --- Leader: bright green 5×5 dot at exact centre ---
        Gui.drawRect(cx - 3, cy - 3, cx + 3, cy + 3, 0xFF22FF44);
        drawOutline(cx - 3, cy - 3, cx + 3, cy + 3, 0xFF00AA22);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static void drawOutline(int x1, int y1, int x2, int y2, int color) {
        Gui.drawRect(x1,     y1,     x2,     y1 + 1, color); // top
        Gui.drawRect(x1,     y2 - 1, x2,     y2,     color); // bottom
        Gui.drawRect(x1,     y1,     x1 + 1, y2,     color); // left
        Gui.drawRect(x2 - 1, y1,     x2,     y2,     color); // right
    }

    private static boolean inBounds(int sx, int sz, int mx, int my, int mw, int mh) {
        return sx >= mx && sx <= mx + mw && sz >= my && sz <= my + mh;
    }

    private static int clamp(int v, int min, int max) {
        return v < min ? min : v > max ? max : v;
    }

    private static String friendlyOrder(String order) {
        switch (order) {
            case "engage1":       return "Engage";
            case "engage_multi":  return "Multi-Engage";
            case "consolidate":   return "Consolidate";
            case "retreat":       return "Retreat";
            case "charge_weakest":return "Breakthrough";
            case "follow":        return "Follow";
            default:              return order;
        }
    }
}
