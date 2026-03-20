package com.yourname.intelligentmobs.handler;

import com.yourname.intelligentmobs.item.ItemParrySword;
import com.yourname.intelligentmobs.network.PacketHandler;
import com.yourname.intelligentmobs.network.PacketParryState;
import com.yourname.intelligentmobs.network.PacketSetAttackTicker;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.SPacketAnimation;
import net.minecraft.network.play.server.SPacketPlayerPosLook;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ParryHandler {

    /** Max reach (blocks) for the offhand punch — 0.5 less than vanilla survival reach (3). */
    private static final double OFFHAND_REACH = 2.5;

    /** Ticks a parry or disarm window stays open after right-click (1 second). */
    private static final int PARRY_WINDOW_TICKS  = 14;
    /** Reach used for counter-parry detection — matches vanilla survival melee reach. */
    private static final double COUNTER_REACH     = 3.5;
    /** Durability drained per parry (normal or counter). */
    private static final int PARRY_DURABILITY_COST = 1;
    /** Camera shake magnitude per point of damage blocked. */
    private static final float SHAKE_PER_DAMAGE   = 8.0f;
    /** Ticks the attacker cannot attack after being parried (0.5 s). */
    private static final int PARRY_STUN_TICKS     = 40;
    /** Ticks the active parry window after a counter-parry stays open (0.2 s). */
    private static final int ACTIVE_PARRY_TICKS   = 7;
    /** Recharge ticks for the offhand punch — equivalent to ~2.5 punches/sec. */
    private static final int OFFHAND_RECHARGE_TICKS = 8;

    private static int teleportIdCounter = 100;

    /** Attacker UUID → world time when their attack stun expires. */
    private static final Map<UUID, Long> stunMap       = new HashMap<>();
    /** Player UUID → world time when the parry window expires. */
    private static final Map<UUID, Long> parryWindows  = new HashMap<>();
    /** Player UUID → world time when the disarm window expires. */
    private static final Map<UUID, Long> disarmWindows = new HashMap<>();
    /** Player UUID → world time when the post-counter active parry expires. */
    private static final Map<UUID, Long> activeParryWindows = new HashMap<>();
    /** Player UUID → world time when the last offhand punch landed (for charge calculation). */
    private static final Map<UUID, Long> offhandRechargeStart = new HashMap<>();

    /** Called from ItemParrySword.onItemRightClick (server-side) when NOT on cooldown.
     *  Returns false if a parry is already active (caller should suppress sound/animation). */
    public static boolean openParryWindow(EntityPlayerMP player, long now) {
        UUID pid = player.getUniqueID();
        Long existing = parryWindows.get(pid);
        if (existing != null && now < existing) return false; // parry window already active
        activeParryWindows.remove(pid); // override any running active parry
        parryWindows.put(pid, now + PARRY_WINDOW_TICKS);
        PacketHandler.NETWORK.sendTo(new PacketParryState(true), player);
        return true;
    }

    /** Checks for naturally-expired parry windows (server) and handles air-swing offhand punch (client). */
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        if (event.player.world.isRemote) return;

        if (!(event.player instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        UUID pid = player.getUniqueID();
        long now = player.world.getTotalWorldTime();

        Long expiry = parryWindows.get(pid);
        if (expiry != null && now >= expiry) {
            parryWindows.remove(pid);
            PacketHandler.NETWORK.sendTo(new PacketParryState(false), player);
        }
        Long graceExpiry = activeParryWindows.get(pid);
        if (graceExpiry != null && now >= graceExpiry) {
            activeParryWindows.remove(pid);
        }
        Long disarmExpiry = disarmWindows.get(pid);
        if (disarmExpiry != null && now >= disarmExpiry) {
            disarmWindows.remove(pid);
            PacketHandler.NETWORK.sendTo(new PacketParryState(false), player);
        }
    }

    /** Called from ItemParrySword.onItemRightClick (server-side) when on cooldown. Plays parry animation. */
    public static void openDisarmWindow(EntityPlayerMP player, long now) {
        disarmWindows.put(player.getUniqueID(), now + PARRY_WINDOW_TICKS);
        PacketHandler.NETWORK.sendTo(new PacketParryState(true), player);
    }

    /** Ends the parry window when the player attacks; offhand-punches if main hand is on cooldown. */
    @SubscribeEvent
    public void onPlayerAttack(AttackEntityEvent event) {
        if (event.getEntityPlayer().world.isRemote) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
        UUID pid = player.getUniqueID();
        long now = player.world.getTotalWorldTime();

        // End parry window and let the attack through normally
        Long expiry = parryWindows.get(pid);
        if (expiry != null && now < expiry) {
            parryWindows.remove(pid);
            PacketHandler.NETWORK.sendTo(new PacketParryState(false), player);
            return;
        }

        // Close disarm animation if the player attacks before being hit
        Long disarmExp = disarmWindows.get(pid);
        if (disarmExp != null) {
            disarmWindows.remove(pid);
            PacketHandler.NETWORK.sendTo(new PacketParryState(false), player);
        }

        // Offhand punch: cancel main-hand attack and hit with bare fist instead.
        // Requires offhand to be empty; preserves weapon cooldown; bypasses invincibility frames.
        ItemStack mainHand = player.getHeldItemMainhand();
        if (!mainHand.isEmpty()
                && player.getCooledAttackStrength(0.0F) < 1.0F
                && player.getHeldItemOffhand().isEmpty()) {
            Entity target = event.getTarget();
            if (player.getDistance(target) > OFFHAND_REACH) {
                event.setCanceled(true);
                return;
            }
            // Calculate left-hand charge (0..1) from time since last punch
            long rechargeStart = offhandRechargeStart.getOrDefault(pid, 0L);
            float charge = Math.min(1.0f, (float)(now - rechargeStart) / OFFHAND_RECHARGE_TICKS);
            float damage = 0.5f + charge * 0.5f; // 0.5 at empty, 1.0 at full charge
            event.setCanceled(true);

            // Reset recharge and apply circular cooldown overlay on the main hand item slot
            offhandRechargeStart.put(pid, now);
            player.getCooldownTracker().setCooldown(mainHand.getItem(), OFFHAND_RECHARGE_TICKS);

            // Bypass invincibility frames so the fist always lands
            if (target instanceof EntityLivingBase) {
                ((EntityLivingBase) target).hurtResistantTime = 0;
            }
            target.attackEntityFrom(DamageSource.causePlayerDamage(player), damage);

            // Tell the local player's client to play the offhand swing animation.
            PacketHandler.NETWORK.sendTo(new PacketSetAttackTicker(0), player);
            // Broadcast the offhand swing to other players watching.
            SPacketAnimation pkt = new SPacketAnimation(player, 3); // 3 = offhand swing
            for (EntityPlayer p : player.world.playerEntities) {
                if (p != player && p instanceof EntityPlayerMP) {
                    ((EntityPlayerMP) p).connection.sendPacket(pkt);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onLivingAttack(LivingAttackEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityLiving();
        UUID pid = player.getUniqueID();

        Entity attacker = event.getSource().getTrueSource();
        long now = player.world.getTotalWorldTime();

        // Stun gate: attacker was recently parried → cancel their hit
        if (attacker != null) {
            Long expiry = stunMap.get(attacker.getUniqueID());
            if (expiry != null) {
                if (now < expiry) {
                    event.setCanceled(true);
                    return;
                }
                stunMap.remove(attacker.getUniqueID());
            }
        }

        // Disarm check: player right-clicked while weapon was recharging.
        // Hit blocked, sword dropped, heavy mutual knockback, big screen shake.
        Long disarmExpiry = disarmWindows.get(pid);
        if (disarmExpiry != null) {
            if (now < disarmExpiry) {
                ItemStack mainHand = player.getHeldItemMainhand();
                boolean stillOnCooldown = !mainHand.isEmpty()
                    && mainHand.getItem() instanceof ItemParrySword
                    && player.getCooledAttackStrength(0.0F) < 1.0F;
                if (stillOnCooldown) {
                    disarmWindows.remove(pid);
                    event.setCanceled(true);
                    PacketHandler.NETWORK.sendTo(new PacketParryState(false), player);
                    float hitDamage = event.getAmount();

                    if (attacker != null && isLookingAt(player, attacker, COUNTER_REACH)) {
                        // Aimed correctly: treat as a normal parry — block, reset cooldown, knockback, clang
                        mainHand.damageItem(PARRY_DURABILITY_COST, player);
                        if (attacker != null) {
                            stunMap.put(attacker.getUniqueID(), now + PARRY_STUN_TICKS);
                        }
                        player.resetCooldown();
                        if (attacker != null) {
                            double dx = player.posX - attacker.posX;
                            double dz = player.posZ - attacker.posZ;
                            double dist = Math.sqrt(dx * dx + dz * dz);
                            if (dist > 0.001) {
                                double scale = 0.4 / dist;
                                player.addVelocity(dx * scale, 0.25, dz * scale);
                                player.velocityChanged = true;
                            }
                        }
                        player.world.playSound(null, player.posX, player.posY, player.posZ,
                            SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.PLAYERS, 1.0f, 1.8f);
                        shakeCursor(player, hitDamage);
                    } else {
                        // Not aimed: full disarm — sword dropped, heavy mutual knockback, big shake
                        dropSword(player);
                        if (attacker != null) {
                            double dx = attacker.posX - player.posX;
                            double dz = attacker.posZ - player.posZ;
                            double dist = Math.sqrt(dx * dx + dz * dz);
                            if (dist > 0.001) {
                                double scale = 0.9 / dist;
                                attacker.addVelocity(dx * scale, 0.4, dz * scale);
                                attacker.velocityChanged = true;
                            }
                        }
                        if (attacker != null) {
                            double dx = player.posX - attacker.posX;
                            double dz = player.posZ - attacker.posZ;
                            double dist = Math.sqrt(dx * dx + dz * dz);
                            if (dist > 0.001) {
                                double scale = 0.7 / dist;
                                player.addVelocity(dx * scale, 0.4, dz * scale);
                                player.velocityChanged = true;
                            }
                        }
                        player.world.playSound(null, player.posX, player.posY, player.posZ,
                            SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 1.0f, 0.8f);
                        shakeCursor(player, hitDamage * 2.5f);
                    }
                    return;
                }
            }
            disarmWindows.remove(pid);
            PacketHandler.NETWORK.sendTo(new PacketParryState(false), player);
        }

        // Active parry: opened for 0.2 s after a counter-parry.
        // Acts like a normal parry (block + knockback + shake) but doesn't reset cooldown
        // and doesn't end on hit — multiple hits can be caught in the window.
        Long graceExpiry = activeParryWindows.get(pid);
        if (graceExpiry != null && now < graceExpiry) {
            ItemStack graceHand = player.getHeldItemMainhand();
            if (!graceHand.isEmpty() && graceHand.getItem() instanceof ItemParrySword) {
                float graceDamage = event.getAmount();
                event.setCanceled(true);
                graceHand.damageItem(PARRY_DURABILITY_COST, player);
                if (attacker != null) {
                    stunMap.put(attacker.getUniqueID(), now + PARRY_STUN_TICKS);
                    double dx = player.posX - attacker.posX;
                    double dz = player.posZ - attacker.posZ;
                    double dist = Math.sqrt(dx * dx + dz * dz);
                    if (dist > 0.001) {
                        double scale = 0.4 / dist;
                        player.addVelocity(dx * scale, 0.25, dz * scale);
                        player.velocityChanged = true;
                    }
                }
                player.world.playSound(null, player.posX, player.posY, player.posZ,
                    SoundEvents.ITEM_SHIELD_BLOCK, SoundCategory.PLAYERS, 1.0f, 1.3f);
                shakeCursor(player, graceDamage);
                return;
            }
        }

        // Parry check: player right-clicked and the 1-second window is still open
        Long parryExpiry = parryWindows.get(pid);
        if (parryExpiry == null || now >= parryExpiry) {
            parryWindows.remove(pid);
            return;
        }

        // Require parry sword in main hand
        ItemStack mainHand = player.getHeldItemMainhand();
        if (mainHand.isEmpty() || !(mainHand.getItem() instanceof ItemParrySword)) {
            parryWindows.remove(pid);
            return;
        }

        // Consume the window — one parry per right-click
        parryWindows.remove(pid);
        PacketHandler.NETWORK.sendTo(new PacketParryState(false), player);

        float damage = event.getAmount();
        boolean isCounter = attacker != null && isLookingAt(player, attacker, COUNTER_REACH);

        event.setCanceled(true);
        mainHand.damageItem(PARRY_DURABILITY_COST, player);

        if (attacker != null) {
            stunMap.put(attacker.getUniqueID(), now + PARRY_STUN_TICKS);
        }

        if (isCounter) {
            // Counter-parry: reset cooldown, attacker knocked back hard, shield-block sound.
            // Opens a 0.2 s grace window that catches follow-up hits like a normal parry.
            player.resetCooldown();
            activeParryWindows.put(pid, now + ACTIVE_PARRY_TICKS);
            player.world.playSound(null, player.posX, player.posY, player.posZ,
                SoundEvents.ITEM_SHIELD_BLOCK, SoundCategory.PLAYERS, 1.0f, 1.3f);
            double dx = attacker.posX - player.posX;
            double dz = attacker.posZ - player.posZ;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > 0.001) {
                double scale = 0.6 / dist;
                attacker.addVelocity(dx * scale, 0.4, dz * scale);
                attacker.velocityChanged = true;
            }
        } else {
            // Normal parry: reset attack strength + knockback + clang sound
            player.resetCooldown();
            if (attacker != null) {
                double dx = player.posX - attacker.posX;
                double dz = player.posZ - attacker.posZ;
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > 0.001) {
                    double scale = 0.4 / dist;
                    player.addVelocity(dx * scale, 0.25, dz * scale);
                    player.velocityChanged = true;
                }
            }
            player.world.playSound(null, player.posX, player.posY, player.posZ,
                SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.PLAYERS, 1.0f, 1.8f);
            shakeCursor(player, damage);
        }
    }

    /** Knocks the parry sword out of the player's main hand. */
    private static void dropSword(EntityPlayerMP player) {
        ItemStack stack = player.getHeldItemMainhand().copy();
        player.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
        float angle = player.world.rand.nextFloat() * (float) (Math.PI * 2);
        EntityItem drop = new EntityItem(player.world,
            player.posX, player.posY + player.getEyeHeight() * 0.5, player.posZ, stack);
        drop.motionX = Math.cos(angle) * 0.3;
        drop.motionZ = Math.sin(angle) * 0.3;
        drop.motionY = 0.3;
        drop.setPickupDelay(40);
        player.world.spawnEntity(drop);
        player.sendContainerToPlayer(player.inventoryContainer);
    }

    private static void shakeCursor(EntityPlayerMP player, float damage) {
        float magnitude  = damage * SHAKE_PER_DAMAGE;
        float yawDelta   = (player.world.rand.nextFloat() - 0.5f) * magnitude;
        float pitchDelta = -player.world.rand.nextFloat() * magnitude * 0.5f; // always upward

        float newYaw   = player.rotationYaw + yawDelta;
        float newPitch = Math.max(-90f, Math.min(90f, player.rotationPitch + pitchDelta));

        EnumSet<SPacketPlayerPosLook.EnumFlags> flags = EnumSet.of(
            SPacketPlayerPosLook.EnumFlags.X,
            SPacketPlayerPosLook.EnumFlags.Y,
            SPacketPlayerPosLook.EnumFlags.Z
        );
        player.connection.sendPacket(
            new SPacketPlayerPosLook(0, 0, 0, newYaw, newPitch, flags, ++teleportIdCounter));
        player.setPositionAndRotation(
            player.posX, player.posY, player.posZ, newYaw, newPitch);
    }

    private static boolean isLookingAt(EntityPlayerMP player, Entity target, double reach) {
        if (player.getDistanceSq(target) > reach * reach) return false;
        Vec3d eye  = player.getPositionEyes(1.0f);
        Vec3d look = player.getLookVec();
        Vec3d far  = eye.add(look.x * reach, look.y * reach, look.z * reach);
        AxisAlignedBB box = target.getEntityBoundingBox().grow(0.1);
        RayTraceResult hit = box.calculateIntercept(eye, far);
        return hit != null;
    }
}
