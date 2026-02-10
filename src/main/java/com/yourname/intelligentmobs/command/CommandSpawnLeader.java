package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.IntelligentMobsMod;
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

public class CommandSpawnLeader extends CommandBase {

    @Override
    public String getName() {
        return "spawnleader";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/spawnleader <clan_name>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (!(sender instanceof EntityPlayer)) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Only players can use this command!"));
            return;
        }

        // Check for clan name argument
        if (args.length < 1) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /spawnleader <clan_name>"));
            return;
        }

        String clanName = args[0];
        EntityPlayer player = (EntityPlayer) sender;
        World world = player.world;
        BlockPos playerPos = player.getPosition();

        ClanManager manager = ClanManager.get(world);

        // Check if clan name already exists
        if (manager.getClan(clanName) != null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Clan name '" + clanName + "' already exists!"));
            return;
        }

        // Spawn leader
        EntityZombieLeader leader = new EntityZombieLeader(world);
        leader.setLocationAndAngles(
            playerPos.getX() + 2,
            playerPos.getY(),
            playerPos.getZ(),
            player.rotationYaw,
            0.0F
        );
        world.spawnEntity(leader);

        Clan clan = manager.createClan(leader.getUniqueID(), "zombie", clanName);
        if (clan == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Failed to create clan (max leaders reached?)"));
            leader.setDead();
            return;
        }

        leader.setClanName(clan.getClanName());
        leader.equipHelmet();

        // Spawn 2 captains (IDs 0-1)
        EntityZombieSoldier[] captains = new EntityZombieSoldier[2];
        for (int i = 0; i < 2; i++) {
            double angle = (Math.PI * 2 * i) / 2.0;
            double distance = 3.0;
            double offsetX = Math.cos(angle) * distance;
            double offsetZ = Math.sin(angle) * distance;

            BlockPos captainPos = playerPos.add(offsetX + 2, 0, offsetZ);

            EntityZombieSoldier captain = new EntityZombieSoldier(world);
            captain.setLocationAndAngles(
                captainPos.getX() + 0.5,
                captainPos.getY(),
                captainPos.getZ() + 0.5,
                player.rotationYaw,
                0.0F
            );

            world.spawnEntity(captain);
            captain.assignToClan(clan.getClanName(), i);
            captain.setCaptain(true);

            captains[i] = captain;
        }

        // Spawn 4 regular soldiers (IDs 2-5)
        for (int i = 2; i < 6; i++) {
            double angle = (Math.PI * 2 * (i - 2)) / 4.0;
            double distance = 5.0; // Further out than captains
            double offsetX = Math.cos(angle) * distance;
            double offsetZ = Math.sin(angle) * distance;

            BlockPos soldierPos = playerPos.add(offsetX + 2, 0, offsetZ);

            EntityZombieSoldier soldier = new EntityZombieSoldier(world);
            soldier.setLocationAndAngles(
                soldierPos.getX() + 0.5,
                soldierPos.getY(),
                soldierPos.getZ() + 0.5,
                player.rotationYaw,
                0.0F
            );

            world.spawnEntity(soldier);
            soldier.assignToClan(clan.getClanName(), i);

            // Assign to captain: soldiers 2-3 → captain 0, soldiers 4-5 → captain 1
            int captainID = (i < 4) ? 0 : 1;
            EntityZombieSoldier captain = captains[captainID];

            soldier.setCaptainUUID(captain.getUniqueID());
            captain.addSquadSoldier(soldier.getUniqueID());

            // Regular soldiers get leather helmets
            ItemStack helmet = new ItemStack(Items.LEATHER_HELMET);
            if (!helmet.hasTagCompound()) {
                helmet.setTagCompound(new NBTTagCompound());
            }
            helmet.getTagCompound().setBoolean("Unbreakable", true);
            soldier.setItemStackToSlot(EntityEquipmentSlot.HEAD, helmet);
        }

        sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "Spawned clan '" + clanName + "' with 1 leader, 2 captains, and 4 soldiers!"));
        IntelligentMobsMod.logger.info("Spawned clan '" + clanName + "' via command");
    }
}
