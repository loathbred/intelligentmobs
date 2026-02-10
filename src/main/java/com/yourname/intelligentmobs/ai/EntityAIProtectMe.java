package com.yourname.intelligentmobs.ai;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.command.CommandOrder;
import com.yourname.intelligentmobs.entity.EntityGhoul;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.order.Order;
import com.yourname.intelligentmobs.order.ProtectOrder;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.*;

/**
 * AI task that makes leaders call for protection when threats are nearby
 * - Detects ghouls (later players/enemy clans) within range
 * - Calls CAPTAINS to come within 3x3 block radius
 * - Captains store their formation position and return after threat cleared
 * - Danger level determines number of captains called
 */
public class EntityAIProtectMe extends EntityAIBase {
    private final EntityLeaderBase leader;
    private final World world;
    private int checkCooldown;
    private static final int CHECK_INTERVAL = 60; // Check every 3 seconds
    private static final double THREAT_DETECTION_RANGE = 25.0;
    private static final double CAPTAIN_PROTECT_DISTANCE = 3.0; // 3x3 block radius
    private Map<UUID, BlockPos> captainFormationPositions; // Store captain positions before protect

    public EntityAIProtectMe(EntityLeaderBase leader) {
        this.leader = leader;
        this.world = leader.world;
        this.setMutexBits(0); // No mutex - doesn't control leader movement
        this.checkCooldown = 0;
        this.captainFormationPositions = new HashMap<>();
    }

    @Override
    public boolean shouldExecute() {
        // Check periodically
        if (checkCooldown > 0) {
            checkCooldown--;
            return false;
        }

        checkCooldown = CHECK_INTERVAL;

        // Check for threats
        List<EntityGhoul> nearbyGhouls = world.getEntitiesWithinAABB(
            EntityGhoul.class,
            leader.getEntityBoundingBox().grow(THREAT_DETECTION_RANGE, 10.0, THREAT_DETECTION_RANGE)
        );

        // TODO: Add player and enemy clan detection here later

        return !nearbyGhouls.isEmpty();
    }

    @Override
    public boolean shouldContinueExecuting() {
        // Check if threats still nearby
        List<EntityGhoul> nearbyGhouls = world.getEntitiesWithinAABB(
            EntityGhoul.class,
            leader.getEntityBoundingBox().grow(THREAT_DETECTION_RANGE, 10.0, THREAT_DETECTION_RANGE)
        );

        // If no threats, return captains to formation
        if (nearbyGhouls.isEmpty()) {
            returnCaptainsToFormation();
            return false;
        }

        return true;
    }

    @Override
    public void updateTask() {
        // Leader doesn't retreat - EntityAILeaderRetreat handles combat movement
        // This AI just ensures captains stay close to protect

        // Check if captains are still within protect distance
        Clan clan = leader.getClan();
        if (clan == null) return;

        for (UUID soldierUUID : clan.getSoldiers()) {
            EntitySoldierBase soldier = findSoldier(soldierUUID);
            if (soldier != null && soldier.isCaptain()) {
                double distance = soldier.getDistance(leader);
                if (distance > CAPTAIN_PROTECT_DISTANCE + 1.0) {
                    // Captain drifted too far, reissue command
                    soldier.getNavigator().tryMoveToXYZ(
                        leader.posX, leader.posY, leader.posZ, 1.2D
                    );
                }
            }
        }
    }

    @Override
    public void resetTask() {
        // Captains will return to formation via returnCaptainsToFormation()
    }

