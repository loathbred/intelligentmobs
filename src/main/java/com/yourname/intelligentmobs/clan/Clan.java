package com.yourname.intelligentmobs.clan;

import com.yourname.intelligentmobs.task.TaskQueue;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;

import java.util.*;

public class Clan {
    // Resource IDs: 0=Food, 1=Wood, 2=Stone, 3=Iron, 4=Gold, 5=Bone, 6=Rotten Flesh, 7-9=Reserved
    public static final int RESOURCE_FOOD = 0;
    public static final int RESOURCE_WOOD = 1;
    public static final int RESOURCE_STONE = 2;
    public static final int RESOURCE_IRON = 3;
    public static final int RESOURCE_GOLD = 4;
    public static final int RESOURCE_BONE = 5;
    public static final int RESOURCE_ROTTEN_FLESH = 6;
    public static final int RESOURCE_HERBS = 7;
    public static final int RESOURCE_ARRAY_SIZE = 10;

    private String clanName;
    private UUID leaderUUID;
    private List<ItemStack> inventory;
    private int[] resources; // Fixed-size array for efficiency
    private int population;
    private int playerAffinity;
    private Map<String, Integer> clanRelations;
    private List<Integer> unlockedTechnology;
    private String worshipedGod;
    private String race;
    private String specialization;
    private int hatLevel;
    private BlockPos baseLocation;
    private Set<UUID> soldiers;
    private TaskQueue taskQueue;
    // Scouted locations: keys are "trees", "village", "base" (extensible)
    private Map<String, BlockPos> locationMemory = new HashMap<>();

    public Clan(String clanName, UUID leaderUUID, String race) {
        this.clanName = clanName;
        this.leaderUUID = leaderUUID;
        this.race = race;
        this.inventory = new ArrayList<>();
        this.resources = new int[RESOURCE_ARRAY_SIZE];
        this.population = 1;
        this.playerAffinity = 0;
        this.clanRelations = new HashMap<>();
        this.unlockedTechnology = new ArrayList<>();
        this.worshipedGod = "none";
        this.specialization = "none";
        this.hatLevel = 0;
        this.baseLocation = null;
        this.soldiers = new HashSet<>();
        this.taskQueue = new TaskQueue();
    }

    public String getClanName() { return clanName; }
    public UUID getLeaderUUID() { return leaderUUID; }
    public List<ItemStack> getInventory() { return inventory; }
    public int[] getResources() { return resources; }
    public int getResource(int resourceID) {
        if (resourceID >= 0 && resourceID < RESOURCE_ARRAY_SIZE) {
            return resources[resourceID];
        }
        return 0;
    }
    public int getPopulation() { return population; }
    public int getPlayerAffinity() { return playerAffinity; }
    public Map<String, Integer> getClanRelations() { return clanRelations; }
    public List<Integer> getUnlockedTechnology() { return unlockedTechnology; }
    public String getWorshipedGod() { return worshipedGod; }
    public String getRace() { return race; }
    public String getSpecialization() { return specialization; }
    public int getHatLevel() { return hatLevel; }
    public BlockPos getBaseLocation() { return baseLocation; }
    public Set<UUID> getSoldiers() { return soldiers; }
    public TaskQueue getTaskQueue() { return taskQueue; }
    public Map<String, BlockPos> getLocationMemoryMap() { return locationMemory; }
    public BlockPos getLocationMemory(String key) { return locationMemory.get(key); }
    public void setLocationMemory(String key, BlockPos pos) { locationMemory.put(key, pos); }

    public void setResource(int resourceID, int amount) {
        if (resourceID >= 0 && resourceID < RESOURCE_ARRAY_SIZE) {
            this.resources[resourceID] = amount;
        }
    }
    public void setPopulation(int population) { this.population = population; }
    public void setPlayerAffinity(int affinity) { this.playerAffinity = affinity; }
    public void setWorshipedGod(String god) { this.worshipedGod = god; }
    public void setSpecialization(String spec) { this.specialization = spec; }
    public void setHatLevel(int level) { this.hatLevel = level; }
    public void setBaseLocation(BlockPos pos) { this.baseLocation = pos; }

