package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.entity.EntityGhoul;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.handler.ClanManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.pathfinding.Path;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

import java.util.ArrayList;
import java.util.List;

/**
 * AI task that makes soldiers and leaders avoid walking into hordes of enemies
 * When facing 4+ hostiles within 12 blocks, they retreat towards safety while still attacking
 * Soldiers retreat towards their leader, leaders retreat away from horde center
 * Lightweight: only checks every 30 ticks (1.5 seconds)
 */
public class EntityAIHordeAvoidance extends EntityAIBase {
    private final EntityLiving entity;
    private final boolean isLeader;
    private final double moveSpeed;

    private int recheckTimer;
    private boolean isHordeDetected;
    private Vec3d retreatDirection;
    private BlockPos retreatTarget;
    private boolean announcementMade; // Track if we announced horde detection

    private static final int RECHECK_INTERVAL = 30; // Check every 1.5 seconds
    private static final double HORDE_DETECTION_RANGE = 12.0D;
    private static final int HORDE_THRESHOLD = 4; // 4+ enemies = horde

    public EntityAIHordeAvoidance(EntityLiving entity, double moveSpeed) {
        this.entity = entity;
        this.isLeader = entity instanceof EntityLeaderBase;
        this.moveSpeed = moveSpeed;
        this.recheckTimer = 0;
        this.isHordeDetected = false;
        this.announcementMade = false;
        this.setMutexBits(0); // No mutex - allow concurrent attack AI
    }

    @Override
    public boolean shouldExecute() {
        // Lightweight check - only run every 30 ticks
        if (recheckTimer > 0) {
            recheckTimer--;
            return isHordeDetected; // Continue if already retreating
        }

        recheckTimer = RECHECK_INTERVAL;

        // Don't retreat if in guard mode return or working
        if (entity instanceof EntitySoldierBase) {
            EntitySoldierBase soldier = (EntitySoldierBase) entity;
            EntityLeaderBase leader = findLeader(soldier);
            if (leader != null && leader.isGuardMode()) {
                return false; // Guard mode return takes priority
            }
        }

        // Count nearby hostiles
        int hostileCount = countNearbyHostiles();
        isHordeDetected = hostileCount >= HORDE_THRESHOLD;

        if (isHordeDetected) {
            calculateRetreatDirection();
        }

        return isHordeDetected;
    }

    @Override
    public boolean shouldContinueExecuting() {
        // Keep retreating until recheck timer expires and we re-evaluate
        return isHordeDetected;
    }

    @Override
    public void startExecuting() {
        // Calculate initial retreat position
        calculateRetreatTarget();

        // Announce horde detection (leaders only, once per horde)
        if (isLeader && !announcementMade) {
            int hostileCount = countNearbyHostiles();
            EntityLeaderBase leader = (EntityLeaderBase) entity;
            announceLeaderMessage(leader, "Horde detected! " + hostileCount + " enemies nearby. Fall back!");
            announcementMade = true;
        }
    }

    @Override
    public void updateTask() {
        if (retreatTarget == null) {
            calculateRetreatTarget();
        }

        if (retreatTarget != null) {
            // Move towards retreat position
            entity.getNavigator().tryMoveToXYZ(retreatTarget.getX(), retreatTarget.getY(), retreatTarget.getZ(), moveSpeed);
        }

        // Face nearest threat while retreating (allows attacking while backing away)
        EntityLivingBase nearestThreat = findNearestHostile();
        if (nearestThreat != null) {
            entity.getLookHelper().setLookPositionWithEntity(nearestThreat, 30.0F, 30.0F);
        }
    }

    @Override
    public void resetTask() {
        isHordeDetected = false;
        retreatTarget = null;
        retreatDirection = null;
        announcementMade = false;
        entity.getNavigator().clearPath();
    }

