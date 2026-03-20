package com.yourname.intelligentmobs.handler;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.CPacketUseEntity;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Client-side companion to ParryHandler for the offhand punch.
 *
 * Problem: PlayerControllerMP.attackEntity() calls swingArm(MAIN_HAND) and then only
 * sends CPacketUseEntity if AttackEntityEvent is NOT canceled. Canceling client-side to
 * suppress the main-hand animation would silently drop the attack packet, so the server
 * would never see it and the offhand punch would never fire.
 *
 * Fix: manually send CPacketUseEntity ourselves before canceling, then reset the swing
 * state so the main-hand animation aborts. The server-side PacketSetAttackTicker response
 * then drives the offhand animation via ClientProxy.handleSetAttackTicker.
 */
@SideOnly(Side.CLIENT)
public class ParryClientHandler {

    @SubscribeEvent
    public void onPlayerAttack(AttackEntityEvent event) {
        if (!event.getEntityPlayer().world.isRemote) return;
        EntityPlayer player = event.getEntityPlayer();
        ItemStack mainHand = player.getHeldItemMainhand();

        if (!mainHand.isEmpty()
                && player.getCooledAttackStrength(0.0F) < 1.0F
                && player.getHeldItemOffhand().isEmpty()) {
            // Forward the attack to the server before we cancel — the server needs
            // to receive CPacketUseEntity to fire AttackEntityEvent server-side.
            Minecraft.getMinecraft().getConnection().sendPacket(new CPacketUseEntity(event.getTarget()));
            // Cancel vanilla's send so the packet isn't sent twice.
            event.setCanceled(true);
            // Kill the main-hand swing that swingArm(MAIN_HAND) already started.
            player.isSwingInProgress = false;
            player.swingProgressInt = 0;
        }
    }
}
