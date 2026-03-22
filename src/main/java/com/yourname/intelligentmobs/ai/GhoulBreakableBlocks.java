package com.yourname.intelligentmobs.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yourname.intelligentmobs.IntelligentMobsMod;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Loads ghoul_breakable_blocks.json from mod resources and exposes
 * a fast canBreak(IBlockState) lookup.
 *
 * Called once during mod pre-init; safe to query from any thread after that.
 */
public final class GhoulBreakableBlocks {

    private static final GhoulBreakableBlocks INSTANCE = new GhoulBreakableBlocks();

    private Set<String> whitelist = Collections.emptySet();

    private GhoulBreakableBlocks() {}

    public static GhoulBreakableBlocks getInstance() {
        return INSTANCE;
    }

    /** Load (or reload) the JSON whitelist from mod resources. */
    public void load() {
        String resourcePath = "/assets/intelligentmobs/ghoul_breakable_blocks.json";
        try (InputStream is = GhoulBreakableBlocks.class.getResourceAsStream(resourcePath)) {
            if (is == null) {
                IntelligentMobsMod.logger.error("[GhoulBreakableBlocks] Could not find " + resourcePath);
                return;
            }
            JsonObject root = new JsonParser().parse(new InputStreamReader(is)).getAsJsonObject();
            JsonArray arr = root.getAsJsonArray("breakable_blocks");
            Set<String> loaded = new HashSet<>(arr.size());
            for (JsonElement el : arr) {
                loaded.add(el.getAsString());
            }
            whitelist = Collections.unmodifiableSet(loaded);
            IntelligentMobsMod.logger.info("[GhoulBreakableBlocks] Loaded " + whitelist.size() + " breakable block entries.");
        } catch (Exception e) {
            IntelligentMobsMod.logger.error("[GhoulBreakableBlocks] Failed to load whitelist: " + e.getMessage());
        }
    }

    /**
     * Returns true if the given block state is on the ghoul whitelist
     * and is not air.
     */
    public boolean canBreak(IBlockState state) {
        if (state.getMaterial() == Material.AIR) return false;
        if (state.getBlock().getRegistryName() == null) return false;
        return whitelist.contains(state.getBlock().getRegistryName().toString());
    }
}
