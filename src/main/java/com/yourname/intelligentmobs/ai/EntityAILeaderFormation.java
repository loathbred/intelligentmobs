package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.util.PathfindingHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.math.BlockPos;

import java.util.UUID;

/**
 * Leader formation AI — mirrors EntityAISoldierFormation but typed for EntityLeaderBase.
 *
 * Captain selection (resolved every CAPTAIN_RESOLVE_INTERVAL ticks):
 *   - If LeaderBattleManager has set formationCaptainUUID (battle context), follow that captain.
 *   - Otherwise, automatically follow the captain in the clan with the most soldiers.
 *
 * Active unconditionally (no guard-mode / time-of-day gate) so the leader always
 * stays near its squad.
 */
public class EntityAILeaderFormation extends EntityAIBase {

    private final EntityLeaderBase leader;
    private BlockPos targetPos;

    private static final int    RECHECK_INTERVAL          = 20;   // nav recheck (ticks)
    private static final int    CAPTAIN_RESOLVE_INTERVAL  = 100;  // re-elect captain (5 s)
    private static final double FORMATION_DISTANCE        = 3.0D;
    private static final double MAX_CHASE_DISTANCE        = 5.0D;

    private int recheckTimer  = 0;
    private int resolveTimer  = 0;

    /** Cached resolved captain — updated every CAPTAIN_RESOLVE_INTERVAL ticks. */
    private EntitySoldierBase resolvedCaptain = null;

    /** Current intermediate checkpoint for long-distance follow. */
    private BlockPos checkpoint = null;

    public EntityAILeaderFormation(EntityLeaderBase leader) {
        this.leader = leader;
        this.setMutexBits(0); // concurrent with attack AI
    }

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    @Override
    public boolean shouldExecute() {
        maybeResolveCaptain();
        if (resolvedCaptain == null) return false;

        if (recheckTimer > 0) { recheckTimer--; return false; }
        recheckTimer = RECHECK_INTERVAL;

        double dist = leader.getDistance(resolvedCaptain);
        if (dist > FORMATION_DISTANCE) {
            targetPos = resolvedCaptain.getPosition();
            return true;
        }

        EntityLivingBase target = leader.getAttackTarget();
        if (target != null && resolvedCaptain.getDistance(target) > MAX_CHASE_DISTANCE) {
            targetPos = resolvedCaptain.getPosition();
            return true;
        }

        return false;
    }

    @Override
    public boolean shouldContinueExecuting() {
        maybeResolveCaptain();
        if (resolvedCaptain == null) return false;

        targetPos = resolvedCaptain.getPosition();
        double dist = leader.getDistance(resolvedCaptain);

        if (dist <= FORMATION_DISTANCE) {
            EntityLivingBase target = leader.getAttackTarget();
            if (target != null) return resolvedCaptain.getDistance(target) > MAX_CHASE_DISTANCE;
            return false;
        }
        return true;
    }

    @Override
    public void startExecuting() {
        checkpoint = null;
        if (targetPos != null) {
            checkpoint = PathfindingHelper.navigateWithCheckpoints(leader, targetPos, null, 1.0D);
        }
    }

    @Override
    public void updateTask() {
        if (resolvedCaptain == null) return;

        targetPos = resolvedCaptain.getPosition();
        checkpoint = PathfindingHelper.navigateWithCheckpoints(leader, targetPos, checkpoint, 1.0D);

        EntityLivingBase attackTarget = leader.getAttackTarget();
        if (attackTarget != null) {
            leader.getLookHelper().setLookPositionWithEntity(attackTarget, 30.0F, 30.0F);
        }
    }

    @Override
    public void resetTask() {
        targetPos = null;
        checkpoint = null;
    }

    // -------------------------------------------------------------------------
    // Captain resolution
    // -------------------------------------------------------------------------

    private void maybeResolveCaptain() {
        if (--resolveTimer > 0) return;
        resolveTimer = CAPTAIN_RESOLVE_INTERVAL;
        resolvedCaptain = resolveCaptain();
    }

    /**
     * Returns the captain to follow:
     *   1. formationCaptainUUID if set by the battle manager (battle context).
     *   2. Otherwise, the captain in the clan with the most soldiers.
     */
    private EntitySoldierBase resolveCaptain() {
        // Battle-manager override
        UUID battleUUID = leader.getFormationCaptainUUID();
        if (battleUUID != null) {
            EntitySoldierBase cap = findByUUID(battleUUID);
            if (cap != null) return cap;
        }

        // Peacetime: find captain with most soldiers
        Clan clan = leader.getClan();
        if (clan == null) return null;

        EntitySoldierBase best = null;
        int bestCount = -1;

        for (Entity e : leader.world.loadedEntityList) {
            if (!(e instanceof EntitySoldierBase)) continue;
            EntitySoldierBase s = (EntitySoldierBase) e;
            if (!s.isCaptain()) continue;
            if (!clan.getClanName().equals(s.getClanName())) continue;
            int count = s.getSquadSoldiers() != null ? s.getSquadSoldiers().size() : 0;
            if (count > bestCount) {
                bestCount = count;
                best = s;
            }
        }
        return best;
    }

    private EntitySoldierBase findByUUID(UUID uuid) {
        for (Entity e : leader.world.loadedEntityList) {
            if (e instanceof EntitySoldierBase && e.getUniqueID().equals(uuid)) {
                return (EntitySoldierBase) e;
            }
        }
        return null;
    }
}