    public void addResource(int resourceID, int amount) {
        if (resourceID >= 0 && resourceID < RESOURCE_ARRAY_SIZE) {
            this.resources[resourceID] += amount;
        }
    }
    public void addSoldier(UUID soldierUUID) { 
        this.soldiers.add(soldierUUID);
        this.population++;
    }
    public void removeSoldier(UUID soldierUUID) {
        if (this.soldiers.remove(soldierUUID)) {
            this.population--;
        }
    }
    public void addItem(ItemStack stack) { this.inventory.add(stack); }
    public void unlockTechnology(int techID) {
        if (!unlockedTechnology.contains(techID)) {
            unlockedTechnology.add(techID);
        }
    }
    public void setClanRelation(String clanName, int affinity) {
        clanRelations.put(clanName, affinity);
    }
    public int getClanRelation(String clanName) {
        return clanRelations.getOrDefault(clanName, 0);
    }

    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        compound.setString("ClanName", clanName);
        compound.setUniqueId("LeaderUUID", leaderUUID);
        compound.setIntArray("Resources", resources);
        compound.setInteger("Population", population);
        compound.setInteger("PlayerAffinity", playerAffinity);
        compound.setString("WorshipedGod", worshipedGod);
        compound.setString("Race", race);
        compound.setString("Specialization", specialization);
        compound.setInteger("HatLevel", hatLevel);

        if (baseLocation != null) {
            compound.setLong("BaseLocation", baseLocation.toLong());
        }

        NBTTagList inventoryList = new NBTTagList();
        for (ItemStack stack : inventory) {
            if (!stack.isEmpty()) {
                NBTTagCompound stackTag = new NBTTagCompound();
                stack.writeToNBT(stackTag);
                inventoryList.appendTag(stackTag);
            }
        }
        compound.setTag("Inventory", inventoryList);

        NBTTagCompound relationsTag = new NBTTagCompound();
        for (Map.Entry<String, Integer> entry : clanRelations.entrySet()) {
            relationsTag.setInteger(entry.getKey(), entry.getValue());
        }
        compound.setTag("ClanRelations", relationsTag);

        int[] techArray = unlockedTechnology.stream().mapToInt(i -> i).toArray();
        compound.setIntArray("UnlockedTech", techArray);

        NBTTagList soldiersList = new NBTTagList();
        for (UUID soldierUUID : soldiers) {
            NBTTagCompound soldierTag = new NBTTagCompound();
            soldierTag.setUniqueId("UUID", soldierUUID);
            soldiersList.appendTag(soldierTag);
        }
        compound.setTag("Soldiers", soldiersList);

        NBTTagCompound locationTag = new NBTTagCompound();
        for (Map.Entry<String, BlockPos> entry : locationMemory.entrySet()) {
            locationTag.setLong(entry.getKey(), entry.getValue().toLong());
        }
        compound.setTag("LocationMemory", locationTag);

        return compound;
    }

    public static Clan readFromNBT(NBTTagCompound compound) {
        String clanName = compound.getString("ClanName");
        UUID leaderUUID = compound.getUniqueId("LeaderUUID");
        String race = compound.getString("Race");

        Clan clan = new Clan(clanName, leaderUUID, race);
        int[] loadedResources = compound.getIntArray("Resources");
        if (loadedResources.length == RESOURCE_ARRAY_SIZE) {
            clan.resources = loadedResources;
        } else {
            // Backward compatibility or corrupted data
            clan.resources = new int[RESOURCE_ARRAY_SIZE];
        }
        clan.population = compound.getInteger("Population");
        clan.playerAffinity = compound.getInteger("PlayerAffinity");
        clan.worshipedGod = compound.getString("WorshipedGod");
        clan.specialization = compound.getString("Specialization");
        clan.hatLevel = compound.getInteger("HatLevel");

        if (compound.hasKey("BaseLocation")) {
            clan.baseLocation = BlockPos.fromLong(compound.getLong("BaseLocation"));
        }

        NBTTagList inventoryList = compound.getTagList("Inventory", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < inventoryList.tagCount(); i++) {
            NBTTagCompound stackTag = inventoryList.getCompoundTagAt(i);
            ItemStack stack = new ItemStack(stackTag);
            if (!stack.isEmpty()) {
                clan.inventory.add(stack);
            }
        }

        NBTTagCompound relationsTag = compound.getCompoundTag("ClanRelations");
        for (String key : relationsTag.getKeySet()) {
            clan.clanRelations.put(key, relationsTag.getInteger(key));
        }

        int[] techArray = compound.getIntArray("UnlockedTech");
        for (int tech : techArray) {
            clan.unlockedTechnology.add(tech);
        }

        NBTTagList soldiersList = compound.getTagList("Soldiers", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < soldiersList.tagCount(); i++) {
            NBTTagCompound soldierTag = soldiersList.getCompoundTagAt(i);
            clan.soldiers.add(soldierTag.getUniqueId("UUID"));
        }

        if (compound.hasKey("LocationMemory")) {
            NBTTagCompound locationTag = compound.getCompoundTag("LocationMemory");
            for (String key : locationTag.getKeySet()) {
                clan.locationMemory.put(key, BlockPos.fromLong(locationTag.getLong(key)));
            }
        }

        return clan;
    }
}
