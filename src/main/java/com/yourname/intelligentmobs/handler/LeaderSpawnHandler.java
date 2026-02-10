package com.yourname.intelligentmobs.handler;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.*;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Mod.EventBusSubscriber(modid = IntelligentMobsMod.MODID)
public class LeaderSpawnHandler {
    private static final Random RANDOM = new Random();
    private static final int MIN_SPAWN_DISTANCE = 500;
    private static final int MIN_LEADER_DISTANCE = 1000;
    private static final int MAX_SPAWN_ATTEMPTS = 100;
    private static boolean initialized = false;

    public static void init() {
        if (!initialized) {
            ForgeChunkManager.setForcedChunkLoadingCallback(
                IntelligentMobsMod.instance,
                (tickets, world) -> {
                    for (ForgeChunkManager.Ticket ticket : tickets) {
                        if (ticket.getType() == ForgeChunkManager.Type.ENTITY) {
                        }
                    }
                }
            );
            initialized = true;
        }
    }

    public static void spawnInitialLeaders(World world) {
        if (world.isRemote) return;

        ClanManager manager = ClanManager.get(world);
        int targetLeaders = manager.getMaxLeaders();
        int currentLeaders = manager.getActiveLeaderCount();

        IntelligentMobsMod.logger.info("Spawning initial leaders. Current: " + currentLeaders + ", Target: " + targetLeaders);

        String[] races = {"zombie", "husk", "skeleton", "stray"};
        
        for (int i = currentLeaders; i < targetLeaders; i++) {
            String race = races[i % races.length];
            spawnNewLeader(world, race);
        }
    }

    public static void spawnNewLeader(World world, String race) {
        if (world.isRemote) return;

        ClanManager manager = ClanManager.get(world);
        if (!manager.canSpawnNewLeader()) {
            IntelligentMobsMod.logger.warn("Cannot spawn new leader - max limit reached");
            return;
        }

        BlockPos spawnPos = findSafeSpawnLocation(world);
        if (spawnPos == null) {
            IntelligentMobsMod.logger.error("Failed to find safe spawn location for leader");
            return;
        }

        EntityLiving leader = createLeaderByRace(world, race);
        if (leader == null) {
            IntelligentMobsMod.logger.error("Failed to create leader of race: " + race);
            return;
        }

        leader.setLocationAndAngles(
            spawnPos.getX() + 0.5,
            spawnPos.getY(),
            spawnPos.getZ() + 0.5,
            RANDOM.nextFloat() * 360.0F,
            0.0F
        );

        world.spawnEntity(leader);
        IntelligentMobsMod.logger.info("Spawned new " + race + " leader at " + spawnPos);
    }

    private static EntityLiving createLeaderByRace(World world, String race) {
        switch (race.toLowerCase()) {
            case "zombie":
                return new EntityZombieLeader(world);
            case "husk":
                return new EntityHuskLeader(world);
            case "skeleton":
                return new EntitySkeletonLeader(world);
            case "stray":
                return new EntityStrayLeader(world);
            default:
                return new EntityZombieLeader(world);
        }
    }

    private static BlockPos findSafeSpawnLocation(World world) {
        List<EntityPlayer> players = world.playerEntities;
        ClanManager manager = ClanManager.get(world);
        List<BlockPos> existingLeaderPositions = new ArrayList<>();
        
        for (Clan clan : manager.getAllClans()) {
            BlockPos basePos = clan.getBaseLocation();
            if (basePos != null) {
                existingLeaderPositions.add(basePos);
            }
        }
        
        for (int attempt = 0; attempt < MAX_SPAWN_ATTEMPTS; attempt++) {
            int x = RANDOM.nextInt(20000) - 10000;
            int z = RANDOM.nextInt(20000) - 10000;
            
            boolean farFromPlayers = true;
            for (EntityPlayer player : players) {
                double distSq = player.getDistanceSq(x, player.posY, z);
                if (distSq < MIN_SPAWN_DISTANCE * MIN_SPAWN_DISTANCE) {
                    farFromPlayers = false;
                    break;
                }
            }
            
            if (!farFromPlayers) continue;
            
            boolean farFromLeaders = true;
            for (BlockPos leaderPos : existingLeaderPositions) {
                double distSq = leaderPos.distanceSq(x, leaderPos.getY(), z);
                if (distSq < MIN_LEADER_DISTANCE * MIN_LEADER_DISTANCE) {
                    farFromLeaders = false;
                    break;
                }
            }
            
            if (!farFromLeaders) continue;
            
            BlockPos pos = world.getHeight(new BlockPos(x, 0, z));
            
            if (world.isAirBlock(pos) && world.isAirBlock(pos.up()) && !world.isAirBlock(pos.down())) {
                return pos;
            }
        }
        
        return world.getSpawnPoint();
    }

    // Auto-spawn disabled for manual testing - uncomment to re-enable
    /*@SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (event.world.isRemote) return;

        if (event.world.getTotalWorldTime() % 100 == 0) {
            ClanManager manager = ClanManager.get(event.world);
            int currentLeaders = manager.getActiveLeaderCount();
            int targetLeaders = manager.getMaxLeaders();

            if (currentLeaders < targetLeaders) {
                String[] races = {"zombie", "husk", "skeleton", "stray"};
                String race = races[RANDOM.nextInt(races.length)];
                spawnNewLeader(event.world, race);
            }
        }
    }*/
}
