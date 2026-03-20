package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public class CommandClan extends CommandBase {

    @Override
    public String getName() {
        return "clan";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/clan <list|info|tp> [clan_name]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /clan <list|info|tp> [clan_name]"));
            return;
        }

        World world = sender.getEntityWorld();
        ClanManager manager = ClanManager.get(world);

        switch (args[0].toLowerCase()) {
            case "list":
                listClans(sender, manager);
                break;
            case "info":
                if (args.length < 2) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /clan info <clan_name>"));
                    return;
                }
                showClanInfo(sender, manager, args[1]);
                break;
            case "tp":
                if (!(sender instanceof EntityPlayer)) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Only players can teleport!"));
                    return;
                }
                if (args.length < 2) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /clan tp <clan_name>"));
                    return;
                }
                teleportToLeader(sender, manager, world, args[1]);
                break;
            default:
                sender.sendMessage(new TextComponentString(TextFormatting.RED + "Unknown subcommand. Use: list, info, or tp"));
                break;
        }
    }

    private void listClans(ICommandSender sender, ClanManager manager) {
        Collection<Clan> clans = manager.getAllClans();
        
        if (clans.isEmpty()) {
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "No clans exist."));
            return;
        }

        sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "=== Active Clans ==="));
        for (Clan clan : clans) {
            String info = TextFormatting.AQUA + clan.getClanName() + 
                         TextFormatting.WHITE + " - Race: " + TextFormatting.GOLD + clan.getRace() +
                         TextFormatting.WHITE + " - Population: " + TextFormatting.YELLOW + clan.getPopulation();
            sender.sendMessage(new TextComponentString(info));
        }
    }

    private void showClanInfo(ICommandSender sender, ClanManager manager, String clanName) {
        Clan clan = manager.getClan(clanName);
        
        if (clan == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Clan not found: " + clanName));
            return;
        }

        sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "=== " + clan.getClanName() + " ==="));
        sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Race: " + TextFormatting.GOLD + clan.getRace()));
        sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Population: " + TextFormatting.YELLOW + clan.getPopulation()));

        // Show resources
        sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Resources:"));
        sender.sendMessage(new TextComponentString(
            TextFormatting.GRAY + "  Food: " + TextFormatting.YELLOW + clan.getResource(Clan.RESOURCE_FOOD) +
            TextFormatting.GRAY + " | Wood: " + TextFormatting.YELLOW + clan.getResource(Clan.RESOURCE_WOOD) +
            TextFormatting.GRAY + " | Stone: " + TextFormatting.YELLOW + clan.getResource(Clan.RESOURCE_STONE)
        ));
        sender.sendMessage(new TextComponentString(
            TextFormatting.GRAY + "  Iron: " + TextFormatting.YELLOW + clan.getResource(Clan.RESOURCE_IRON) +
            TextFormatting.GRAY + " | Gold: " + TextFormatting.YELLOW + clan.getResource(Clan.RESOURCE_GOLD) +
            TextFormatting.GRAY + " | Bone: " + TextFormatting.YELLOW + clan.getResource(Clan.RESOURCE_BONE) +
            TextFormatting.GRAY + " | Flesh: " + TextFormatting.YELLOW + clan.getResource(Clan.RESOURCE_ROTTEN_FLESH) +
            TextFormatting.GRAY + " | Herbs: " + TextFormatting.YELLOW + clan.getResource(Clan.RESOURCE_HERBS)
        ));

        sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Player Affinity: " +
            (clan.getPlayerAffinity() >= 0 ? TextFormatting.GREEN : TextFormatting.RED) + clan.getPlayerAffinity()));
        sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Worshiped God: " + TextFormatting.LIGHT_PURPLE + clan.getWorshipedGod()));
        sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Specialization: " + TextFormatting.AQUA + clan.getSpecialization()));
        sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Hat Level: " + TextFormatting.GOLD + clan.getHatLevel()));
        sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Unlocked Tech: " + TextFormatting.YELLOW + clan.getUnlockedTechnology().size()));
        sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Inventory Items: " + TextFormatting.YELLOW + clan.getInventory().size()));
        sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Tasks Remaining: " + TextFormatting.YELLOW + clan.getTaskQueue().size()));
        
        if (clan.getBaseLocation() != null) {
            BlockPos base = clan.getBaseLocation();
            sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Base: " + TextFormatting.AQUA + 
                "X:" + base.getX() + " Y:" + base.getY() + " Z:" + base.getZ()));
        } else {
            sender.sendMessage(new TextComponentString(TextFormatting.WHITE + "Base: " + TextFormatting.GRAY + "Not set"));
        }
    }

    private void teleportToLeader(ICommandSender sender, ClanManager manager, World world, String clanName) {
        Clan clan = manager.getClan(clanName);
        
        if (clan == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Clan not found: " + clanName));
            return;
        }

        UUID leaderUUID = clan.getLeaderUUID();
        Entity leader = null;
        
        for (Entity entity : world.loadedEntityList) {
            if (entity.getUniqueID().equals(leaderUUID)) {
                leader = entity;
                break;
            }
        }

        if (leader == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Leader not found in loaded chunks!"));
            return;
        }

        EntityPlayer player = (EntityPlayer) sender;
        player.setPositionAndUpdate(leader.posX, leader.posY, leader.posZ);
        sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "Teleported to " + clanName + " leader!"));
    }
}
