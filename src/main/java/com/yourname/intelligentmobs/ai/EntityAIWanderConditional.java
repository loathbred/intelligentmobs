package com.yourname.intelligentmobs.ai;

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
        if (entity instanceof EntitySoldierBase) {
            EntitySoldierBase soldier = (EntitySoldierBase) entity;

            // Soldiers: don't wander when formation is active (has captain + no work task)
            if (isFormationActive(soldier)) return false;

            // Captains: don't wander when the leader has assigned a navigate position
            if (soldier.isCaptain() && soldier.getLeaderAssignedPosition() != null) return false;
        }

        return super.shouldExecute();
    }

    /**
     * Formation is active when the soldier has a captain assigned and no active work task —
     * mirrors the logic in EntityAISoldierFormation.isFormationActive().
     */
    private boolean isFormationActive(EntitySoldierBase soldier) {
        if (soldier.getCaptainUUID() == null) return false;
        return com.yourname.intelligentmobs.task.SingleBlockTask
                   .getTaskForSoldier(soldier.getUniqueID()) == null;
    }
}
