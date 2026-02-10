package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.handler.ClanManager;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

/**
 * Command to modify clan resources
 * Usage: /clanresource <clan_name> <add|set|remove> <resource_type> <amount>
 */
public class CommandClanResource extends CommandBase {

    @Override
    public String getName() {
        return "clanresource";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/clanresource <clan_name> <add|set|remove> <resource_type> <amount>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2; // OP level 2
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 4) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /clanresource <clan_name> <add|set|remove> <resource_type> <amount>"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Resource types: wood, stone, iron, gold, food, bone, rotten_flesh"));
            return;
        }

        String clanName = args[0];
        String operation = args[1].toLowerCase();
        String resourceType = args[2].toLowerCase();
        int amount;

        try {
            amount = Integer.parseInt(args[3]);
        } catch (NumberFormatException e) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Amount must be a valid number"));
            return;
        }

        // Validate operation
        if (!operation.equals("add") && !operation.equals("set") && !operation.equals("remove")) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Operation must be 'add', 'set', or 'remove'"));
            return;
        }

        // Get clan
        World world = sender.getEntityWorld();
        ClanManager manager = ClanManager.get(world);
        Clan clan = manager.getClan(clanName);
        if (clan == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Clan '" + clanName + "' not found"));
            return;
        }

        // Get current value
        int currentValue = getResourceValue(clan, resourceType);
        if (currentValue == -1) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Unknown resource type: " + resourceType));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Valid types: wood, stone, iron, gold, food, bone, rotten_flesh"));
            return;
        }

        // Calculate new value
        int newValue;
        switch (operation) {
            case "add":
                newValue = currentValue + amount;
                break;
            case "remove":
                newValue = Math.max(0, currentValue - amount); // Don't go below 0
                break;
            case "set":
                newValue = Math.max(0, amount); // Don't allow negative values
                break;
            default:
                return;
        }

        // Set new value
        setResourceValue(clan, resourceType, newValue);

        // Send confirmation
        sender.sendMessage(new TextComponentString(
            TextFormatting.GREEN + "Clan '" + clanName + "' " + resourceType + ": " +
            TextFormatting.YELLOW + currentValue + TextFormatting.WHITE + " -> " +
            TextFormatting.YELLOW + newValue
        ));
    }

    /**
     * Get resource value from clan
     */
    private int getResourceValue(Clan clan, String resourceType) {
        switch (resourceType) {
            case "wood":
                return clan.getResource(Clan.RESOURCE_WOOD);
            case "stone":
                return clan.getResource(Clan.RESOURCE_STONE);
            case "iron":
                return clan.getResource(Clan.RESOURCE_IRON);
            case "gold":
                return clan.getResource(Clan.RESOURCE_GOLD);
            case "food":
                return clan.getResource(Clan.RESOURCE_FOOD);
            case "bone":
                return clan.getResource(Clan.RESOURCE_BONE);
            case "rotten_flesh":
                return clan.getResource(Clan.RESOURCE_ROTTEN_FLESH);
            default:
                return -1; // Unknown resource
        }
    }

    /**
     * Set resource value in clan
     */
    private void setResourceValue(Clan clan, String resourceType, int value) {
        switch (resourceType) {
            case "wood":
                clan.setResource(Clan.RESOURCE_WOOD, value);
                break;
            case "stone":
                clan.setResource(Clan.RESOURCE_STONE, value);
                break;
            case "iron":
                clan.setResource(Clan.RESOURCE_IRON, value);
                break;
            case "gold":
                clan.setResource(Clan.RESOURCE_GOLD, value);
                break;
            case "food":
                clan.setResource(Clan.RESOURCE_FOOD, value);
                break;
            case "bone":
                clan.setResource(Clan.RESOURCE_BONE, value);
                break;
            case "rotten_flesh":
                clan.setResource(Clan.RESOURCE_ROTTEN_FLESH, value);
                break;
        }
    }
}