    @Override
    public void startExecuting() {
        Clan clan = leader.getClan();
        if (clan == null) return;

        // Count threats
        List<EntityGhoul> nearbyGhouls = world.getEntitiesWithinAABB(
            EntityGhoul.class,
            leader.getEntityBoundingBox().grow(THREAT_DETECTION_RANGE, 10.0, THREAT_DETECTION_RANGE)
        );

        if (nearbyGhouls.isEmpty()) return;

        // ACTIVATE COMBAT MODIFIERS for all soldiers
        activateCombatMode(clan);

        // Find all captains in the clan
        List<EntitySoldierBase> captains = new ArrayList<>();
        for (UUID soldierUUID : clan.getSoldiers()) {
            EntitySoldierBase soldier = findSoldier(soldierUUID);
            if (soldier != null && soldier.isCaptain()) {
                captains.add(soldier);
            }
        }

        if (captains.isEmpty()) return;

        // Store captain positions before calling them
        captainFormationPositions.clear();
        for (EntitySoldierBase captain : captains) {
            captainFormationPositions.put(captain.getUniqueID(), captain.getPosition());

            // Call captain to leader (within 3 block radius)
            captain.getNavigator().tryMoveToXYZ(
                leader.posX, leader.posY, leader.posZ, 1.2D
            );
        }

        // Announce protect me call
        String threatType = nearbyGhouls.size() == 1 ? "ghoul" : "ghouls";
        announceLeaderMessage(leader, "Protect me! " + nearbyGhouls.size() + " " + threatType + " approaching!");

        IntelligentMobsMod.logger.info(
            clan.getClanName() + " leader called " + captains.size() +
            " captains for protection from " + nearbyGhouls.size() + " ghouls"
        );
    }

    /**
     * Activate all combat modifiers when hostiles detected
     * - Enable hordemode (retreat from large groups)
     * - Enable guardformation (maintain defensive positions)
     * - Enable avoidclumping (maintain spacing)
     * - Auto-equip swords if soldiers are unarmed
     */
    private void activateCombatMode(Clan clan) {
        int unarmedCount = 0;
        int totalSoldiers = 0;

        // Enable combat modifiers for all soldiers
        for (UUID soldierUUID : clan.getSoldiers()) {
            EntitySoldierBase soldier = findSoldier(soldierUUID);
            if (soldier != null) {
                totalSoldiers++;

                // Enable all combat modifiers
                soldier.setHordeMode(true);
                soldier.setGuardLeaderFormation(true);
                soldier.setAvoidClumping(true);

                // Check if soldier is unarmed
                if (soldier.getHeldItemMainhand().isEmpty()) {
                    unarmedCount++;
                }
            }
        }

        // Auto-equip swords if any soldiers are unarmed
        if (unarmedCount > 0) {
            int equippedCount = com.yourname.intelligentmobs.handler.SwordEquipmentHandler.equipSoldiers(world, clan);
            if (equippedCount > 0) {
                announceLeaderMessage(leader, "Arm yourselves! " + equippedCount + " soldiers equipped.");
                IntelligentMobsMod.logger.info(
                    clan.getClanName() + " auto-equipped " + equippedCount + " soldiers with swords"
                );
            }
        }

        IntelligentMobsMod.logger.info(
            clan.getClanName() + " COMBAT MODE ACTIVATED - " + totalSoldiers + " soldiers ready (" + unarmedCount + " were unarmed)"
        );
    }

    /**
     * Return captains to their formation positions after threat is cleared
     */
    private void returnCaptainsToFormation() {
        for (Map.Entry<UUID, BlockPos> entry : captainFormationPositions.entrySet()) {
            EntitySoldierBase captain = findSoldier(entry.getKey());
            if (captain != null) {
                BlockPos formationPos = entry.getValue();
                captain.getNavigator().tryMoveToXYZ(
                    formationPos.getX(), formationPos.getY(), formationPos.getZ(), 1.0D
                );
            }
        }
        captainFormationPositions.clear();
    }

    /**
     * Find soldier entity by UUID
     */
    private EntitySoldierBase findSoldier(UUID soldierUUID) {
        List<net.minecraft.entity.Entity> entityList = new ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                return (EntitySoldierBase) entity;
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
        for (EntityPlayer player : world.playerEntities) {
            if (player.getDistance(leader) <= 64.0) {
                player.sendMessage(new TextComponentString(fullMessage));
            }
        }
    }
}
