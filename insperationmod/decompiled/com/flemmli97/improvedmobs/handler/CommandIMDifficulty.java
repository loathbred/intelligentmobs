/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.google.common.collect.Lists
 *  net.minecraft.command.CommandBase
 *  net.minecraft.command.CommandException
 *  net.minecraft.command.ICommand
 *  net.minecraft.command.ICommandSender
 *  net.minecraft.command.WrongUsageException
 *  net.minecraft.server.MinecraftServer
 *  net.minecraft.util.math.BlockPos
 *  net.minecraft.util.text.TextFormatting
 */
package com.flemmli97.improvedmobs.handler;

import com.flemmli97.improvedmobs.handler.DifficultyData;
import com.flemmli97.improvedmobs.handler.config.ConfigHandler;
import com.flemmli97.improvedmobs.handler.config.EquipmentList;
import com.flemmli97.improvedmobs.handler.packet.PacketDifficulty;
import com.flemmli97.improvedmobs.handler.packet.PacketHandler;
import com.google.common.collect.Lists;
import java.util.List;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;

public class CommandIMDifficulty
implements ICommand {
    private final List<String> aliases = Lists.newArrayList();

    public CommandIMDifficulty() {
        this.aliases.add("improvedMobs");
    }

    public int compareTo(ICommand o) {
        return 0;
    }

    public String func_71517_b() {
        return "improvedMobs";
    }

    public String func_71518_a(ICommandSender sender) {
        return "improvedMobs reloadJson | difficulty <set,add> [number] ";
    }

    public List<String> func_71514_a() {
        return this.aliases;
    }

    public void func_184881_a(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        block12: {
            if (args.length < 1) {
                throw new WrongUsageException(TextFormatting.RED + "Usage: /" + this.func_71518_a(sender), new Object[0]);
            }
            if (args[0].equals("reloadJson")) {
                try {
                    EquipmentList.initEquip(ConfigHandler.config.getConfigFile().getParentFile());
                    CommandBase.func_152373_a((ICommandSender)sender, (ICommand)this, (String)"Reloaded all .json files", (Object[])new Object[0]);
                }
                catch (EquipmentList.InvalidItemNameException e) {
                    CommandBase.func_152373_a((ICommandSender)sender, (ICommand)this, (String)(TextFormatting.RED + e.getMessage()), (Object[])new Object[0]);
                }
            } else if (args[0].equals("difficulty")) {
                if (args.length < 2) {
                    CommandBase.func_152373_a((ICommandSender)sender, (ICommand)this, (String)(TextFormatting.RED + "Usage: /" + this.func_71518_a(sender)), (Object[])new Object[0]);
                    return;
                }
                String s = args[1];
                try {
                    float f = Float.parseFloat(args[2]);
                    if (f * 10.0f % 1.0f != 0.0f) {
                        CommandBase.func_152373_a((ICommandSender)sender, (ICommand)this, (String)(TextFormatting.RED + "Too many decimals. Only 1 supported"), (Object[])new Object[0]);
                        return;
                    }
                    if (s.equals("set")) {
                        DifficultyData data = DifficultyData.get(server.func_130014_f_());
                        data.setDifficulty(f);
                        PacketHandler.sendToAll(new PacketDifficulty(data));
                        CommandBase.func_152373_a((ICommandSender)sender, (ICommand)this, (String)("Set difficulty to " + f), (Object[])new Object[0]);
                        break block12;
                    }
                    if (s.equals("add")) {
                        DifficultyData data = DifficultyData.get(server.func_130014_f_());
                        data.addDifficulty(f);
                        PacketHandler.sendToAll(new PacketDifficulty(data));
                        CommandBase.func_152373_a((ICommandSender)sender, (ICommand)this, (String)("Added " + f + " to the difficulty"), (Object[])new Object[0]);
                        break block12;
                    }
                    throw new WrongUsageException(TextFormatting.RED + "Usage: /" + this.func_71518_a(sender), new Object[0]);
                }
                catch (NumberFormatException e) {
                    throw new WrongUsageException(TextFormatting.RED + "Usage: /" + this.func_71518_a(sender), new Object[0]);
                }
            }
        }
    }

    public boolean func_184882_a(MinecraftServer server, ICommandSender sender) {
        return sender.func_70003_b(2, this.func_71517_b());
    }

    public List<String> func_184883_a(MinecraftServer server, ICommandSender sender, String[] args, BlockPos targetPos) {
        if (args.length == 1) {
            return CommandBase.func_71530_a((String[])args, (String[])new String[]{"reloadJson", "difficulty"});
        }
        if (args.length == 2 && args[0].equals("difficulty")) {
            return CommandBase.func_71530_a((String[])args, (String[])new String[]{"set", "add"});
        }
        return null;
    }

    public boolean func_82358_a(String[] args, int index) {
        return false;
    }
}

