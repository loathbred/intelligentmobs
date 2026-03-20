package com.yourname.intelligentmobs.client;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ParryClientState {
    /** True while the local player's parry window is open. Set by PacketParryState. */
    public static boolean isParryActive = false;
}
