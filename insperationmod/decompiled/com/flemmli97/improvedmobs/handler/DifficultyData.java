/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.nbt.NBTTagCompound
 *  net.minecraft.world.World
 *  net.minecraft.world.storage.MapStorage
 *  net.minecraft.world.storage.WorldSavedData
 *  net.silentchaos512.scalinghealth.config.Config$Difficulty
 */
package com.flemmli97.improvedmobs.handler;

import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import com.flemmli97.improvedmobs.handler.packet.PacketDifficulty;
import com.flemmli97.improvedmobs.handler.packet.PacketHandler;
import net.minecraft.entity.EntityLiving;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.silentchaos512.scalinghealth.config.Config;

public class DifficultyData
extends WorldSavedData {
    private static final String identifier = "Difficulty";
    private float difficultyLevel;
    private long prevTime;

    public DifficultyData() {
        this(identifier);
    }

    public DifficultyData(String name) {
        super(name);
    }

    public static DifficultyData get(World world) {
        MapStorage storage = world.func_175693_T();
        DifficultyData data = (DifficultyData)storage.func_75742_a(DifficultyData.class, identifier);
        if (data == null) {
            data = new DifficultyData();
            storage.func_75745_a(identifier, (WorldSavedData)data);
        }
        return data;
    }

    public static float getDifficulty(World world, EntityLiving e) {
        if (ConfigHandler.useScalingHealthMod) {
            return (float)Config.Difficulty.AREA_DIFFICULTY_MODE.getAreaDifficulty(world, e.func_180425_c());
        }
        return DifficultyData.get(e.field_70170_p).getDifficulty();
    }

    public void increaseDifficultyBy(float amount, long time) {
        this.difficultyLevel += amount;
        this.prevTime = time;
        this.func_76185_a();
        PacketHandler.sendToAll(new PacketDifficulty(this));
    }

    public void setDifficulty(float level) {
        this.difficultyLevel = level;
        this.func_76185_a();
    }

    public void addDifficulty(float level) {
        this.difficultyLevel += level;
        this.func_76185_a();
    }

    public float getDifficulty() {
        return this.difficultyLevel;
    }

    public long getPrevTime() {
        return this.prevTime;
    }

    public void func_76184_a(NBTTagCompound nbt) {
        this.difficultyLevel = nbt.func_74760_g(identifier);
        this.prevTime = nbt.func_74763_f("Time");
    }

    public NBTTagCompound func_189551_b(NBTTagCompound compound) {
        compound.func_74776_a(identifier, this.difficultyLevel);
        compound.func_74772_a("Time", this.prevTime);
        return compound;
    }
}

