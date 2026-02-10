package com.yourname.intelligentmobs.handler;

import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * Handles weapon assignment for soldiers based on available resources
 * - Assigns weapon strings to soldiers (not direct equipping)
 * - Weapons have half normal durability
 * - Upgrades weapons if better one available (unless enchanted)
 * - Wooden swords: 4 wood each (durability: 29)
 * - Stone swords: 4 stone + 1 wood each (durability: 65)
 */
public class SwordEquipmentHandler {

    private static final String WOODEN_SWORD = "minecraft:wooden_sword";
    private static final String STONE_SWORD = "minecraft:stone_sword";
    private static final String IRON_SWORD = "minecraft:iron_sword";
    private static final String DIAMOND_SWORD = "minecraft:diamond_sword";
    private static final String GOLD_SWORD = "minecraft:golden_sword";

    /**
     * Assign weapons to soldiers based on available resources
     * Upgrades weapons if better one available (unless enchanted)
     *
     * @param world The world
     * @param clan The clan whose soldiers to equip
     * @return Number of soldiers assigned/upgraded
     */
    public static int equipSoldiers(World world, Clan clan) {
        if (clan == null) return 0;

        int population = clan.getSoldiers().size();
        if (population == 0) return 0;

        int woodAvailable = clan.getResource(Clan.RESOURCE_WOOD);
        int stoneAvailable = clan.getResource(Clan.RESOURCE_STONE);

        String weaponToAssign;
        int woodCost;
        int stoneCost;
        int maxDurability;

        // Determine which weapon to assign based on resources
        if (stoneAvailable >= population * 4 && woodAvailable >= population) {
            weaponToAssign = STONE_SWORD;
            woodCost = population; // 1 wood per sword
            stoneCost = population * 4; // 4 stone per sword
            maxDurability = 131; // Stone sword max durability
        } else if (woodAvailable >= population * 4) {
            weaponToAssign = WOODEN_SWORD;
            woodCost = population * 4; // 4 wood per sword
            stoneCost = 0;
            maxDurability = 59; // Wooden sword max durability
        } else {
            return 0; // Not enough resources
        }

        // Half durability
        int assignedDurability = maxDurability / 2;

        // Assign weapons to soldiers
        int assignedCount = 0;

        // Create copy to avoid ConcurrentModificationException
        java.util.List<net.minecraft.entity.Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);

