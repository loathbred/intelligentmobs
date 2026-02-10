package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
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

/**
 * Command to toggle guard mode for a clan leader
 * Usage: /leaderguardmode <clan_name> <true|false>
 * When enabled, leader periodically calls soldiers to return (they can attack while moving back)
 */
public class CommandLeaderGuardMode extends CommandBase {

    @Override
    public String getName() {
        return "leaderguardmode";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/leaderguardmode <clan_name> <true|false>";
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 2) {
            sender.sendMessage(new TextComponentString("Usage: " + getUsage(sender)));
            return;
        }

        String clanName = args[0];
        boolean value;

        try {
            value = Boolean.parseBoolean(args[1]);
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

        // Find and update leader
        EntityLeaderBase leader = null;
        List<Entity> entityList = new ArrayList<>(world.loadedEntityList);
        for (Entity entity : entityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                leader = (EntityLeaderBase) entity;
                break;
            }
        }

        if (leader == null) {
            sender.sendMessage(new TextComponentString("Leader not found for clan: " + clanName));
            return;
        }

        leader.setGuardMode(value);

        sender.sendMessage(new TextComponentString(
            "Leader " + clanName + " guard mode: " + (value ? "ENABLED" : "DISABLED") +
            (value ? " (soldiers will return to leader periodically and can attack while moving)" : "")
        ));
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2; // OP level 2 required
    }
}
