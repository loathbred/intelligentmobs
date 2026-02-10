package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.block.Block;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.UUID;

public class CommandTask extends CommandBase {

    @Override
    public String getName() {
        return "task";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/task <clan> <soldier_id> break <x> <y> <z> <expected_block> <target_block> [resource <id> <change>] [alert <condition_id> <parameter>]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 7) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /task <clan> <soldier_id> break <x> <y> <z> <expected_block> <target_block> [resource <id> <change>] [alert <condition_id> <parameter>]"));
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Example: /task Clan_1 1 break 100 64 200 any minecraft:stone"));
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "With resources: /task Clan_1 1 break 100 64 200 minecraft:log minecraft:air resource 1 4"));
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "With alert: /task Clan_1 1 break 100 64 200 minecraft:dirt minecraft:stone alert 1 10"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Use 'any' for expected_block to skip validation"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Resource IDs: 0=Food, 1=Wood, 2=Stone, 3=Iron, 4=Gold"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Alert condition 1 = player radius check"));
            return;
        }

        String clanName = args[0];
        int soldierID;
        try {
            soldierID = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid soldier ID!"));
            return;
        }

        if (!args[2].equals("break")) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Unknown task type. Use 'break'"));
            return;
        }

        int x, y, z;
        try {
            x = Integer.parseInt(args[3]);
            y = Integer.parseInt(args[4]);
            z = Integer.parseInt(args[5]);
        } catch (NumberFormatException e) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid coordinates!"));
            return;
        }

        // Parse expected block and target block
        Block expectedBlock = null;
        Block targetBlock = null;

        if (args.length == 7) {
            // Old format: /task <clan> <soldier> break <x> <y> <z> <target_block>
            // No expected block validation
            String targetBlockName = args[6];
            targetBlock = Block.getBlockFromName(targetBlockName);
            if (targetBlock == null) {
                sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid block: " + targetBlockName));
                return;
            }
        } else {
            // New format: /task <clan> <soldier> break <x> <y> <z> <expected> <target> [alert ...]
            String expectedBlockName = args[6];
            String targetBlockName = args[7];

            // Parse expected block (can be "any" to skip)
            if (!expectedBlockName.equalsIgnoreCase("any")) {
                expectedBlock = Block.getBlockFromName(expectedBlockName);
                if (expectedBlock == null) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid expected block: " + expectedBlockName));
                    return;
                }
            }

            // Parse target block
            targetBlock = Block.getBlockFromName(targetBlockName);
            if (targetBlock == null) {
                sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid target block: " + targetBlockName));
                return;
            }
        }

        // Parse resource parameters if present
        int resourceID = -1;
        int resourceChange = 0;
        int currentArgIndex = 8;

        if (args.length > currentArgIndex && args[currentArgIndex].equalsIgnoreCase("resource")) {
            if (args.length >= currentArgIndex + 3) {
                try {
                    resourceID = Integer.parseInt(args[currentArgIndex + 1]);
                    resourceChange = Integer.parseInt(args[currentArgIndex + 2]);
                    currentArgIndex += 3;
                } catch (NumberFormatException e) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid resource parameters!"));
                    return;
                }
            } else {
                sender.sendMessage(new TextComponentString(TextFormatting.RED + "Resource requires: resource <id> <change>"));
                return;
            }
        }

        // Parse alert parameters if present
        boolean alert = false;
        int conditionId = 0;
        int conditionParameter = 0;

        if (args.length > currentArgIndex && args[currentArgIndex].equalsIgnoreCase("alert")) {
            if (args.length >= currentArgIndex + 3) {
                alert = true;
                try {
                    conditionId = Integer.parseInt(args[currentArgIndex + 1]);
                    conditionParameter = Integer.parseInt(args[currentArgIndex + 2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid alert parameters!"));
                    return;
                }
            } else {
                sender.sendMessage(new TextComponentString(TextFormatting.RED + "Alert requires: alert <condition_id> <parameter>"));
                return;
            }
        }

        World world = sender.getEntityWorld();
        ClanManager manager = ClanManager.get(world);
        Clan clan = manager.getClan(clanName);

        if (clan == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Clan not found: " + clanName));
            return;
        }

        EntitySoldierBase targetSoldier = null;
        for (UUID soldierUUID : clan.getSoldiers()) {
            for (Entity entity : world.loadedEntityList) {
                if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                    EntitySoldierBase soldier = (EntitySoldierBase) entity;
                    if (soldier.getSoldierID() == soldierID) {
                        targetSoldier = soldier;
                        break;
                    }
                }
            }
            if (targetSoldier != null) break;
        }

        if (targetSoldier == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Soldier " + soldierID + " not found in " + clanName));
            return;
        }

        BlockPos targetPos = new BlockPos(x, y, z);
        SingleBlockTask task = new SingleBlockTask(targetPos, expectedBlock, targetBlock, alert, conditionId, conditionParameter, resourceID, resourceChange);
        SingleBlockTask.assignTask(targetSoldier.getUniqueID(), task);

        sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "Assigned task to " + clanName + " Soldier " + soldierID));
        String expectedStr = (expectedBlock != null) ? expectedBlock.getLocalizedName() : "any";
        sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Position: (" + x + ", " + y + ", " + z + ")"));
        sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Expected: " + expectedStr + " -> Target: " + targetBlock.getLocalizedName()));
        if (resourceID >= 0) {
            sender.sendMessage(new TextComponentString(TextFormatting.AQUA + "Resource: +" + resourceChange + " of type " + resourceID));
        }
        if (alert) {
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Alert enabled (Condition " + conditionId + ", Parameter " + conditionParameter + ")"));
        }
    }
}
