package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

public class CommandDebugLeader extends CommandBase {

    @Override
    public String getName() {
        return "debugleader";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/debugleader <clan> pathfind <x> <y> <z> | here";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 2) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /debugleader <clan> <action> [args...]"));
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Actions:"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  orders - Show all active orders for this clan"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  pathfind <x> <y> <z> - Make leader pathfind to coordinates"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  pathfind here - Make leader pathfind to your position"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  stop - Stop current pathfinding"));
            return;
        }

        String clanName = args[0];
        String action = args[1].toLowerCase();

        World world = sender.getEntityWorld();
        ClanManager manager = ClanManager.get(world);
        Clan clan = manager.getClan(clanName);

        if (clan == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Clan not found: " + clanName));
            return;
        }

        // Find leader
        EntityLeaderBase leader = null;
        for (Entity entity : world.loadedEntityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                leader = (EntityLeaderBase) entity;
                break;
            }
        }

        if (leader == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Leader not found in loaded chunks!"));
            return;
        }

        switch (action) {
            case "orders": {
                java.util.List<com.yourname.intelligentmobs.order.Order> orders =
                    CommandOrder.ACTIVE_ORDERS.get(clanName);

                sender.sendMessage(new TextComponentString(
                    TextFormatting.GOLD + "=== Active Orders for " + clanName + " ==="
                ));

                if (orders == null || orders.isEmpty()) {
                    sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  No active orders"));
                } else {
                    for (com.yourname.intelligentmobs.order.Order order : orders) {
                        String status = order.isComplete() ? TextFormatting.GREEN + "COMPLETE" : TextFormatting.YELLOW + "ACTIVE";
                        sender.sendMessage(new TextComponentString(
                            TextFormatting.WHITE + "  " + order.getOrderID() +
                            " [" + status + TextFormatting.WHITE + "] " +
                            TextFormatting.GRAY + "Priority: " + order.getPriority() +
                            ", Soldiers: " + order.getAssignedSoldiers().size()
                        ));
                    }
                }

                // Show day plan status
                com.yourname.intelligentmobs.order.DayPlan dayPlan =
                    com.yourname.intelligentmobs.order.DayPlan.getActivePlan(clanName);
                if (dayPlan != null) {
                    sender.sendMessage(new TextComponentString(
                        TextFormatting.AQUA + "--- Day Plan ---"
                    ));
                    sender.sendMessage(new TextComponentString(
                        TextFormatting.GRAY + "  Step: " + (dayPlan.getCurrentStep() + 1) + "/" + dayPlan.getTotalSteps()
                    ));
                    sender.sendMessage(new TextComponentString(
                        TextFormatting.GRAY + "  Time remaining: " + (dayPlan.getTimeRemaining() / 20) + "s"
                    ));
                    sender.sendMessage(new TextComponentString(
                        TextFormatting.GRAY + "  Current: " + dayPlan.getCurrentStepDescription()
                    ));
                } else {
                    sender.sendMessage(new TextComponentString(
                        TextFormatting.GRAY + "  No active day plan"
                    ));
                }

                // Show soldier task summary
                int busySoldiers = 0;
                int idleSoldiers = 0;
                for (java.util.UUID soldierUUID : clan.getSoldiers()) {
                    if (com.yourname.intelligentmobs.task.SingleBlockTask.getTaskForSoldier(soldierUUID) != null) {
                        busySoldiers++;
                    } else {
                        idleSoldiers++;
                    }
                }
                sender.sendMessage(new TextComponentString(
                    TextFormatting.WHITE + "  Soldiers: " + TextFormatting.GREEN + busySoldiers + " busy" +
                    TextFormatting.WHITE + ", " + TextFormatting.GRAY + idleSoldiers + " idle"
                ));
                break;
            }

            case "pathfind":
                if (args.length < 3) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /debugleader <clan> pathfind <x> <y> <z> | here"));
                    return;
                }

                int x, y, z;
                BlockPos targetPos;

                // Check if "here" option
                if (args[2].equalsIgnoreCase("here")) {
                    if (sender instanceof net.minecraft.entity.player.EntityPlayer) {
                        net.minecraft.entity.player.EntityPlayer player = (net.minecraft.entity.player.EntityPlayer) sender;
                        BlockPos playerPos = player.getPosition();
                        x = playerPos.getX();
                        y = playerPos.getY();
                        z = playerPos.getZ();
                        targetPos = playerPos;
                    } else {
                        sender.sendMessage(new TextComponentString(TextFormatting.RED + "Only players can use 'here' option!"));
                        return;
                    }
                } else {
                    // Parse coordinates
                    if (args.length < 5) {
                        sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /debugleader <clan> pathfind <x> <y> <z>"));
                        return;
                    }

                    try {
                        x = Integer.parseInt(args[2]);
                        y = Integer.parseInt(args[3]);
                        z = Integer.parseInt(args[4]);
                        targetPos = new BlockPos(x, y, z);
                    } catch (NumberFormatException e) {
                        sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid coordinates!"));
                        return;
                    }
                }

                // Use the debug pathfinding AI task (supports checkpoint system)
                leader.getDebugPathfindingAI().startPathfinding(targetPos);

                BlockPos leaderPos = leader.getPosition();
                double distance = leaderPos.getDistance(x, y, z);
                boolean usesCheckpoints = distance > 40.0;

                sender.sendMessage(new TextComponentString(
                    TextFormatting.GREEN + "Leader pathfinding started!"
                ));
                sender.sendMessage(new TextComponentString(
                    TextFormatting.GRAY + "  From: " + leaderPos
                ));
                sender.sendMessage(new TextComponentString(
                    TextFormatting.GRAY + "  To: " + targetPos
                ));
                sender.sendMessage(new TextComponentString(
                    TextFormatting.GRAY + "  Distance: " + String.format("%.1f", distance) + " blocks"
                ));
                sender.sendMessage(new TextComponentString(
                    TextFormatting.YELLOW + "  Checkpoint system: " + (usesCheckpoints ? "ENABLED" : "DISABLED")
                ));
                sender.sendMessage(new TextComponentString(
                    TextFormatting.YELLOW + "  Debug pathfinding AI: ACTIVE (clears attack target)"
                ));

                IntelligentMobsMod.logger.info(
                    "Debug: Leader of " + clanName + " pathfinding to " + targetPos +
                    " (distance: " + String.format("%.1f", distance) + ", checkpoints: " + usesCheckpoints + ")"
                );
                break;

            case "stop":
                leader.getDebugPathfindingAI().stopPathfinding();
                sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Leader debug pathfinding stopped"));
                break;

            default:
                sender.sendMessage(new TextComponentString(TextFormatting.RED + "Unknown action: " + action));
                sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Valid actions: orders, pathfind, stop"));
                break;
        }
    }
}
