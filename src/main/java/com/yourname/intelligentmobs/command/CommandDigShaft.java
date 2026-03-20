package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import com.yourname.intelligentmobs.task.ShaftDigTask;
import com.yourname.intelligentmobs.task.ShaftProject;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Command: /digshaft <clan_name> <depth> <x> <y> <z> <direction> <soldier_count>
 *
 * Starts a shaft digging project with multiple soldiers from specified clan
 * Direction: north, south, east, west
 * Soldiers dig a 4-block tall staircase descending into the ground
 */
public class CommandDigShaft extends CommandBase {

    @Override
    public String getName() {
        return "digshaft";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/digshaft <clan_name> <depth> <x> <y> <z> <direction> <soldier_count>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2; // OP level 2
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 7) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Usage: /digshaft <clan_name> <depth> <x> <y> <z> <direction> <soldier_count>"
            ));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "Example: /digshaft MyClan 30 100 64 200 north 4"
            ));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "Direction: north, south, east, west"
            ));
            return;
        }

        World world = sender.getEntityWorld();

        try {
            // Parse parameters
            String clanName = args[0];
            int depth = parseInt(args[1], 1, 100);
            int x = parseInt(args[2]);
            int y = parseInt(args[3], 1, 255);
            int z = parseInt(args[4]);
            EnumFacing direction = parseFacing(args[5]);
            int soldierCount = parseInt(args[6], 1, 20);

            BlockPos startPos = new BlockPos(x, y, z);

            // Get clan by name
            ClanManager manager = ClanManager.get(world);
            Clan clan = manager.getClan(clanName);
            if (clan == null) {
                sender.sendMessage(new TextComponentString(
                    TextFormatting.RED + "Clan '" + clanName + "' not found!"
                ));
                return;
            }

            // Find available soldiers
            List<UUID> availableSoldiers = findAvailableSoldiers(world, clan, soldierCount);

            if (availableSoldiers.isEmpty()) {
                sender.sendMessage(new TextComponentString(
                    TextFormatting.RED + "No available soldiers found in clan " + clan.getClanName()
                ));
                return;
            }

            if (availableSoldiers.size() < soldierCount) {
                sender.sendMessage(new TextComponentString(
                    TextFormatting.YELLOW + "Warning: Only found " + availableSoldiers.size() +
                    " available soldiers (requested " + soldierCount + ")"
                ));
            }

            // Create shaft project
            ShaftProject project = new ShaftProject(world, clan, startPos, direction,
                depth, availableSoldiers);

            // Assign tasks to soldiers
            for (UUID soldierUUID : availableSoldiers) {
                ShaftDigTask task = new ShaftDigTask(project.getProjectId(), soldierUUID);
                SingleBlockTask.assignTask(soldierUUID, task);
            }

            sender.sendMessage(new TextComponentString(
                TextFormatting.GREEN + "Shaft digging started!"
            ));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "Clan: " + clan.getClanName()
            ));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "Soldiers: " + availableSoldiers.size()
            ));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "Target depth: " + depth + " steps"
            ));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "Direction: " + direction.getName()
            ));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "Starting position: " + x + ", " + y + ", " + z
            ));

            IntelligentMobsMod.logger.info("Shaft digging started at " + startPos +
                " with " + availableSoldiers.size() + " soldiers from clan " + clan.getClanName());

        } catch (NumberFormatException e) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Invalid number format: " + e.getMessage()
            ));
        } catch (Exception e) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Error: " + e.getMessage()
            ));
            IntelligentMobsMod.logger.error("Error in /digshaft command", e);
        }
    }

    /**
     * Parse facing direction from string
     */
    private EnumFacing parseFacing(String direction) throws CommandException {
        switch (direction.toLowerCase()) {
            case "north":
                return EnumFacing.NORTH;
            case "south":
                return EnumFacing.SOUTH;
            case "east":
                return EnumFacing.EAST;
            case "west":
                return EnumFacing.WEST;
            default:
                throw new CommandException("Invalid direction: " + direction +
                    " (must be north, south, east, or west)");
        }
    }

    /**
     * Find available soldiers (not currently working)
     */
    private List<UUID> findAvailableSoldiers(World world, Clan clan, int maxCount) {
        List<UUID> available = new ArrayList<>();

        for (UUID soldierUUID : clan.getSoldiers()) {
            if (available.size() >= maxCount) {
                break;
            }

            // Check if soldier has no active task
            if (SingleBlockTask.getTaskForSoldier(soldierUUID) == null) {
                // Verify soldier entity exists and is loaded
                for (Entity entity : world.loadedEntityList) {
                    if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                        available.add(soldierUUID);
                        break;
                    }
                }
            }
        }

        return available;
    }
}
