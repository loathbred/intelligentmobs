package com.yourname.intelligentmobs.order;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Night plan — runs from nightfall until dawn for each clan.
 *
 * Current behaviour (stub):
 *   - Enables combat modifiers on all soldiers (horde mode, guard formation, avoid clumping).
 *   - Waits for dawn, then hands off to DayPlan.
 *
 * TODO: Full implementation should react to what happened during the day
 *   (resources gathered, soldiers lost, threats seen) and issue specific night orders
 *   such as patrol routes, defensive perimeter, ambush, or retreat.
 */
public class NightPlan {

    private static final Map<String, NightPlan> ACTIVE_PLANS = new HashMap<>();

    private final String          clanName;
    private final Clan            clan;
    private       boolean         started = false;

    // =========================================================================
    // Static API
    // =========================================================================

    private NightPlan(Clan clan) {
        this.clanName = clan.getClanName();
        this.clan     = clan;
    }

    public static void startIfNeeded(Clan clan, World world) {
        String name = clan.getClanName();
        if (ACTIVE_PLANS.containsKey(name)) return;
        NightPlan plan = new NightPlan(clan);
        ACTIVE_PLANS.put(name, plan);
        plan.update(world); // run first tick immediately
        IntelligentMobsMod.logger.info("NightPlan started for " + name);
    }

    public static void updateAll(World world) {
        for (NightPlan p : new ArrayList<>(ACTIVE_PLANS.values())) {
            p.update(world);
        }
    }

    public static boolean isActive(String clanName) {
        return ACTIVE_PLANS.containsKey(clanName);
    }

    public static void cancel(String clanName) {
        NightPlan p = ACTIVE_PLANS.remove(clanName);
        if (p != null) IntelligentMobsMod.logger.info("NightPlan cancelled for " + clanName);
    }

    // =========================================================================
    // Tick
    // =========================================================================

    private void update(World world) {
        EntityLeaderBase leader = findLeader(world);

        // First tick: enable combat mode and announce
        if (!started) {
            started = true;
            activateCombatMode(world);
            announce(world, leader, "Night is upon us. Hold your positions!", TextFormatting.RED);
            IntelligentMobsMod.logger.info("NightPlan: combat mode active for " + clanName);
        }

        // Dawn check — hand off to DayPlan
        if (world.isDaytime()) {
            announce(world, leader, "Dawn breaks. Resume your duties.", TextFormatting.GREEN);
            deactivateCombatMode(world);
            finish();
            DayPlan.startDefaultPlan(clan, world);
        }

        // TODO: implement full night behaviour
        //   - Issue patrol / defend orders based on day outcome
        //   - React to nearby threats (ghouls, enemy clans)
        //   - Manage retreat if casualties are high
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    /**
     * Enable all combat modifiers on every loaded soldier in the clan.
     */
    private void activateCombatMode(World world) {
        Set<UUID> soldierUUIDs = new HashSet<>(clan.getSoldiers());
        int count = 0;
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase && soldierUUIDs.contains(e.getUniqueID())) {
                EntitySoldierBase s = (EntitySoldierBase) e;
                s.setHordeMode(true);
                s.setWeaponDrawn(true);
                count++;
            }
        }
        IntelligentMobsMod.logger.info("NightPlan: activated combat mode for " + count + " soldiers in " + clanName);
    }

    private void deactivateCombatMode(World world) {
        Set<UUID> soldierUUIDs = new HashSet<>(clan.getSoldiers());
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase && soldierUUIDs.contains(e.getUniqueID())) {
                ((EntitySoldierBase) e).setWeaponDrawn(false);
            }
        }
    }

    private void finish() {
        ACTIVE_PLANS.remove(clanName);
        IntelligentMobsMod.logger.info("NightPlan finished for " + clanName);
    }

    private EntityLeaderBase findLeader(World world) {
        UUID leaderUUID = clan.getLeaderUUID();
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntityLeaderBase && e.getUniqueID().equals(leaderUUID))
                return (EntityLeaderBase) e;
        }
        return null;
    }

    private void announce(World world, EntityLeaderBase leader, String message, TextFormatting color) {
        String full = color + "[" + clanName + " Leader]: " + TextFormatting.WHITE + message;
        TextComponentString text = new TextComponentString(full);
        for (EntityPlayer player : world.playerEntities) {
            if (leader == null || player.getDistance(leader) <= 64.0) {
                player.sendMessage(text);
            }
        }
    }
}
