package com.yourname.intelligentmobs.command;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import com.yourname.intelligentmobs.task.ShaftProject;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

/**
 * /debug — unified debug and testing commands.
 *
 * Subcommands:
 *   /debug leader <clan> orders              — show active orders and day plan
 *   /debug leader <clan> pathfind <x> <y> <z>
 *   /debug leader <clan> pathfind here       — make leader pathfind to a position
 *   /debug leader <clan> stop                — stop leader debug pathfinding
 *   /debug marktrees <clan>                  — replace logs near leader with colored glass per tree
 */
public class CommandDebug extends CommandBase {

    @Override
    public String getName() { return "debug"; }

    @Override
    public int getRequiredPermissionLevel() { return 2; }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/debug <leader|marktrees|state> <clan> [args...]";
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 1) {
            printHelp(sender);
            return;
        }

        // Shorthand: /debug <clan> leaderorders
        if (args.length == 2 && args[1].equalsIgnoreCase("leaderorders")) {
            doLeaderOrdersGui(sender, args[0]);
            return;
        }

        switch (args[0].toLowerCase()) {
            case "leader":    doLeader(sender, args);    break;
            case "marktrees": doMarkTrees(sender, args); break;
            case "digshaft":  doDigShaft(sender, args);  break;
            case "state":     doState(sender, args);     break;
            default:
                sender.sendMessage(new TextComponentString(
                    TextFormatting.RED + "Unknown subcommand: " + args[0]));
                printHelp(sender);
        }
    }

    // -------------------------------------------------------------------------
    // /debug leader <clan> <orders|pathfind|stop>
    // -------------------------------------------------------------------------

    private void doLeader(ICommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Usage: /debug leader <clan> <orders|pathfind|stop> [args...]"));
            return;
        }

        String clanName = args[1];
        String action   = args[2].toLowerCase();
        World  world    = sender.getEntityWorld();

        Clan clan = ClanManager.get(world).getClan(clanName);
        if (clan == null) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Clan not found: " + clanName));
            return;
        }

        EntityLeaderBase leader = findLeader(clan, world);
        if (leader == null) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Leader not found in loaded chunks!"));
            return;
        }

        switch (action) {
            case "orders":   leaderOrders(sender, clan, clanName);  break;
            case "pathfind": leaderPathfind(sender, leader, clanName, args); break;
            case "stop":     leaderStop(sender, leader);             break;
            default:
                sender.sendMessage(new TextComponentString(
                    TextFormatting.RED + "Unknown action: " + action +
                    " — valid: orders, pathfind, stop"));
        }
    }

    private void leaderOrders(ICommandSender sender, Clan clan, String clanName) {
        java.util.List<com.yourname.intelligentmobs.order.Order> orders =
            CommandOrder.ACTIVE_ORDERS.get(clanName);

        sender.sendMessage(new TextComponentString(
            TextFormatting.GOLD + "=== Active Orders for " + clanName + " ==="));

        if (orders == null || orders.isEmpty()) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "  No active orders"));
        } else {
            for (com.yourname.intelligentmobs.order.Order order : orders) {
                String status = order.isComplete()
                    ? TextFormatting.GREEN + "COMPLETE"
                    : TextFormatting.YELLOW + "ACTIVE";
                sender.sendMessage(new TextComponentString(
                    TextFormatting.WHITE + "  " + order.getOrderID() +
                    " [" + status + TextFormatting.WHITE + "] " +
                    TextFormatting.GRAY + "Priority: " + order.getPriority() +
                    ", Soldiers: " + order.getAssignedSoldiers().size()));
            }
        }

        com.yourname.intelligentmobs.order.DayPlan dayPlan =
            com.yourname.intelligentmobs.order.DayPlan.getActivePlan(clanName);
        if (dayPlan != null) {
            sender.sendMessage(new TextComponentString(TextFormatting.AQUA + "--- Day Plan ---"));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "  Step: " + (dayPlan.getCurrentStep() + 1) + "/" + dayPlan.getTotalSteps()));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "  Time remaining: " + (dayPlan.getTimeRemaining() / 20) + "s"));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "  Current: " + dayPlan.getCurrentStepDescription()));
        } else {
            sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  No active day plan"));
        }

        int busy = 0, idle = 0;
        for (java.util.UUID uuid : clan.getSoldiers()) {
            if (SingleBlockTask.getTaskForSoldier(uuid) != null) busy++; else idle++;
        }
        sender.sendMessage(new TextComponentString(
            TextFormatting.WHITE + "  Soldiers: " +
            TextFormatting.GREEN + busy + " busy" +
            TextFormatting.WHITE + ", " + TextFormatting.GRAY + idle + " idle"));
    }

    private void leaderPathfind(ICommandSender sender, EntityLeaderBase leader,
                                String clanName, String[] args) {
        // args: [leader, clan, pathfind, x|here, y, z]
        if (args.length < 4) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Usage: /debug leader <clan> pathfind <x> <y> <z> | here"));
            return;
        }

        BlockPos targetPos;
        if (args[3].equalsIgnoreCase("here")) {
            if (!(sender instanceof EntityPlayer)) {
                sender.sendMessage(new TextComponentString(
                    TextFormatting.RED + "Only players can use 'here'"));
                return;
            }
            targetPos = ((EntityPlayer) sender).getPosition();
        } else {
            if (args.length < 6) {
                sender.sendMessage(new TextComponentString(
                    TextFormatting.RED + "Usage: /debug leader <clan> pathfind <x> <y> <z>"));
                return;
            }
            try {
                targetPos = new BlockPos(
                    Integer.parseInt(args[3]),
                    Integer.parseInt(args[4]),
                    Integer.parseInt(args[5]));
            } catch (NumberFormatException e) {
                sender.sendMessage(new TextComponentString(
                    TextFormatting.RED + "Invalid coordinates"));
                return;
            }
        }

        leader.getDebugPathfindingAI().startPathfinding(targetPos);

        BlockPos from     = leader.getPosition();
        double   distance = from.getDistance(targetPos.getX(), targetPos.getY(), targetPos.getZ());

        sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "Leader pathfinding started!"));
        sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  From: " + from));
        sender.sendMessage(new TextComponentString(TextFormatting.GRAY + "  To: " + targetPos));
        sender.sendMessage(new TextComponentString(
            TextFormatting.GRAY + "  Distance: " + String.format("%.1f", distance) + " blocks"));
        sender.sendMessage(new TextComponentString(
            TextFormatting.YELLOW + "  Checkpoints: " + (distance > 40 ? "ENABLED" : "DISABLED")));

        IntelligentMobsMod.logger.info(
            "Debug: Leader of " + clanName + " pathfinding to " + targetPos);
    }

    private void leaderStop(ICommandSender sender, EntityLeaderBase leader) {
        leader.getDebugPathfindingAI().stopPathfinding();
        sender.sendMessage(new TextComponentString(
            TextFormatting.YELLOW + "Leader debug pathfinding stopped"));
    }

    // -------------------------------------------------------------------------
    // /debug <clan> leaderorders  — toggle battle map overlay
    // -------------------------------------------------------------------------

    private void doLeaderOrdersGui(ICommandSender sender, String clanName) {
        com.yourname.intelligentmobs.client.BattleMapOverlay.toggle(clanName);
        boolean on = clanName.equals(com.yourname.intelligentmobs.client.BattleMapOverlay.watchedClan);
        sender.sendMessage(new TextComponentString(
            (on ? TextFormatting.GREEN : TextFormatting.GRAY)
            + "Battle map overlay: " + (on ? "ON" : "OFF")
            + " [" + clanName + "]"));
    }

    // -------------------------------------------------------------------------
    // /debug marktrees <clan>
    // -------------------------------------------------------------------------

    private void doMarkTrees(ICommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Usage: /debug marktrees <clan>"));
            return;
        }

        String clanName = args[1];
        World  world    = sender.getEntityWorld();

        Clan clan = ClanManager.get(world).getClan(clanName);
        if (clan == null) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Clan not found: " + clanName));
            return;
        }

        // Use the leader's position as the scan center, or the first loaded soldier
        BlockPos center = null;
        EntityLeaderBase leader = findLeader(clan, world);
        if (leader != null) {
            center = leader.getPosition();
        } else {
            for (Entity e : world.loadedEntityList) {
                if (e instanceof EntitySoldierBase &&
                        clan.getSoldiers().contains(e.getUniqueID())) {
                    center = e.getPosition();
                    break;
                }
            }
        }

        if (center == null) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "No leader or soldier found in loaded chunks for " + clanName));
            return;
        }

        int treeCount = debugMarkTrees(world, center);

        if (treeCount == 0) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.YELLOW + "No logs found within " + 16 + " blocks of leader."));
        } else {
            sender.sendMessage(new TextComponentString(
                TextFormatting.GREEN + "Marked " + treeCount + " tree(s) with stained glass around " +
                clanName + " leader @ " + center));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "Each color = one tree. Break the glass to restore."));
        }
    }

    // -------------------------------------------------------------------------
    // /debug digshaft <clan> <depth> here <direction> <soldiers>
    //                OR <x> <y> <z> <direction> <soldiers>
    // -------------------------------------------------------------------------

    private void doDigShaft(ICommandSender sender, String[] args) {
        // Minimum: [digshaft, clan, depth, here, direction, soldiers] = 6
        if (args.length < 6) {
            printDigShaftUsage(sender);
            return;
        }

        String clanName = args[1];
        World  world    = sender.getEntityWorld();

        Clan clan = ClanManager.get(world).getClan(clanName);
        if (clan == null) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Clan not found: " + clanName));
            return;
        }

        int depth;
        try {
            depth = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid depth: " + args[2]));
            return;
        }

        BlockPos startPos;
        String dirArg;
        String soldiersArg;

        if (args[3].equalsIgnoreCase("here")) {
            // /debug digshaft <clan> <depth> here <direction> <soldiers>
            if (args.length != 6) { printDigShaftUsage(sender); return; }
            if (!(sender instanceof EntityPlayer)) {
                sender.sendMessage(new TextComponentString(TextFormatting.RED + "Only players can use 'here'"));
                return;
            }
            startPos    = ((EntityPlayer) sender).getPosition();
            dirArg      = args[4];
            soldiersArg = args[5];
        } else {
            // /debug digshaft <clan> <depth> <x> <y> <z> <direction> <soldiers>
            if (args.length != 8) { printDigShaftUsage(sender); return; }
            try {
                startPos = new BlockPos(
                    Integer.parseInt(args[3]),
                    Integer.parseInt(args[4]),
                    Integer.parseInt(args[5]));
            } catch (NumberFormatException e) {
                sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid coordinates"));
                return;
            }
            dirArg      = args[6];
            soldiersArg = args[7];
        }

        EnumFacing direction = parseFacingOrNull(dirArg);
        if (direction == null) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Invalid direction: " + dirArg + " (north/south/east/west)"));
            return;
        }

        int soldierCount;
        try {
            soldierCount = Integer.parseInt(soldiersArg);
        } catch (NumberFormatException e) {
            sender.sendMessage(new TextComponentString(TextFormatting.RED + "Invalid soldier count: " + soldiersArg));
            return;
        }

        int marked = ShaftProject.debugMarkShaft(world, startPos, direction, depth, soldierCount);

        if (marked == 0) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.YELLOW + "No blocks planned (columns blocked by holes/liquid?)."));
        } else {
            sender.sendMessage(new TextComponentString(
                TextFormatting.GREEN + "Marked " + marked + " blocks for " + soldierCount + " soldier(s)."));
            sender.sendMessage(new TextComponentString(
                TextFormatting.GRAY + "Solid glass = shaft. Glass pane = pre-scanned ore. Same color = same soldier."));
        }

        IntelligentMobsMod.logger.info("Debug: digshaft marked " + marked + " blocks at " + startPos +
            " depth=" + depth + " dir=" + direction.getName() + " soldiers=" + soldierCount);
    }

    private static void printDigShaftUsage(ICommandSender sender) {
        sender.sendMessage(new TextComponentString(
            TextFormatting.RED + "Usage: /debug digshaft <clan> <depth> here <direction> <soldiers>"));
        sender.sendMessage(new TextComponentString(
            TextFormatting.RED + "    or /debug digshaft <clan> <depth> <x> <y> <z> <direction> <soldiers>"));
    }

    private static EnumFacing parseFacingOrNull(String s) {
        switch (s.toLowerCase()) {
            case "north": return EnumFacing.NORTH;
            case "south": return EnumFacing.SOUTH;
            case "east":  return EnumFacing.EAST;
            case "west":  return EnumFacing.WEST;
            default:      return null;
        }
    }

    // -------------------------------------------------------------------------
    // /debug state <clan>  — dump full soldier state to server log
    // -------------------------------------------------------------------------

    private void doState(ICommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Usage: /debug state <clan>"));
            return;
        }

        String clanName = args[1];
        World  world    = sender.getEntityWorld();

        Clan clan = ClanManager.get(world).getClan(clanName);
        if (clan == null) {
            sender.sendMessage(new TextComponentString(
                TextFormatting.RED + "Clan not found: " + clanName));
            return;
        }

        IntelligentMobsMod.logger.info("========== /debug state " + clanName + " ==========");

        // Build a UUID→entity map for quick lookups
        java.util.Map<java.util.UUID, EntitySoldierBase> loaded = new java.util.HashMap<>();
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntitySoldierBase &&
                    clan.getSoldiers().contains(e.getUniqueID())) {
                loaded.put(e.getUniqueID(), (EntitySoldierBase) e);
            }
        }

        IntelligentMobsMod.logger.info("Clan: " + clanName +
            "  registered soldiers: " + clan.getSoldiers().size() +
            "  loaded: " + loaded.size());

        int idx = 0;
        for (java.util.UUID uuid : clan.getSoldiers()) {
            EntitySoldierBase s = loaded.get(uuid);
            String shortUUID = uuid.toString().substring(uuid.toString().length() - 8);

            if (s == null) {
                IntelligentMobsMod.logger.info("[" + idx + "] UUID=..." + shortUUID + " NOT LOADED");
                idx++;
                continue;
            }

            // --- Basic identity ---
            String role = s.isCaptain() ? "CAPTAIN" : "SOLDIER";
            String captainStr = "none";
            if (s.getCaptainUUID() != null) {
                String cShort = s.getCaptainUUID().toString();
                cShort = cShort.substring(cShort.length() - 8);
                EntitySoldierBase cap = loaded.get(s.getCaptainUUID());
                captainStr = "..." + cShort + (cap != null ? " (loaded)" : " (not loaded)");
            }

            // --- Position & navigator ---
            BlockPos pos = s.getPosition();
            net.minecraft.pathfinding.PathNavigate nav = s.getNavigator();
            boolean hasPath   = nav.getPath() != null && !nav.getPath().isFinished();
            boolean noProgress = nav.getPath() != null && nav.getPath().isFinished();

            // --- Task ---
            SingleBlockTask task = SingleBlockTask.getTaskForSoldier(uuid);
            String taskStr = "none";
            if (task != null) {
                String type = task.getTaskType() == SingleBlockTask.TASK_TYPE_GOTO    ? "GOTO"
                            : task.getTaskType() == SingleBlockTask.TASK_TYPE_TREE    ? "TREE"
                            : "BREAK";
                BlockPos tp = task.getPosition();
                taskStr = type + (tp != null ? "@" + tp : "@null") +
                          (task.isCompleted() ? " [DONE]" : "");
            }

            // --- Leader assignment ---
            com.yourname.intelligentmobs.battle.LeaderAction la = s.getLeaderAssignedAction();
            BlockPos lp = s.getLeaderAssignedPosition();
            String leaderStr = la != null ? la.toString() + (lp != null ? "@" + lp : "") : "none";

            // --- Force-return ---
            String frStr = s.isForceReturn()
                ? "YES target=" + s.getForceReturnTarget() : "no";

            // --- Squad (captains only) ---
            String squadStr = "";
            if (s.isCaptain()) {
                java.util.List<java.util.UUID> squad = s.getSquadSoldiers();
                squadStr = "  squad=" + (squad != null ? squad.size() : 0) + " soldiers";
            }

            IntelligentMobsMod.logger.info(
                "[" + idx + "] " + role + " ..." + shortUUID +
                "  pos=" + pos.getX() + "," + pos.getY() + "," + pos.getZ() +
                "  captain=" + captainStr +
                "  path=" + (hasPath ? "ACTIVE" : noProgress ? "FINISHED" : "NONE") +
                "  task=" + taskStr +
                "  leaderOrder=" + leaderStr +
                "  forceReturn=" + frStr +
                squadStr
            );

            idx++;
        }

        IntelligentMobsMod.logger.info("========== end state ==========");

        sender.sendMessage(new TextComponentString(
            TextFormatting.GREEN + "Dumped state of " + loaded.size() + "/" +
            clan.getSoldiers().size() + " soldiers to server log."));
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static EntityLeaderBase findLeader(Clan clan, World world) {
        for (Entity e : world.loadedEntityList) {
            if (e.getUniqueID().equals(clan.getLeaderUUID()) && e instanceof EntityLeaderBase) {
                return (EntityLeaderBase) e;
            }
        }
        return null;
    }

    private void printHelp(ICommandSender sender) {
        sender.sendMessage(new TextComponentString(
            TextFormatting.GOLD + "=== /debug subcommands ==="));
        sender.sendMessage(new TextComponentString(
            TextFormatting.YELLOW + "  /debug leader <clan> orders" +
            TextFormatting.GRAY  + " — show active orders, day plan, soldier task counts"));
        sender.sendMessage(new TextComponentString(
            TextFormatting.YELLOW + "  /debug leader <clan> pathfind <x> <y> <z>" +
            TextFormatting.GRAY  + " — make leader walk to coordinates"));
        sender.sendMessage(new TextComponentString(
            TextFormatting.YELLOW + "  /debug leader <clan> pathfind here" +
            TextFormatting.GRAY  + " — make leader walk to your position"));
        sender.sendMessage(new TextComponentString(
            TextFormatting.YELLOW + "  /debug leader <clan> stop" +
            TextFormatting.GRAY  + " — stop leader debug pathfinding"));
        sender.sendMessage(new TextComponentString(
            TextFormatting.YELLOW + "  /debug marktrees <clan>" +
            TextFormatting.GRAY  + " — replace logs near leader with colored glass (one color per tree)"));
        sender.sendMessage(new TextComponentString(
            TextFormatting.YELLOW + "  /debug digshaft <clan> <depth> here|<x y z> <direction> <soldiers>" +
            TextFormatting.GRAY  + " — preview shaft plan (solid glass=shaft, pane=ore, one color per soldier)"));
        sender.sendMessage(new TextComponentString(
            TextFormatting.YELLOW + "  /debug state <clan>" +
            TextFormatting.GRAY  + " — dump full soldier state (pos, task, path, leaderOrder, forceReturn) to server log"));
    }

    // -------------------------------------------------------------------------
    // Tree-marking debug utility (was EntityAIGatherWood.debugMarkTrees)
    // -------------------------------------------------------------------------

    private static int debugMarkTrees(World world, BlockPos center) {
        final int RADIUS = 16;
        java.util.List<BlockPos> allLogs = new java.util.ArrayList<>();
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int y = -4; y <= 4; y++) {
                for (int z = -RADIUS; z <= RADIUS; z++) {
                    BlockPos pos = center.add(x, y, z);
                    net.minecraft.block.Block b = world.getBlockState(pos).getBlock();
                    if (b == net.minecraft.init.Blocks.LOG || b == net.minecraft.init.Blocks.LOG2)
                        allLogs.add(pos);
                }
            }
        }
        if (allLogs.isEmpty()) return 0;

        // BFS group face-adjacent logs into trees
        java.util.Set<BlockPos> logSet = new java.util.HashSet<>(allLogs);
        java.util.Set<BlockPos> visited = new java.util.HashSet<>();
        java.util.List<java.util.List<BlockPos>> trees = new java.util.ArrayList<>();
        for (BlockPos start : allLogs) {
            if (visited.contains(start)) continue;
            java.util.List<BlockPos> tree = new java.util.ArrayList<>();
            java.util.Queue<BlockPos> queue = new java.util.LinkedList<>();
            queue.add(start); visited.add(start);
            while (!queue.isEmpty()) {
                BlockPos cur = queue.poll();
                tree.add(cur);
                for (BlockPos n : new BlockPos[]{cur.up(),cur.down(),cur.north(),cur.south(),cur.east(),cur.west()}) {
                    if (!visited.contains(n) && logSet.contains(n)) { visited.add(n); queue.add(n); }
                }
            }
            trees.add(tree);
        }

        net.minecraft.item.EnumDyeColor[] colors = net.minecraft.item.EnumDyeColor.values();
        for (int i = 0; i < trees.size(); i++) {
            net.minecraft.block.state.IBlockState glass = net.minecraft.init.Blocks.STAINED_GLASS
                .getDefaultState().withProperty(net.minecraft.block.BlockStainedGlass.COLOR, colors[i % colors.length]);
            for (BlockPos log : trees.get(i)) {
                net.minecraft.block.Block b = world.getBlockState(log).getBlock();
                if (b == net.minecraft.init.Blocks.LOG || b == net.minecraft.init.Blocks.LOG2)
                    world.setBlockState(log, glass, 3);
            }
        }
        return trees.size();
    }
}
