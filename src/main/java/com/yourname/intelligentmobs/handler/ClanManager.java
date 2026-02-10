package com.yourname.intelligentmobs.handler;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nonnull;
import java.util.*;

public class ClanManager extends WorldSavedData {
    private static final String DATA_NAME = IntelligentMobsMod.MODID + "_ClanData";
    
    private Map<String, Clan> clans; // Clan name -> Clan
    private Map<UUID, String> entityToClan; // Entity UUID -> Clan name
    private int maxLeaders = 4;
    private int nextClanNumber = 1;

    public ClanManager() {
        super(DATA_NAME);
        this.clans = new HashMap<>();
        this.entityToClan = new HashMap<>();
    }

    public ClanManager(String name) {
        super(name);
        this.clans = new HashMap<>();
        this.entityToClan = new HashMap<>();
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        clans.clear();
        entityToClan.clear();

        maxLeaders = nbt.getInteger("MaxLeaders");
        nextClanNumber = nbt.getInteger("NextClanNumber");

        NBTTagList clanList = nbt.getTagList("Clans", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < clanList.tagCount(); i++) {
            NBTTagCompound clanTag = clanList.getCompoundTagAt(i);
            Clan clan = Clan.readFromNBT(clanTag);
            clans.put(clan.getClanName(), clan);
            
            // Rebuild entity to clan mapping
            entityToClan.put(clan.getLeaderUUID(), clan.getClanName());
            for (UUID soldierUUID : clan.getSoldiers()) {
                entityToClan.put(soldierUUID, clan.getClanName());
            }
        }
    }

    @Nonnull
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        compound.setInteger("MaxLeaders", maxLeaders);
        compound.setInteger("NextClanNumber", nextClanNumber);

        NBTTagList clanList = new NBTTagList();
        for (Clan clan : clans.values()) {
            NBTTagCompound clanTag = new NBTTagCompound();
            clan.writeToNBT(clanTag);
            clanList.appendTag(clanTag);
        }
        compound.setTag("Clans", clanList);

        return compound;
    }

    public static ClanManager get(World world) {
        MapStorage storage = world.getMapStorage();
        ClanManager instance = (ClanManager) storage.getOrLoadData(ClanManager.class, DATA_NAME);

        if (instance == null) {
            instance = new ClanManager();
            storage.setData(DATA_NAME, instance);
        }

        return instance;
    }

    // Clan Management Methods
    public Clan createClan(UUID leaderUUID, String race) {
        if (clans.size() >= maxLeaders) {
            IntelligentMobsMod.logger.warn("Attempted to create clan but max leaders reached!");
            return null;
        }

        String clanName = "Clan_" + nextClanNumber++;
        Clan clan = new Clan(clanName, leaderUUID, race);
        clans.put(clanName, clan);
        entityToClan.put(leaderUUID, clanName);

        markDirty();
        IntelligentMobsMod.logger.info("Created new clan: " + clanName);
        return clan;
    }

    public Clan createClan(UUID leaderUUID, String race, String customClanName) {
        if (clans.size() >= maxLeaders) {
            IntelligentMobsMod.logger.warn("Attempted to create clan but max leaders reached!");
            return null;
        }

        // Check if clan name already exists
        if (clans.containsKey(customClanName)) {
            IntelligentMobsMod.logger.warn("Attempted to create clan with existing name: " + customClanName);
            return null;
        }

        Clan clan = new Clan(customClanName, leaderUUID, race);
        clans.put(customClanName, clan);
        entityToClan.put(leaderUUID, customClanName);

        markDirty();
        IntelligentMobsMod.logger.info("Created new clan with custom name: " + customClanName);
        return clan;
    }

    public void destroyClan(String clanName) {
        Clan clan = clans.remove(clanName);
        if (clan != null) {
            entityToClan.remove(clan.getLeaderUUID());
            for (UUID soldierUUID : clan.getSoldiers()) {
                entityToClan.remove(soldierUUID);
            }
            markDirty();
            IntelligentMobsMod.logger.info("Destroyed clan: " + clanName);
        }
    }

    public Clan getClan(String clanName) {
        return clans.get(clanName);
    }

    public Clan getClanByEntity(UUID entityUUID) {
        String clanName = entityToClan.get(entityUUID);
        return clanName != null ? clans.get(clanName) : null;
    }

    public void addSoldierToClan(UUID soldierUUID, String clanName) {
        Clan clan = clans.get(clanName);
        if (clan != null) {
            clan.addSoldier(soldierUUID);
            entityToClan.put(soldierUUID, clanName);
            markDirty();
        }
    }

    public void removeSoldierFromClan(UUID soldierUUID) {
        String clanName = entityToClan.remove(soldierUUID);
        if (clanName != null) {
            Clan clan = clans.get(clanName);
            if (clan != null) {
                clan.removeSoldier(soldierUUID);
                markDirty();
            }
        }
    }

    public int getActiveLeaderCount() {
        return clans.size();
    }

    public int getMaxLeaders() {
        return maxLeaders;
    }

    public void setMaxLeaders(int max) {
        this.maxLeaders = max;
        markDirty();
    }

    public Collection<Clan> getAllClans() {
        return clans.values();
    }

    public boolean canSpawnNewLeader() {
        return clans.size() < maxLeaders;
    }

    public String getClanNameByEntity(UUID entityUUID) {
        return entityToClan.get(entityUUID);
    }
}