    /**
     * Count hostile entities within detection range
     */
    private int countNearbyHostiles() {
        List<Entity> nearbyEntities = entity.world.getEntitiesWithinAABBExcludingEntity(
            entity,
            entity.getEntityBoundingBox().grow(HORDE_DETECTION_RANGE)
        );

        int count = 0;
        String myClan = null;

        if (entity instanceof EntitySoldierBase) {
            myClan = ((EntitySoldierBase) entity).getClanName();
        } else if (entity instanceof EntityLeaderBase) {
            myClan = ((EntityLeaderBase) entity).getClanName();
        }

        for (Entity nearby : nearbyEntities) {
            if (!(nearby instanceof EntityLivingBase)) {
                continue;
            }

            EntityLivingBase living = (EntityLivingBase) nearby;

            // Always count ghouls as hostile
            if (living instanceof EntityGhoul) {
                count++;
                continue;
            }

            // Don't count same-clan entities
            if (living instanceof EntitySoldierBase) {
                EntitySoldierBase soldier = (EntitySoldierBase) living;
                if (myClan != null && myClan.equals(soldier.getClanName())) {
                    continue;
                }
                count++;
            } else if (living instanceof EntityLeaderBase) {
                EntityLeaderBase leader = (EntityLeaderBase) living;
                if (myClan != null && myClan.equals(leader.getClanName())) {
                    continue;
                }
                count++;
            }

            // Check if entity is attacking us
            if (living instanceof EntityLiving) {
                EntityLiving entityLiving = (EntityLiving) living;
                if (entityLiving.getAttackTarget() == entity) {
                    count++;
                }
            }
        }

        return count;
    }

    /**
     * Find the nearest hostile entity to face while retreating
     */
    private EntityLivingBase findNearestHostile() {
        List<Entity> nearbyEntities = entity.world.getEntitiesWithinAABBExcludingEntity(
            entity,
            entity.getEntityBoundingBox().grow(HORDE_DETECTION_RANGE)
        );

        EntityLivingBase nearestHostile = null;
        double nearestDistance = Double.MAX_VALUE;
        String myClan = null;

        if (entity instanceof EntitySoldierBase) {
            myClan = ((EntitySoldierBase) entity).getClanName();
        } else if (entity instanceof EntityLeaderBase) {
            myClan = ((EntityLeaderBase) entity).getClanName();
        }

        for (Entity nearby : nearbyEntities) {
            if (!(nearby instanceof EntityLivingBase)) {
                continue;
            }

            EntityLivingBase living = (EntityLivingBase) nearby;
            boolean isHostile = false;

            // Always count ghouls as hostile
            if (living instanceof EntityGhoul) {
                isHostile = true;
            }
            // Don't count same-clan entities
            else if (living instanceof EntitySoldierBase) {
                EntitySoldierBase soldier = (EntitySoldierBase) living;
                if (myClan == null || !myClan.equals(soldier.getClanName())) {
                    isHostile = true;
                }
            } else if (living instanceof EntityLeaderBase) {
                EntityLeaderBase leader = (EntityLeaderBase) living;
                if (myClan == null || !myClan.equals(leader.getClanName())) {
                    isHostile = true;
                }
            }
            // Check if entity is attacking us
            else if (living instanceof EntityLiving) {
                EntityLiving entityLiving = (EntityLiving) living;
                if (entityLiving.getAttackTarget() == entity) {
                    isHostile = true;
                }
            }

            if (isHostile) {
                double distance = entity.getDistanceSq(living);
                if (distance < nearestDistance) {
                    nearestDistance = distance;
                    nearestHostile = living;
                }
            }
        }

        return nearestHostile;
    }

    /**
     * Calculate which direction to retreat
     */
    private void calculateRetreatDirection() {
        Vec3d hordeCenter = findHordeCenter();
        Vec3d myPos = entity.getPositionVector();

        if (entity instanceof EntitySoldierBase) {
            // Soldiers: retreat towards leader
            EntitySoldierBase soldier = (EntitySoldierBase) entity;
            EntityLeaderBase leader = findLeader(soldier);

            if (leader != null) {
                Vec3d leaderPos = leader.getPositionVector();
                retreatDirection = leaderPos.subtract(myPos).normalize();
            } else {
                // No leader, retreat away from horde center
                retreatDirection = myPos.subtract(hordeCenter).normalize();
            }
        } else {
            // Leaders: retreat away from horde center
            retreatDirection = myPos.subtract(hordeCenter).normalize();
        }
    }

