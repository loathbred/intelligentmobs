package com.yourname.intelligentmobs.handler;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Automatically enables/disables settings based on time of day and weather
 * - At night or during storms: enables guard mode, horde mode, avoid clumping, guard formation, disables pathfind water
 * - At day and clear weather: disables these settings
 */
public class NightSettingsHandler {
    private static boolean wasDangerous = false;

    /**
     * Check if it's night (12000-23500)
     */
    public static boolean isNight(World world) {
        long timeOfDay = world.getWorldTime() % 24000;
        return timeOfDay >= 12000 && timeOfDay < 23500;
    }

    /**
     * Check if weather is dangerous (raining or thundering)
     */
    public static boolean isDangerousWeather(World world) {
        return world.isRaining() || world.isThundering();
    }

    /**
     * Check if it's dangerous time (night or storm)
     */
    public static boolean isDangerousTime(World world) {
        return isNight(world) || isDangerousWeather(world);
    }

    /**
     * Update settings for all clans based on time of day and weather
     * Call this periodically from world tick
     */
    public static void updateSettings(World world) {
        boolean isDangerous = isDangerousTime(world);

        // Only update when transitioning between safe/dangerous
        if (isDangerous == wasDangerous) {
            return;
        }

        wasDangerous = isDangerous;

        // Get all clans
        ClanManager manager = ClanManager.get(world);
        for (Clan clan : manager.getAllClans()) {
            // Update leader settings
            updateLeaderSettings(world, clan, isDangerous);

            // Update soldier settings
            updateSoldierSettings(world, clan, isDangerous);
        }
    }

    private static void updateLeaderSettings(World world, Clan clan, boolean isDangerous) {
        // Find leader
        EntityLeaderBase leader = null;
        List<net.minecraft.entity.Entity> entityList = new ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                leader = (EntityLeaderBase) entity;
                break;
            }
        }

        if (leader == null) return;

        // Wait 5 seconds (100 ticks) after spawn before applying settings
        if (leader.getTicksAlive() < 100) {
            return;
        }

        // Enable guard mode during dangerous times (night/storm), disable when safe
        leader.setGuardMode(isDangerous);

        // Leader announces mode change
        if (isDangerous) {
            announceLeaderMessage(world, leader, "Night is upon us! Soldiers, prepare for battle!");
        } else {
            announceLeaderMessage(world, leader, "Dawn breaks. Stand down and return to your duties.");
        }
    }

    /**
     * Send chat message from leader to nearby players
     */
    private static void announceLeaderMessage(World world, EntityLeaderBase leader, String message) {
        String clanName = leader.getClanName() != null ? leader.getClanName() : "Unknown";
        String fullMessage = net.minecraft.util.text.TextFormatting.GOLD + "[" + clanName + " Leader] " +
                           net.minecraft.util.text.TextFormatting.WHITE + message;

        // Send to nearby players (within 64 blocks)
        for (net.minecraft.entity.player.EntityPlayer player : world.playerEntities) {
            if (player.getDistance(leader) <= 64.0) {
                player.sendMessage(new net.minecraft.util.text.TextComponentString(fullMessage));
            }
        }
    }

    private static void updateSoldierSettings(World world, Clan clan, boolean isDangerous) {
        List<net.minecraft.entity.Entity> entityList = new ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity instanceof EntitySoldierBase) {
                EntitySoldierBase soldier = (EntitySoldierBase) entity;

                // Check if same clan
                if (!clan.getClanName().equals(soldier.getClanName())) {
                    continue;
                }

                if (isDangerous) {
                    // Dangerous time settings (night/storm)
                    soldier.setHordeMode(true);
                    soldier.setAvoidClumping(true);
                    soldier.setGuardLeaderFormation(true);
                    soldier.setPathfindThroughWater(false); // Anti-water pathfinding
                } else {
                    // Safe time settings (day and clear)
                    soldier.setHordeMode(false);
                    soldier.setAvoidClumping(false);
                    soldier.setGuardLeaderFormation(false);
                    soldier.setPathfindThroughWater(false); // Keep disabled during day too
                }
            }
        }
    }
}
