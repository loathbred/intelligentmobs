package com.yourname.intelligentmobs.item;

import com.yourname.intelligentmobs.ModCreativeTab;
import com.yourname.intelligentmobs.handler.ParryHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;

/**
 * Sword with a right-click parry mechanic.
 *
 * Single right-click opens a 1-second parry window (server-side, tracked in ParryHandler).
 * Crit particles pulse on the player during the window as a visual indicator.
 * While the window is open, the next incoming hit is intercepted:
 *   • Normal parry  — damage blocked, weapon cooled down, player knocked back, camera shaken.
 *   • Counter-parry — attacker is in melee reach and player is aiming at their hitbox.
 *
 * If right-clicked while the weapon is on cooldown, a disarm window opens instead.
 * Taking a hit during a disarm window drops the sword and deals full damage.
 *
 * Each successful parry drains 2 durability. Attacking is blocked during the parry window.
 */
public class ItemParrySword extends ItemSword {

    public static final ItemParrySword CRUDE_SWORD = new ItemParrySword(ToolMaterial.STONE);

    public ItemParrySword(ToolMaterial material) {
        super(material);
        setCreativeTab(ModCreativeTab.TAB);
    }

    /**
     * Single right-click to arm the parry or disarm window.
     * Blocked while already using an item (eating, etc.).
     */
    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        if (hand != EnumHand.MAIN_HAND || player.isHandActive()) {
            return new ActionResult<>(EnumActionResult.PASS, player.getHeldItem(hand));
        }

        if (!world.isRemote) {
            long now = world.getTotalWorldTime();
            if (player.getCooledAttackStrength(0.0F) < 1.0F) {
                ParryHandler.openDisarmWindow((EntityPlayerMP) player, now);
                world.playSound(null, player.posX, player.posY, player.posZ,
                    SoundEvents.BLOCK_STONE_HIT, SoundCategory.PLAYERS, 0.8f, 0.6f);
            } else {
                if (ParryHandler.openParryWindow((EntityPlayerMP) player, now)) {
                    world.playSound(null, player.posX, player.posY, player.posZ,
                        SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.6f, 1.8f);
                }
            }
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, player.getHeldItem(hand));
    }
}
