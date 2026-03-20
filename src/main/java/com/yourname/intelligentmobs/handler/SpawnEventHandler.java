package com.yourname.intelligentmobs.handler;

import com.yourname.intelligentmobs.entity.EntityGhoul;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.*;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.Random;

/**
 * Handles mob spawn events
 * - Disables natural spawning of zombies, husks, skeletons, and strays (replaces with ghouls)
 * - Spawns ghouls at night at slightly above zombie spawn rate
 */
public class SpawnEventHandler {

    @SubscribeEvent
    public void onEntitySpawn(LivingSpawnEvent.CheckSpawn event) {
        // Only handle natural spawns (not spawners or commands)
        if (event.isSpawner()) {
            return;
        }

        // Never interfere with player-constructed entities (iron golem, wither, snow golem)
        if (event.getEntity() instanceof EntityIronGolem
                || event.getEntity() instanceof EntityWither
                || event.getEntity() instanceof net.minecraft.entity.monster.EntitySnowman) {
            return;
        }

        World world = event.getWorld();
        BlockPos pos = new BlockPos(event.getX(), event.getY(), event.getZ());
        Random rand = world.rand;

        // Replace zombies and husks with ghoul clumps (2-4 ghouls)
        if (event.getEntity() instanceof EntityZombie || event.getEntity() instanceof EntityHusk) {
            event.setResult(Event.Result.DENY);

            // Spawn ghoul clump instead (only at night)
            if (!world.isDaytime()) {
                int clumpSize = 2 + rand.nextInt(3); // 2-4 ghouls
                for (int i = 0; i < clumpSize; i++) {
                    EntityGhoul ghoul = new EntityGhoul(world);
                    // Spread within 3 blocks
                    double offsetX = (rand.nextDouble() - 0.5) * 6.0;
                    double offsetZ = (rand.nextDouble() - 0.5) * 6.0;
                    ghoul.setPosition(event.getX() + offsetX, event.getY(), event.getZ() + offsetZ);
                    ghoul.onInitialSpawn(world.getDifficultyForLocation(pos), null);
                    world.spawnEntity(ghoul);
                }
            }
            return;
        }

        // Disable skeletons and strays
        if (event.getEntity() instanceof EntitySkeleton || event.getEntity() instanceof EntityStray) {
            event.setResult(Event.Result.DENY);
            return;
        }

        // Extra ghoul spawning at night (40% chance when any hostile mob spawns)
        // This gives double the zombie spawn rate
        if (!world.isDaytime() && event.getEntity() instanceof EntityMob && rand.nextDouble() < 0.40) {
            EntityGhoul ghoul = new EntityGhoul(world);
            // Spawn nearby
            double offsetX = (rand.nextDouble() - 0.5) * 10.0;
            double offsetZ = (rand.nextDouble() - 0.5) * 10.0;
            ghoul.setPosition(event.getX() + offsetX, event.getY(), event.getZ() + offsetZ);
            ghoul.onInitialSpawn(world.getDifficultyForLocation(pos), null);
            world.spawnEntity(ghoul);
        }
    }
}
