package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.*;
import com.yourname.intelligentmobs.handler.ClanManager;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

public class CommandSpawnSoldier extends CommandBase {

    @Override
    public String getName() {
        return "spawnsoldier";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/spawnsoldier <clan_name>";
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

        if (args.length < 1) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /spawnsoldier <clan_name>"));
            return;
        }

        EntityPlayer player = (EntityPlayer) sender;
        World world = player.world;
        String clanName = args[0];

        ClanManager manager = ClanManager.get(world);
        Clan clan = manager.getClan(clanName);

        if (clan == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Clan not found: " + clanName));
            return;
        }

        BlockPos playerPos = player.getPosition();
        String race = clan.getRace();

        EntitySoldierBase soldier = createSoldierByRace(world, race);
        if (soldier == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Failed to create soldier for race: " + race));
            return;
        }

        soldier.setLocationAndAngles(
            playerPos.getX() + 2,
            playerPos.getY(),
            playerPos.getZ(),
            player.rotationYaw,
            0.0F
        );

        world.spawnEntity(soldier);

        int newSoldierID = clan.getSoldiers().size() + 1;
        soldier.assignToClan(clanName, newSoldierID);

        ItemStack helmet = new ItemStack(Items.LEATHER_HELMET);
        if (!helmet.hasTagCompound()) {
            helmet.setTagCompound(new NBTTagCompound());
        }
        helmet.getTagCompound().setBoolean("Unbreakable", true);
        soldier.setItemStackToSlot(EntityEquipmentSlot.HEAD, helmet);

        sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "Spawned " + clanName + " Soldier " + newSoldierID + "!"));
    }

    private EntitySoldierBase createSoldierByRace(World world, String race) {
        switch (race.toLowerCase()) {
            case "zombie":
                return new EntityZombieSoldier(world);
            case "husk":
                return new EntityHuskSoldier(world);
            case "skeleton":
                return new EntitySkeletonSoldier(world);
            case "stray":
                return new EntityStraySoldier(world);
            default:
                return new EntityZombieSoldier(world);
        }
    }
}
