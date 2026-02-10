package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.handler.ClanManager;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.handler.NightSettingsHandler;
import com.yourname.intelligentmobs.handler.SwordEquipmentHandler;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Debug command to manually trigger night settings for a specific clan
 * Usage: /nightorders <clan_name> <enable|disable>
 */
public class CommandNightOrders extends CommandBase {

    @Override
    public String getName() {
        return "nightorders";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/nightorders <clan_name> <enable|disable>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2; // OP level 2
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 2) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /nightorders <clan_name> <enable|disable>"));
            return;
        }

        String clanName = args[0];
        String mode = args[1].toLowerCase();

        if (!mode.equals("enable") && !mode.equals("disable")) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Mode must be 'enable' or 'disable'"));
            return;
        }

        boolean enable = mode.equals("enable");

        World world = sender.getEntityWorld();

        // Get clan
        ClanManager manager = ClanManager.get(world);
        Clan clan = manager.getClan(clanName);
        if (clan == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Clan '" + clanName + "' not found"));
            return;
        }

        // Apply night settings
        applyNightSettings(world, clan, enable);

        String status = enable ? "enabled" : "disabled";
        sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "Night orders " + status + " for clan '" + clanName + "'"));
    }

    private void applyNightSettings(World world, Clan clan, boolean enable) {
        // Find all soldiers and leader for this clan
        List<Entity> entityList = new ArrayList<>(world.loadedEntityList);

        for (Entity entity : entityList) {
            if (entity instanceof EntitySoldierBase) {
                EntitySoldierBase soldier = (EntitySoldierBase) entity;
                if (clan.getClanName().equals(soldier.getClanName())) {
                    soldier.setHordeMode(enable);
                    soldier.setAvoidClumping(enable);
                    soldier.setGuardLeaderFormation(enable);
                    soldier.setPathfindThroughWater(!enable); // Disable water pathfinding at night
                }
            } else if (entity instanceof EntityLeaderBase) {
                EntityLeaderBase leader = (EntityLeaderBase) entity;
                if (clan.getClanName().equals(leader.getClanName())) {
                    leader.setGuardMode(enable);

                    // Equip weapon if enabling night mode
                    if (enable && leader.getWeapon() == null) {
                        SwordEquipmentHandler.equipLeader(world, clan);
                    }
                }
            }
        }
    }
}
