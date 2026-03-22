/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  CoroUtil.block.BlockRepairingBlock
 *  com.flemmli97.tenshilib.api.config.IConfigArrayValue
 *  com.google.common.collect.Lists
 *  net.minecraft.block.Block
 *  net.minecraft.block.material.Material
 *  net.minecraft.block.state.IBlockState
 *  net.minecraft.init.Blocks
 *  net.minecraft.item.Item
 *  net.minecraft.util.NonNullList
 *  net.minecraftforge.fml.common.registry.ForgeRegistries
 *  net.minecraftforge.oredict.OreDictionary
 */
package com.flemmli97.improvedmobs.handler.config;

import CoroUtil.block.BlockRepairingBlock;
import com.flemmli97.improvedmobs.ImprovedMobs;
import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import com.flemmli97.tenshilib.api.config.IConfigArrayValue;
import com.google.common.collect.Lists;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.util.NonNullList;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

public class BreakableBlocks
implements IConfigArrayValue<BreakableBlocks> {
    private List<String> blocks = Lists.newArrayList();
    private String[] configString;

    public BreakableBlocks(String[] strings) {
        this.readFromString(strings);
    }

    public boolean canBreak(IBlockState state) {
        if (state.func_185904_a() == Material.field_151579_a || ConfigHandler.useCoroUtil && state.func_177230_c() instanceof BlockRepairingBlock) {
            return false;
        }
        if (!ConfigHandler.breakTileEntities && state.func_177230_c().hasTileEntity(state)) {
            return false;
        }
        if (ConfigHandler.breakingAsBlacklist) {
            return !this.blocks.contains(state.func_177230_c().getRegistryName().toString());
        }
        return this.blocks.contains(state.func_177230_c().getRegistryName().toString());
    }

    public BreakableBlocks readFromString(String[] arr) {
        this.blocks.clear();
        this.configString = arr;
        ArrayList blackList = Lists.newArrayList();
        for (String s : arr) {
            if (s.startsWith("!")) {
                BreakableBlocks.addBlocks(s, blackList);
                continue;
            }
            BreakableBlocks.addBlocks(s, this.blocks);
        }
        this.blocks.removeAll(blackList);
        return this;
    }

    private static void addBlocks(String s, List<String> list) {
        if (s.contains(":")) {
            list.add(s);
        } else {
            NonNullList ores = OreDictionary.getOres((String)s);
            if (!ores.isEmpty()) {
                OreDictionary.getOres((String)s).forEach(stack -> {
                    Block block = Block.func_149634_a((Item)stack.func_77973_b());
                    if (block != Blocks.field_150350_a) {
                        list.add(block.getRegistryName().toString());
                    }
                });
                return;
            }
            Class<?> clss = null;
            try {
                clss = Class.forName("net.minecraft.block." + s);
            }
            catch (ClassNotFoundException e) {
                try {
                    clss = Class.forName(s);
                }
                catch (ClassNotFoundException e1) {
                    ImprovedMobs.logger.error("Couldn't find class for " + s);
                }
            }
            if (clss != null) {
                for (Block block : ForgeRegistries.BLOCKS) {
                    if (!clss.isInstance(block)) continue;
                    list.add(block.getRegistryName().toString());
                }
            }
        }
    }

    public String[] writeToString() {
        return this.configString;
    }

    public String usage() {
        return "Usage: <registry name;classname;oredict> put \"!\" infront to exclude blocks";
    }
}