        for (UUID soldierUUID : clan.getSoldiers()) {
            for (net.minecraft.entity.Entity entity : entityList) {
                if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                    EntitySoldierBase soldier = (EntitySoldierBase) entity;

                    // Check if soldier should get this weapon
                    boolean shouldAssign = false;

                    if (soldier.getWeapon() == null) {
                        // No weapon, assign new one
                        shouldAssign = true;
                    } else if (!soldier.isWeaponEnchanted()) {
                        // Has weapon but not enchanted - check if upgrade
                        if (isWeaponBetter(weaponToAssign, soldier.getWeapon())) {
                            shouldAssign = true;
                        }
                    }
                    // If weapon is enchanted, don't replace it

                    if (shouldAssign) {
                        soldier.setWeapon(weaponToAssign);
                        soldier.setWeaponDurability(assignedDurability);
                        soldier.setWeaponEnchanted(false); // New weapons are not enchanted
                        assignedCount++;
                    }

                    break;
                }
            }
        }

        if (assignedCount > 0) {
            // Deduct resources
            clan.setResource(Clan.RESOURCE_WOOD, woodAvailable - woodCost);
            if (stoneCost > 0) {
                clan.setResource(Clan.RESOURCE_STONE, stoneAvailable - stoneCost);
            }

            // Announce weapon distribution
            EntityLeaderBase leader = findLeader(world, clan);
            if (leader != null) {
                String weaponName = getWeaponDisplayName(weaponToAssign);
                announceLeaderMessage(world, leader, "Distributing " + weaponName + "s to " + assignedCount + " soldiers!");
            }
        }

        return assignedCount;
    }

    /**
     * Check if weapon A is better than weapon B
     * Order: Diamond > Iron > Stone > Gold > Wooden
     */
    private static boolean isWeaponBetter(String weaponA, String weaponB) {
        return getWeaponTier(weaponA) > getWeaponTier(weaponB);
    }

    private static int getWeaponTier(String weapon) {
        if (weapon == null) return 0;
        switch (weapon) {
            case DIAMOND_SWORD: return 5;
            case IRON_SWORD: return 4;
            case STONE_SWORD: return 3;
            case GOLD_SWORD: return 2;
            case WOODEN_SWORD: return 1;
            default: return 0;
        }
    }

    /**
     * Check if it's time to auto-equip swords (just before night)
     * Night starts at 12000, so check between 11800 and 12000
     */
    public static boolean shouldAutoEquip(World world) {
        long timeOfDay = world.getWorldTime() % 24000;
        return timeOfDay >= 11800 && timeOfDay <= 12000;
    }

    /**
     * Equip leader with a weapon based on available resources
     * Leaders get the same weapon as soldiers
     */
    public static boolean equipLeader(World world, Clan clan) {
        if (clan == null) return false;

        // Find leader
        EntityLeaderBase leader = null;
        java.util.List<net.minecraft.entity.Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                leader = (EntityLeaderBase) entity;
                break;
            }
        }

        if (leader == null) return false;

        int woodAvailable = clan.getResource(Clan.RESOURCE_WOOD);
        int stoneAvailable = clan.getResource(Clan.RESOURCE_STONE);

        String weaponToAssign;
        int woodCost;
        int stoneCost;
        int maxDurability;

        // Determine which weapon to assign based on resources (same as soldiers)
        if (stoneAvailable >= 4 && woodAvailable >= 1) {
            weaponToAssign = STONE_SWORD;
            woodCost = 1;
            stoneCost = 4;
            maxDurability = 131;
        } else if (woodAvailable >= 4) {
            weaponToAssign = WOODEN_SWORD;
            woodCost = 4;
            stoneCost = 0;
            maxDurability = 59;
        } else {
            return false; // Not enough resources
        }

        // Check if leader should get this weapon
        boolean shouldAssign = false;

        if (leader.getWeapon() == null) {
            shouldAssign = true;
        } else if (!leader.isWeaponEnchanted()) {
            if (isWeaponBetter(weaponToAssign, leader.getWeapon())) {
                shouldAssign = true;
            }
        }

        if (shouldAssign) {
            leader.setWeapon(weaponToAssign);
            leader.setWeaponDurability(maxDurability / 2);
            leader.setWeaponEnchanted(false);

            // Announce weapon equipped
            String weaponName = getWeaponDisplayName(weaponToAssign);
            announceLeaderMessage(world, leader, "Arming myself with " + weaponName + ". Prepare for battle!");

            // Deduct resources
            clan.setResource(Clan.RESOURCE_WOOD, woodAvailable - woodCost);
            if (stoneCost > 0) {
                clan.setResource(Clan.RESOURCE_STONE, stoneAvailable - stoneCost);
            }
            return true;
        }

        return false;
    }

    /**
     * Auto-equip all clans' soldiers and leaders just before nightfall
     */
    public static void autoEquipAllClans(World world) {
        if (world.isRemote) return;

        ClanManager manager = ClanManager.get(world);
        for (Clan clan : manager.getAllClans()) {
            // Equip leader first
            equipLeader(world, clan);

            // Then equip soldiers
            int equipped = equipSoldiers(world, clan);

            // Optionally log or notify
            if (equipped > 0) {
                // For now, just silently equip
                // Could send message to nearby players if desired
            }
        }
    }

    /**
     * Find leader entity for a clan
     */
    private static EntityLeaderBase findLeader(World world, Clan clan) {
        java.util.List<net.minecraft.entity.Entity> entityList = new java.util.ArrayList<>(world.loadedEntityList);
        for (net.minecraft.entity.Entity entity : entityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                return (EntityLeaderBase) entity;
            }
        }
        return null;
    }

    /**
     * Send chat message from leader to nearby players
     */
    private static void announceLeaderMessage(World world, EntityLeaderBase leader, String message) {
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

    /**
     * Get display name for weapon
     */
    private static String getWeaponDisplayName(String weaponID) {
        if (weaponID == null) return "Unknown Weapon";
        switch (weaponID) {
            case DIAMOND_SWORD: return "Diamond Sword";
            case IRON_SWORD: return "Iron Sword";
            case STONE_SWORD: return "Stone Sword";
            case GOLD_SWORD: return "Golden Sword";
            case WOODEN_SWORD: return "Wooden Sword";
            default: return "Unknown Weapon";
        }
    }
}
