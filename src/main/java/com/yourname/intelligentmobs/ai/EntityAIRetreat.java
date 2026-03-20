package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.battle.LeaderAction;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;

/**
 * Retreat AI for soldiers.
 *
 * Activates when the soldier's leaderAssignedAction == RETREAT.
 *
 * Behaviour:
 *   - Continuously follows the soldier's captain, who is navigating away from the threat.
 *     Soldiers are unaware of the battle plan — they simply chase their captain.
 *   - Limits aggro bursts: soldier may attack for at most MAX_AGGRO_TICKS (5 = 0.25 s)
 *     then must disengage for AGGRO_COOLDOWN (20 = 1 s) before re-engaging.
 *     Attack AI still fires concurrently (mutex 0) — soldiers swing at enemies within reach
 *     but will not chase them or sustain prolonged combat.
 *
 * Priority 2 — above CombatHeal (3) so retreat navigation wins the navigator call.
 * CombatHeal is suppressed during retreat (checked inside that AI).
 */
public class EntityAIRetreat extends EntityAIBase {

    private final EntitySoldierBase soldier;

    private int aggroTicks    = 0;
    private int aggroCooldown = 0;

    private static final int MAX_AGGRO_TICKS = 5;   // 0.25 s — max continuous engagement
    private static final int AGGRO_COOLDOWN  = 20;  // 1 s   — cooldown before re-engaging

    public EntityAIRetreat(EntitySoldierBase soldier) {
        this.soldier = soldier;
        this.setMutexBits(0); // no mutex — runs concurrently with attack AI
    }

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    @Override
    public boolean shouldExecute() {
        return soldier.getLeaderAssignedAction() == LeaderAction.RETREAT;
    }

    @Override
    public boolean shouldContinueExecuting() {
        return soldier.getLeaderAssignedAction() == LeaderAction.RETREAT;
    }

    @Override
    public void startExecuting() {
        aggroTicks    = 0;
        aggroCooldown = 0;
    }

    @Override
    public void updateTask() {
        // Follow the captain — who is already retreating toward the assigned waypoint.
        // Soldiers are oblivious to the battle plan; they just chase their captain.
        EntitySoldierBase captain = soldier.getCaptain();
        if (captain != null) {
            soldier.getNavigator().tryMoveToXYZ(captain.posX, captain.posY, captain.posZ, 1.2D);
        }

        // --- Aggro limiting ---
        if (aggroCooldown > 0) {
            aggroCooldown--;
            // Force-clear target during cooldown so attack AI cannot re-acquire
            if (soldier.getAttackTarget() != null) {
                soldier.setAttackTarget(null);
            }
            aggroTicks = 0;
            return;
        }

        EntityLivingBase target = soldier.getAttackTarget();
        if (target != null) {
            aggroTicks++;
            if (aggroTicks >= MAX_AGGRO_TICKS) {
                // Burst expired — disengage and start cooldown
                soldier.setAttackTarget(null);
                aggroTicks    = 0;
                aggroCooldown = AGGRO_COOLDOWN;
            }
        } else {
            aggroTicks = 0; // no target — reset burst counter
        }
    }

    @Override
    public void resetTask() {
        aggroTicks    = 0;
        aggroCooldown = 0;
    }
}
