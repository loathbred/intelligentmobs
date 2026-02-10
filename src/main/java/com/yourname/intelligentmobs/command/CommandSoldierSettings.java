package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Command to toggle soldier settings for a clan
 * Usage: /soldiersettings <clan_name> <setting> <true|false>
 * Settings: hordemode, avoidclumping, guardformation
 */
public class CommandSoldierSettings extends CommandBase {

    @Override
    public String getName() {
        return "soldiersettings";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/soldiersettings <clan_name> <setting> <true|false>\n" +
               "Settings: hordemode, avoidclumping, guardformation, pathfindwater";
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 3) {
            sender.sendMessage(new TextComponentString("Usage: " + getUsage(sender)));
            return;
        }

        String clanName = args[0];
        String setting = args[1].toLowerCase();
        boolean value;

        try {
            value = Boolean.parseBoolean(args[2]);
        } catch (Exception e) {
            sender.sendMessage(new TextComponentString("Invalid value. Use 'true' or 'false'"));
            return;
        }

        // Get clan
        World world = sender.getEntityWorld();
        ClanManager manager = ClanManager.get(world);
        Clan clan = manager.getClan(clanName);

        if (clan == null) {
            sender.sendMessage(new TextComponentString("Clan not found: " + clanName));
            return;
        }

        // Apply setting to all soldiers in clan
        int updatedCount = 0;
        List<Entity> entityList = new ArrayList<>(world.loadedEntityList);
        for (Entity entity : entityList) {
            if (entity instanceof EntitySoldierBase) {
                EntitySoldierBase soldier = (EntitySoldierBase) entity;
                if (clanName.equals(soldier.getClanName())) {
                    switch (setting) {
                        case "hordemode":
                            soldier.setHordeMode(value);
                            updatedCount++;
                            break;
                        case "avoidclumping":
                            soldier.setAvoidClumping(value);
                            updatedCount++;
                            break;
                        case "guardformation":
                            soldier.setGuardLeaderFormation(value);
                            updatedCount++;
                            break;
                        case "pathfindwater":
                            soldier.setPathfindThroughWater(value);
                            updatedCount++;
                            break;
                        default:
                            sender.sendMessage(new TextComponentString("Unknown setting: " + setting));
                            sender.sendMessage(new TextComponentString("Available: hordemode, avoidclumping, guardformation, pathfindwater"));
                            return;
                    }
                }
            }
        }

        sender.sendMessage(new TextComponentString(
            "Updated " + updatedCount + " soldiers in clan " + clanName +
            ": " + setting + " = " + value
        ));
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2; // OP level 2 required
    }
}
