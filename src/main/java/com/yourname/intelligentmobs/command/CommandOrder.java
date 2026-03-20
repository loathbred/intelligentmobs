package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import com.yourname.intelligentmobs.handler.SwordEquipmentHandler;
import com.yourname.intelligentmobs.order.ExploreOrder;
import com.yourname.intelligentmobs.order.GetWoodOrder;
import com.yourname.intelligentmobs.order.Order;
import com.yourname.intelligentmobs.order.ReturnOrder;
import net.minecraft.block.Block;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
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
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  digshaft <depth> <x|here> <y|here> <z|here> <direction> <soldier_count>"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  scout - Scan 80-block radius for trees, villages, and settlements"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  explore - Leader wanders 50 blocks then scouts the area"));
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Examples:"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  /order Clan_1 return 1       (return soldier 1)"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  /order Clan_1 return all     (return all soldiers)"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  /order Clan_1 getwood 2      (2 soldiers gather wood)"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  /order Clan_1 equipswords    (equip all soldiers with swords)"));
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  /order Clan_1 digshaft 30 here here here north 4"));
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

                // Cancel active day plans
                com.yourname.intelligentmobs.order.DayPlan.cancelPlan(clanName, world);
                com.yourname.intelligentmobs.order.Day0Plan.cancel(clanName, world);

                // Cancel all active orders for this clan
                List<Order> existingOrders = ACTIVE_ORDERS.get(clanName);
                int cancelledBefore = 0;
                if (existingOrders != null && !existingOrders.isEmpty()) {
                    for (Order existingOrder : existingOrders) {
                        existingOrder.cancelOrder();
                        cancelledBefore++;
                    }
                    existingOrders.clear();
                }

                // Clear all soldier tasks
                for (UUID soldierUUID : clan.getSoldiers()) {
                    com.yourname.intelligentmobs.task.SingleBlockTask.removeTask(soldierUUID);
                }

                if (cancelledBefore > 0) {
                    sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Cancelled " + cancelledBefore + " active order(s) and day plan"));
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

            case "digshaft":
                // Usage: /order <clan> digshaft <depth> <x|here> <y|here> <z|here> <direction> <soldier_count>
                if (args.length < 7) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Usage: /order <clan> digshaft <depth> <x|here> <y|here> <z|here> <direction> <soldier_count>"));
                    sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Use 'here' for coordinates to use sender position"));
                    sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Example: /order MyClan digshaft 30 here here here north 4"));
                    return;
                }

                try {
                    int depth = parseInt(args[2], 1, 100);

                    // Parse coordinates with "here" support
                    net.minecraft.util.math.BlockPos senderPos = sender.getPosition();
                    int x = args[3].equalsIgnoreCase("here") ? senderPos.getX() : parseInt(args[3]);
                    int y = args[4].equalsIgnoreCase("here") ? senderPos.getY() : parseInt(args[4], 1, 255);
                    int z = args[5].equalsIgnoreCase("here") ? senderPos.getZ() : parseInt(args[5]);

                    net.minecraft.util.EnumFacing direction = parseDirection(args[6]);
                    int soldierCountShaft = parseInt(args[7], 1, 20);

                    net.minecraft.util.math.BlockPos startPos = new net.minecraft.util.math.BlockPos(x, y, z);

                    // Find available soldiers
                    List<UUID> availableSoldiers = new ArrayList<>();
                    for (UUID soldierUUID : clan.getSoldiers()) {
                        if (availableSoldiers.size() >= soldierCountShaft) break;

                        if (com.yourname.intelligentmobs.task.SingleBlockTask.getTaskForSoldier(soldierUUID) == null) {
                            for (net.minecraft.entity.Entity entity : world.loadedEntityList) {
                                if (entity.getUniqueID().equals(soldierUUID) && entity instanceof com.yourname.intelligentmobs.entity.EntitySoldierBase) {
                                    availableSoldiers.add(soldierUUID);
                                    break;
                                }
                            }
                        }
                    }

                    if (availableSoldiers.isEmpty()) {
                        sender.sendMessage(new TextComponentString(TextFormatting.RED + "No available soldiers in clan " + clanName));
                        return;
                    }

                    // Create shaft project
                    com.yourname.intelligentmobs.task.ShaftProject project = new com.yourname.intelligentmobs.task.ShaftProject(
                        world, clan, startPos, direction, depth, availableSoldiers
                    );

                    // Assign tasks to soldiers
                    for (UUID soldierUUID : availableSoldiers) {
                        com.yourname.intelligentmobs.task.ShaftDigTask task = new com.yourname.intelligentmobs.task.ShaftDigTask(project.getProjectId(), soldierUUID);
                        com.yourname.intelligentmobs.task.SingleBlockTask.assignTask(soldierUUID, task);
                    }

                    sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "Shaft digging started!"));
                    sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Soldiers: " + availableSoldiers.size() + ", Depth: " + depth + ", Direction: " + direction.getName()));
                    sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Position: " + x + ", " + y + ", " + z));
                    return; // Return early, don't treat as order

                } catch (NumberFormatException e) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid number format!"));
                    return;
                } catch (CommandException e) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + e.getMessage()));
                    return;
                }

            case "scout": {
                // Find leader entity for scan center
                EntityLeaderBase scoutLeader = null;
                for (Entity entity : world.loadedEntityList) {
                    if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                        scoutLeader = (EntityLeaderBase) entity;
                        break;
                    }
                }
                if (scoutLeader == null) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Leader not found in loaded area!"));
                    return;
                }

                BlockPos center = scoutLeader.getPosition();
                int cx = center.getX(), cy = center.getY(), cz = center.getZ();
                int radius = 80, yRange = 10;

                // Scan entities: one AABB call covers the whole area
                AxisAlignedBB scanBB = new AxisAlignedBB(
                    cx - radius, cy - yRange, cz - radius,
                    cx + radius, cy + yRange, cz + radius);
                List<EntityVillager> villagers = world.getEntitiesWithinAABB(EntityVillager.class, scanBB);
                int villagerCount = villagers.size();
                long villageSumX = 0, villageSumZ = 0;
                for (EntityVillager v : villagers) {
                    villageSumX += (int) v.posX;
                    villageSumZ += (int) v.posZ;
                }

                // Tree / village / base accumulators
                int treeCount = 0; long treeSumX = 0, treeSumZ = 0;
                int doorCount  = 0; long doorSumX  = 0, doorSumZ  = 0;
                int baseCount  = 0; long baseSumX  = 0, baseSumZ  = 0;

                // Y section range (each ExtendedBlockStorage covers 16 blocks)
                int yMin = Math.max(0,   cy - yRange);
                int yMax = Math.min(255, cy + yRange);
                int secMin = yMin >> 4;
                int secMax = yMax >> 4;

                // Outer loop: one chunk lookup per 16×16 area instead of per block
                int chunkXMin = (cx - radius) >> 4;
                int chunkXMax = (cx + radius) >> 4;
                int chunkZMin = (cz - radius) >> 4;
                int chunkZMax = (cz + radius) >> 4;

                for (int chunkX = chunkXMin; chunkX <= chunkXMax; chunkX++) {
                    for (int chunkZ = chunkZMin; chunkZ <= chunkZMax; chunkZ++) {
                        // getLoadedChunk returns null if the chunk isn't in memory —
                        // never force-generates, so no surprise chunk loads at scan edges
                        Chunk chunk = world.getChunkProvider().getLoadedChunk(chunkX, chunkZ);
                        if (chunk == null) continue;

                        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();

                        // Clamp column bounds to this chunk and the requested radius
                        int xStart = Math.max(chunkX << 4, cx - radius);
                        int xEnd   = Math.min((chunkX << 4) + 15, cx + radius);
                        int zStart = Math.max(chunkZ << 4, cz - radius);
                        int zEnd   = Math.min((chunkZ << 4) + 15, cz + radius);

                        for (int x = xStart; x <= xEnd; x += 3) {
                            for (int z = zStart; z <= zEnd; z += 3) {
                                // Inner loop: skip entire 16-block Y sections that are all air
                                for (int sec = secMin; sec <= secMax; sec++) {
                                    if (sec >= sections.length || sections[sec] == null) continue;
                                    int ySecMin = Math.max(yMin, sec << 4);
                                    int ySecMax = Math.min(yMax, (sec << 4) + 15);

                                    for (int y = ySecMin; y <= ySecMax; y++) {
                                        Block block = chunk.getBlockState(x, y, z).getBlock();

                                        if (block == Blocks.LOG || block == Blocks.LOG2) {
                                            // Check straight up for leaves — trees always have
                                            // leaves above the trunk; a player-placed log won't
                                            boolean hasLeaves = false;
                                            for (int ly = y + 1; ly <= Math.min(255, y + 10); ly++) {
                                                Block above = chunk.getBlockState(x, ly, z).getBlock();
                                                if (above == Blocks.LEAVES || above == Blocks.LEAVES2) {
                                                    hasLeaves = true;
                                                    break;
                                                }
                                            }
                                            if (hasLeaves) {
                                                treeCount++;
                                                treeSumX += x;
                                                treeSumZ += z;
                                            }
                                        } else if (block instanceof net.minecraft.block.BlockDoor) {
                                            doorCount++;
                                            doorSumX += x;
                                            doorSumZ += z;
                                        } else if (block == Blocks.CHEST || block == Blocks.FURNACE
                                                || block == Blocks.LIT_FURNACE
                                                || block == Blocks.CRAFTING_TABLE
                                                || block == Blocks.BED) {
                                            baseCount++;
                                            baseSumX += x;
                                            baseSumZ += z;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                boolean hasVillage = villagerCount >= 2 || doorCount >= 4;

                // Record findings in clan location memory and build announcement
                List<String> findings = new ArrayList<>();

                if (treeCount >= 3) {
                    BlockPos treePos = new BlockPos((int)(treeSumX / treeCount), cy, (int)(treeSumZ / treeCount));
                    clan.setLocationMemory("trees", treePos);
                    findings.add("trees to the " + getDirection(cx, cz, treePos.getX(), treePos.getZ()));
                }

                if (hasVillage) {
                    BlockPos villagePos = villagerCount >= 2
                        ? new BlockPos((int)(villageSumX / villagerCount), cy, (int)(villageSumZ / villagerCount))
                        : new BlockPos((int)(doorSumX / doorCount), cy, (int)(doorSumZ / doorCount));
                    clan.setLocationMemory("village", villagePos);
                    findings.add("a village to the " + getDirection(cx, cz, villagePos.getX(), villagePos.getZ()));
                }

                if (!hasVillage && baseCount >= 2) {
                    BlockPos basePos = new BlockPos((int)(baseSumX / baseCount), cy, (int)(baseSumZ / baseCount));
                    clan.setLocationMemory("base", basePos);
                    findings.add("a settlement to the " + getDirection(cx, cz, basePos.getX(), basePos.getZ()));
                }

                // Leader announces to nearby players
                String announcement = findings.isEmpty()
                    ? "I see nothing of note nearby."
                    : "I see: " + String.join(", ", findings) + ".";
                String scoutMsg = TextFormatting.GOLD + "[" + clan.getClanName() + " Leader] "
                    + TextFormatting.WHITE + announcement;
                for (EntityPlayer player : world.playerEntities) {
                    if (player.getDistance(scoutLeader) <= 64.0) {
                        player.sendMessage(new TextComponentString(scoutMsg));
                    }
                }

                sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "Scout complete. "
                    + (findings.isEmpty() ? "Nothing found." : "Found: " + String.join(", ", findings))));
                return;
            }

            case "followminers":
                // Find the active shaft project for this clan
                com.yourname.intelligentmobs.task.ShaftProject shaftProj = null;
                for (com.yourname.intelligentmobs.task.ShaftProject p :
                        com.yourname.intelligentmobs.task.ShaftProject.getAllProjects()) {
                    if (p.getClan() != null && p.getClan().getClanName().equals(clanName)) {
                        shaftProj = p;
                        break;
                    }
                }
                if (shaftProj == null) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "No active shaft project for clan " + clanName));
                    return;
                }
                if (shaftProj.getWaypoints().isEmpty()) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "Shaft has no waypoints yet (not deep enough to have turned)"));
                    return;
                }

                // Find the deepest active miner Y
                double deepestMinerY = Double.MAX_VALUE;
                for (UUID minerUUID : shaftProj.getSoldierUUIDs()) {
                    for (Entity ent : world.loadedEntityList) {
                        if (ent.getUniqueID().equals(minerUUID)) {
                            if (ent.posY < deepestMinerY) deepestMinerY = ent.posY;
                            break;
                        }
                    }
                }
                if (deepestMinerY == Double.MAX_VALUE) {
                    sender.sendMessage(new TextComponentString(TextFormatting.RED + "No miners found in loaded chunks"));
                    return;
                }

                // Find the shallowest waypoint that is within 10 blocks above the deepest miner
                net.minecraft.util.math.BlockPos followTarget = null;
                for (net.minecraft.util.math.BlockPos wp : shaftProj.getWaypoints()) {
                    if (wp.getY() >= deepestMinerY - 10) {
                        if (followTarget == null || wp.getY() < followTarget.getY()) followTarget = wp;
                    }
                }
                // Fallback: use shallowest waypoint if all are below the miner threshold
                if (followTarget == null) followTarget = shaftProj.getWaypoints().get(0);

                // Send leader down
                int followCount = 0;
                for (Entity ent : world.loadedEntityList) {
                    if (ent.getUniqueID().equals(clan.getLeaderUUID()) && ent instanceof EntityLeaderBase) {
                        com.yourname.intelligentmobs.task.SingleBlockTask gotoTask =
                            new com.yourname.intelligentmobs.task.SingleBlockTask(
                                followTarget, null, null, false, 0, 0, -1, 0,
                                com.yourname.intelligentmobs.task.SingleBlockTask.TASK_TYPE_GOTO);
                        com.yourname.intelligentmobs.task.SingleBlockTask.assignTask(ent.getUniqueID(), gotoTask);
                        followCount++;
                        break;
                    }
                }
                // Send non-mining soldiers down
                java.util.Set<UUID> minerUUIDs = new java.util.HashSet<>(shaftProj.getSoldierUUIDs());
                for (UUID soldierUUID : clan.getSoldiers()) {
                    if (minerUUIDs.contains(soldierUUID)) continue;
                    com.yourname.intelligentmobs.task.SingleBlockTask gotoTask =
                        new com.yourname.intelligentmobs.task.SingleBlockTask(
                            followTarget, null, null, false, 0, 0, -1, 0,
                            com.yourname.intelligentmobs.task.SingleBlockTask.TASK_TYPE_GOTO);
                    com.yourname.intelligentmobs.task.SingleBlockTask.assignTask(soldierUUID, gotoTask);
                    followCount++;
                }
                sender.sendMessage(new TextComponentString(TextFormatting.GREEN.toString() +
                    followCount + " entity/entities heading to shaft waypoint at Y=" + followTarget.getY() +
                    " (within 10 blocks of deepest miner at Y=" + (int) deepestMinerY + ")"));
                return;

            case "explore":
                order = new ExploreOrder(orderID, clan);
                soldierCount = 0;
                break;

            default:
                sender.sendMessage(new TextComponentString(TextFormatting.RED + "Unknown order type: " + orderType));
                sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "Valid types: return, getwood, gatherplants, equipswords, digshaft, followminers, scout, explore"));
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
            case "explore":
                orderDescription = "I will explore the surrounding terrain.";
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

    /**
     * Returns a compass direction string from (fromX, fromZ) toward (toX, toZ).
     * Minecraft: North=-Z, South=+Z, East=+X, West=-X
     */
    private static String getDirection(int fromX, int fromZ, int toX, int toZ) {
        int dx = toX - fromX;
        int dz = toZ - fromZ;
        if (Math.abs(dx) < 5 && Math.abs(dz) < 5) return "here";
        // atan2(dx, -dz): 0°=North, 90°=East, 180°=South, 270°=West
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        if (angle < 0) angle += 360.0;
        if (angle < 22.5 || angle >= 337.5) return "the north";
        if (angle < 67.5)  return "the northeast";
        if (angle < 112.5) return "the east";
        if (angle < 157.5) return "the southeast";
        if (angle < 202.5) return "the south";
        if (angle < 247.5) return "the southwest";
        if (angle < 292.5) return "the west";
        return "the northwest";
    }

    /**
     * Parse facing direction from string
     */
    private static net.minecraft.util.EnumFacing parseDirection(String direction) throws CommandException {
        switch (direction.toLowerCase()) {
            case "north":
                return net.minecraft.util.EnumFacing.NORTH;
            case "south":
                return net.minecraft.util.EnumFacing.SOUTH;
            case "east":
                return net.minecraft.util.EnumFacing.EAST;
            case "west":
                return net.minecraft.util.EnumFacing.WEST;
            default:
                throw new CommandException("Invalid direction: " + direction +
                    " (must be north, south, east, or west)");
        }
    }
}
