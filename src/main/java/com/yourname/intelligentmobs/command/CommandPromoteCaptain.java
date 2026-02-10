package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * Command to promote a soldier to captain
 * Usage: /promotecaptain <clan_name> <soldier_id>
 */
public class CommandPromoteCaptain extends CommandBase {

    @Override
    public String getName() {
        return "promotecaptain";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/promotecaptain <clan_name> <soldier_id>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (!(sender instanceof EntityPlayer)) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "This command can only be used by a player!"));
            return;
        }

        if (args.length < 2) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /promotecaptain <clan_name> <soldier_id>"));
            return;
        }

        EntityPlayer player = (EntityPlayer) sender;
        World world = player.world;
        String clanName = args[0];
        int soldierID;

        try {
            soldierID = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid soldier ID: " + args[1]));
            return;
        }

        // Get clan
        ClanManager manager = ClanManager.get(world);
        Clan clan = manager.getClan(clanName);

        if (clan == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Clan not found: " + clanName));
            return;
        }

        // Find soldier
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
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Soldier not found: " + clanName + " Soldier " + soldierID));
            return;
        }

        // Promote to captain
        if (targetSoldier.isCaptain()) {
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + clanName + " Soldier " + soldierID + " is already a captain!"));
            return;
        }

        targetSoldier.setCaptain(true);

        // Auto-assign unsquadded soldiers to this new captain
        int assignedCount = autoAssignUnsquaddedSoldiers(world, clan, targetSoldier);

        sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "Promoted " + clanName + " Soldier " + soldierID + " to Captain!"));
        if (assignedCount > 0) {
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  Automatically assigned " + assignedCount + " unsquadded soldier(s) to this captain"));
        }
    }

    /**
     * Automatically assign unsquadded soldiers to a newly promoted captain
     * Returns the number of soldiers assigned
     */
    private int autoAssignUnsquaddedSoldiers(World world, Clan clan, EntitySoldierBase newCaptain) {
        int assignedCount = 0;

        // Find all soldiers in the clan that don't have a captain
        for (UUID soldierUUID : clan.getSoldiers()) {
            for (Entity entity : world.loadedEntityList) {
                if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                    EntitySoldierBase soldier = (EntitySoldierBase) entity;

                    // Skip captains and soldiers that already have a captain
                    if (soldier.isCaptain() || soldier.getCaptainUUID() != null) {
                        continue;
                    }

                    // Assign soldier to new captain
                    soldier.setCaptainUUID(newCaptain.getUniqueID());
                    newCaptain.addSquadSoldier(soldier.getUniqueID());
                    assignedCount++;
                    break;
                }
            }
        }

        return assignedCount;
    }
}
