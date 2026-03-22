package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.battle.LeaderAction;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.util.PathfindingHelper;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.math.BlockPos;

/**
 * Executes whatever position + action the leader's BattleManager has assigned.
 *
 * Soldiers are dumb executors — all decision-making happens in LeaderBattleManager.
 * This task just pathfinds to the assigned position and performs the assigned action
 * when it arrives.
 *
 * Mutex bit 1 (movement only): attack AI can still fire while this task runs,
 * so soldiers defend themselves without needing a separate interrupt.
 *
 * Priority 12 — below WorkTask and attacks, above StayNearLeader/Wander.
 * When a position is assigned by the leader, this overrides passive follow behavior.
 * When no position is assigned (leader dead/unloaded), this task doesn't run and
 * soldiers fall through to StayNearLeader/Wander as fallback.
 *
 * To support new LeaderActions (HOLD, ATTACK, RETREAT):
 *   Add cases to the performAction() method and update shouldExecute/Continue as needed.
 */
public class EntityAIExecuteLeaderOrder extends EntityAIBase {

    private final EntitySoldierBase soldier;

    /** Re-path when target position changes or path is lost. */
    private BlockPos lastTarget    = null;
    private BlockPos checkpoint    = null; // current intermediate checkpoint for long paths

    private static final double ARRIVAL_DIST_SQ = 6.25; // ~2.5 blocks

    public EntityAIExecuteLeaderOrder(EntitySoldierBase soldier) {
        this.soldier = soldier;
        this.setMutexBits(1); // movement only — attack AI (mutex 3) still fires
    }

    private static boolean isNavigableAction(LeaderAction action) {
        return action == LeaderAction.FOLLOW || action == LeaderAction.RETREAT;
    }

    @Override
    public boolean shouldExecute() {
        // Merged sub-captains follow their effective captain via EntityAISoldierFormation.
        // Running both AIs simultaneously causes conflicting navigator calls every tick.
        if (soldier.isMergedCaptain()) return false;
        return soldier.getLeaderAssignedPosition() != null
            && isNavigableAction(soldier.getLeaderAssignedAction());
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (soldier.isMergedCaptain()) return false;
        return soldier.getLeaderAssignedPosition() != null
            && isNavigableAction(soldier.getLeaderAssignedAction());
    }

    @Override
    public void startExecuting() {
        lastTarget = null;
        checkpoint = null;
    }

    @Override
    public void updateTask() {
        BlockPos target = soldier.getLeaderAssignedPosition();
        if (target == null) return;

        // Close enough — hold position
        if (soldier.getDistanceSq(target) <= ARRIVAL_DIST_SQ) {
            if (!soldier.getNavigator().noPath()) soldier.getNavigator().clearPath();
            lastTarget = target;
            return;
        }

        // Reset checkpoint when the target changes
        if (!target.equals(lastTarget)) {
            checkpoint = null;
            lastTarget = target;
        }

        // Use checkpoint pathfinding for long distances
        checkpoint = PathfindingHelper.navigateWithCheckpoints(soldier, target, checkpoint, 1.0D);
    }

    @Override
    public void resetTask() {
        soldier.getNavigator().clearPath();
        lastTarget = null;
        checkpoint = null;
    }
}
