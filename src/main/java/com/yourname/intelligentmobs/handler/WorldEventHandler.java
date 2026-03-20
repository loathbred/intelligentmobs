package com.yourname.intelligentmobs.handler;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Handles world load/save events for task persistence
 */
public class WorldEventHandler {

    @SubscribeEvent
    public void onLivingDrops(LivingDropsEvent event) {
        EntityLivingBase killer = event.getEntityLiving().getRevengeTarget();
        if (killer == null) killer = event.getEntityLiving().getLastAttackedEntity();
        if (killer instanceof EntitySoldierBase || killer instanceof EntityLeaderBase) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onSoldierDeath(LivingDeathEvent event) {
        if (event.getEntityLiving().world.isRemote) return;
        if (!(event.getEntityLiving() instanceof EntitySoldierBase)) return;
        EntitySoldierBase soldier = (EntitySoldierBase) event.getEntityLiving();
        String clanName = soldier.getClanName();
        if (clanName == null) return;
        World world = soldier.world;
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntityLeaderBase && clanName.equals(((EntityLeaderBase) e).getClanName())) {
                ((EntityLeaderBase) e).getBattleManager().onSoldierDied(soldier);
                break;
            }
        }
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        if (!event.getWorld().isRemote) {
            // Load task persistence data
            TaskPersistenceData.get(event.getWorld());
            IntelligentMobsMod.logger.info("Task persistence loaded for world");
        }
    }

    @SubscribeEvent
    public void onWorldSave(WorldEvent.Save event) {
        if (!event.getWorld().isRemote) {
            // Mark data as dirty to trigger save
            TaskPersistenceData.markDirty(event.getWorld());
        }
    }
}