    /**
     * Calculate actual retreat target position
     */
    private void calculateRetreatTarget() {
        if (retreatDirection == null) {
            calculateRetreatDirection();
        }

        if (retreatDirection == null) {
            return;
        }

        // Move 8 blocks in retreat direction
        Vec3d myPos = entity.getPositionVector();
        Vec3d targetPos = myPos.add(retreatDirection.scale(8.0D));

        retreatTarget = new BlockPos(targetPos);
    }

    /**
     * Find the center point of the horde
     */
    private Vec3d findHordeCenter() {
        List<Entity> nearbyEntities = entity.world.getEntitiesWithinAABBExcludingEntity(
            entity,
            entity.getEntityBoundingBox().grow(HORDE_DETECTION_RANGE)
        );

        double totalX = 0, totalY = 0, totalZ = 0;
        int count = 0;

        String myClan = null;
        if (entity instanceof EntitySoldierBase) {
            myClan = ((EntitySoldierBase) entity).getClanName();
        } else if (entity instanceof EntityLeaderBase) {
            myClan = ((EntityLeaderBase) entity).getClanName();
        }

        for (Entity nearby : nearbyEntities) {
            if (!(nearby instanceof EntityLivingBase)) {
                continue;
            }

            EntityLivingBase living = (EntityLivingBase) nearby;
            boolean isHostile = false;

            // Check if hostile
            if (living instanceof EntityGhoul) {
                isHostile = true;
            } else if (living instanceof EntitySoldierBase) {
                EntitySoldierBase soldier = (EntitySoldierBase) living;
                if (myClan == null || !myClan.equals(soldier.getClanName())) {
                    isHostile = true;
                }
            } else if (living instanceof EntityLeaderBase) {
                EntityLeaderBase leader = (EntityLeaderBase) living;
                if (myClan == null || !myClan.equals(leader.getClanName())) {
                    isHostile = true;
                }
            }

            if (isHostile) {
                totalX += living.posX;
                totalY += living.posY;
                totalZ += living.posZ;
                count++;
            }
        }

        if (count == 0) {
            return entity.getPositionVector();
        }

        return new Vec3d(totalX / count, totalY / count, totalZ / count);
    }

    /**
     * Find this soldier's leader
     */
    private EntityLeaderBase findLeader(EntitySoldierBase soldier) {
        String clanName = soldier.getClanName();
        if (clanName == null) {
            return null;
        }

        ClanManager manager = ClanManager.get(entity.world);
        com.yourname.intelligentmobs.clan.Clan clan = manager.getClan(clanName);
        if (clan == null) {
            return null;
        }

        // Find leader entity
        List<Entity> entityList = new ArrayList<>(entity.world.loadedEntityList);
        for (Entity ent : entityList) {
            if (ent.getUniqueID().equals(clan.getLeaderUUID()) && ent instanceof EntityLeaderBase) {
                return (EntityLeaderBase) ent;
            }
        }

        return null;
    }

    /**
     * Send chat message from leader to nearby players
     */
    private void announceLeaderMessage(EntityLeaderBase leader, String message) {
        String clanName = leader.getClanName() != null ? leader.getClanName() : "Unknown";
        String fullMessage = TextFormatting.GOLD + "[" + clanName + " Leader] " +
                           TextFormatting.WHITE + message;

        // Send to nearby players (within 64 blocks)
        for (EntityPlayer player : entity.world.playerEntities) {
            if (player.getDistance(leader) <= 64.0) {
                player.sendMessage(new TextComponentString(fullMessage));
            }
        }
    }
}
