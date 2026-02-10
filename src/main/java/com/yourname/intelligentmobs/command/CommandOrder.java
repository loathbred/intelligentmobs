package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import com.yourname.intelligentmobs.handler.SwordEquipmentHandler;
import com.yourname.intelligentmobs.order.GetWoodOrder;
import com.yourname.intelligentmobs.order.Order;
import com.yourname.intelligentmobs.order.ReturnOrder;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CommandOrder extends CommandBase {
    // Track active orders (in a real implementation, this should be in a manager class)
    public static final Map<String, List<Order>> ACTIVE_ORDERS = new HashMap<>();
    private static int nextOrderID = 1;

    @Override
    public String getName() {
        return "order";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/order <clan> <type> [args...]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 2) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /order <clan> <type> [args...]"));
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Types:"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  return <soldier_id | all> - Return soldier(s) to leader"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  getwood <allotted_soldiers> - Gather wood in 50x50 radius"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  equipswords - Equip soldiers with swords based on resources"));
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Examples:"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  /order Clan_1 return 1       (return soldier 1)"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  /order Clan_1 return all     (return all soldiers)"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  /order Clan_1 getwood 2      (2 soldiers gather wood)"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  /order Clan_1 equipswords    (equip all soldiers with swords)"));
            return;
        }

        String clanName = args[0];
        String orderType = args[1].toLowerCase();

        World world = sender.getEntityWorld();
        ClanManager manager = ClanManager.get(world);
        Clan clan = manager.getClan(clanName);

        if (clan == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Clan not found: " + clanName));
            return;
        }

        String orderID = clanName + "_Order_" + (nextOrderID++);
        Order order = null;
        int soldierCount = 0;

        switch (orderType) {
            case "return":
                if (args.length < 3) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /order <clan> return <soldier_id | all>"));
                    return;
                }

                List<Integer> soldierIDsToReturn = new ArrayList<>();

                if (args[2].equalsIgnoreCase("all")) {
                    // Return all soldiers - get all soldier IDs
                    for (UUID soldierUUID : clan.getSoldiers()) {
                        // Find soldier entity to get its ID
                        for (net.minecraft.entity.Entity entity : world.loadedEntityList) {
                            if (entity.getUniqueID().equals(soldierUUID) && entity instanceof com.yourname.intelligentmobs.entity.EntitySoldierBase) {
                                com.yourname.intelligentmobs.entity.EntitySoldierBase soldier = (com.yourname.intelligentmobs.entity.EntitySoldierBase) entity;
                                soldierIDsToReturn.add(soldier.getSoldierID());
                                break;
                            }
                        }
                    }
                } else {
                    // Return specific soldier
                    try {
                        int soldierID = Integer.parseInt(args[2]);
                        soldierIDsToReturn.add(soldierID);
                    } catch (NumberFormatException e) {
                        sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid soldier ID! Use a number or 'all'"));
                        return;
                    }
                }

                if (soldierIDsToReturn.isEmpty()) {
                    sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "No soldiers found to return"));
                    return;
                }

                order = new ReturnOrder(orderID, clan, soldierIDsToReturn);
                soldierCount = soldierIDsToReturn.size();
                break;

            case "getwood":
                if (args.length < 3) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /order <clan> getwood <allotted_soldiers>"));
                    return;
                }

                int allottedSoldiers;
                try {
                    allottedSoldiers = Integer.parseInt(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid soldier count!"));
                    return;
                }

                if (allottedSoldiers > clan.getSoldiers().size()) {
                    sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Warning: Requested " + allottedSoldiers + " soldiers, but only " + clan.getSoldiers().size() + " available"));
                    allottedSoldiers = clan.getSoldiers().size();
                }

                order = new GetWoodOrder(orderID, clan, allottedSoldiers);
                soldierCount = allottedSoldiers;
                break;

            case "equipswords":
                // This is not treated as a regular order - execute immediately
                int equippedCount = SwordEquipmentHandler.equipSoldiers(world, clan);

                if (equippedCount == 0) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Failed to equip soldiers!"));
                    sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Wood swords: Need " + clan.getSoldiers().size() * 4 + " wood (have " + clan.getResource(Clan.RESOURCE_WOOD) + ")"));
                    sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Stone swords: Need " + clan.getSoldiers().size() * 4 + " stone + " + clan.getSoldiers().size() + " wood"));
                    sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "(have " + clan.getResource(Clan.RESOURCE_STONE) + " stone, " + clan.getResource(Clan.RESOURCE_WOOD) + " wood)"));
                    return;
                }

                sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "Equipped " + equippedCount + " soldiers with swords!"));
                sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Remaining - Wood: " + clan.getResource(Clan.RESOURCE_WOOD) + ", Stone: " + clan.getResource(Clan.RESOURCE_STONE)));
                return; // Return early, don't treat as order

            default:
                sender.sendMessage(new TextComponentString(TextFormatting.RED + "Unknown order type: " + orderType));
                sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Valid types: return, getwood, equipswords"));
                return;
        }

        // Cancel lower priority orders
        if (!ACTIVE_ORDERS.containsKey(clanName)) {
            ACTIVE_ORDERS.put(clanName, new ArrayList<>());
        }

        List<Order> activeOrders = ACTIVE_ORDERS.get(clanName);
        int cancelledCount = 0;

        // Remove orders with lower or equal priority
        List<Order> ordersToCancel = new ArrayList<>();
        for (Order activeOrder : activeOrders) {
            if (activeOrder.getPriority() <= order.getPriority()) {
                ordersToCancel.add(activeOrder);
            }
        }

        for (Order toCancel : ordersToCancel) {
            toCancel.cancelOrder();
            activeOrders.remove(toCancel);
            cancelledCount++;
        }

        if (cancelledCount > 0) {
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Cancelled " + cancelledCount + " lower priority order(s)"));
        }

        // Initialize and register new order
        order.initializeOrder(world);
        activeOrders.add(order);

        // Leader announces the order in chat
        announceOrder(world, clan, orderType, soldierCount);

        sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "Order issued: " + orderID));
        sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Type: " + orderType + ", Soldiers: " + soldierCount + ", Priority: " + order.getPriority()));
    }

    /**
     * Called periodically to update all active orders
     */
    public static void updateAllOrders(World world) {
        List<String> clansToRemove = new ArrayList<>();

        for (Map.Entry<String, List<Order>> entry : ACTIVE_ORDERS.entrySet()) {
            String clanName = entry.getKey();
            List<Order> orders = entry.getValue();

            orders.removeIf(order -> {
                if (order.isComplete()) {
                    return true;
                }
                order.updateOrder(world);
                return order.isComplete();
            });

            if (orders.isEmpty()) {
                clansToRemove.add(clanName);
            }
        }

        clansToRemove.forEach(ACTIVE_ORDERS::remove);
    }

    /**
     * Have leader announce order in chat to nearby players
     */
    private static void announceOrder(World world, Clan clan, String orderType, int soldierCount) {
        // Find leader entity
        EntityLeaderBase leader = null;
        List<Entity> entityList = new ArrayList<>(world.loadedEntityList);
        for (Entity entity : entityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                leader = (EntityLeaderBase) entity;
                break;
            }
        }

        if (leader == null) {
            return; // Leader not loaded, skip announcement
        }

        // Format order description
        String orderDescription;
        switch (orderType.toLowerCase()) {
            case "return":
                orderDescription = "Return to base!";
                break;
            case "getwood":
                orderDescription = "Gather wood from the trees!";
                break;
            case "equipswords":
                orderDescription = "Equip your weapons!";
                break;
            default:
                orderDescription = "Execute order: " + orderType;
                break;
        }

        // Create announcement message
        String message = TextFormatting.GOLD + "[" + clan.getClanName() + " Leader] " +
                        TextFormatting.WHITE + orderDescription +
                        TextFormatting.GRAY + " (" + soldierCount + " soldiers)";

        // Send to nearby players (within 64 blocks)
        for (EntityPlayer player : world.playerEntities) {
            if (player.getDistance(leader) <= 64.0) {
                player.sendMessage(new TextComponentString(message));
            }
        }
    }
}
