package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.ai.EntityAIWander;

/**
 * Custom wander AI that disables during formations
 * - Soldiers don't wander when in captain formation
 * - Captains don't wander when in leader guard formation
 */
public class EntityAIWanderConditional extends EntityAIWander {
    private final EntityCreature entity;

    public EntityAIWanderConditional(EntityCreature creatureIn, double speedIn) {
        super(creatureIn, speedIn);
        this.entity = creatureIn;
    }

    @Override
    public boolean shouldExecute() {
        // Don't wander if in formation
        if (entity instanceof EntitySoldierBase) {
            EntitySoldierBase soldier = (EntitySoldierBase) entity;

            // Check if soldier formation is active (night or guard mode)
            if (isFormationActive(soldier)) {
                return false;
            }

            // Check if captain guard formation is active
            if (soldier.isCaptain() && isCaptainGuardFormationActive(soldier)) {
                return false;
            }
        }

        // Default wander behavior
        return super.shouldExecute();
    }

    /**
     * Check if soldier formation should be active
     * Only active during night or when guard mode is enabled
     */
    private boolean isFormationActive(EntitySoldierBase soldier) {
        // Must have a captain assigned for formation to matter
        if (soldier.getCaptainUUID() == null) {
            return false;
        }

        com.yourname.intelligentmobs.clan.Clan clan = soldier.getClan();
        if (clan == null) {
            return false;
        }

        EntityLeaderBase leader = findLeader(clan, soldier);
        if (leader == null) {
            return false;
        }

        // Active if guard mode is enabled OR it's night time
        return leader.isGuardMode() || !soldier.world.isDaytime();
    }

    /**
     * Check if captain guard formation should be active
     */
    private boolean isCaptainGuardFormationActive(EntitySoldierBase soldier) {
        if (!soldier.isCaptain()) {
            return false;
        }

        com.yourname.intelligentmobs.clan.Clan clan = soldier.getClan();
        if (clan == null) {
            return false;
        }

        EntityLeaderBase leader = findLeader(clan, soldier);
        if (leader == null) {
            return false;
        }

        // Active if guard mode is enabled OR it's night time
        return leader.isGuardMode() || !soldier.world.isDaytime();
    }

    private EntityLeaderBase findLeader(com.yourname.intelligentmobs.clan.Clan clan, EntitySoldierBase soldier) {
        java.util.List<net.minecraft.entity.Entity> entityList = new java.util.ArrayList<>(soldier.world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                return (EntityLeaderBase) entity;
            }
        }
        return null;
    }
}
