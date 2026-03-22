/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityCreature
 *  net.minecraft.entity.ai.EntityAIMoveToBlock
 *  net.minecraft.entity.item.EntityItem
 *  net.minecraft.init.SoundEvents
 *  net.minecraft.inventory.IInventory
 *  net.minecraft.item.ItemStack
 *  net.minecraft.tileentity.TileEntity
 *  net.minecraft.util.EnumHand
 *  net.minecraft.util.SoundCategory
 *  net.minecraft.util.math.BlockPos
 *  net.minecraft.util.math.RayTraceResult
 *  net.minecraft.util.math.Vec3d
 *  net.minecraft.util.math.Vec3i
 *  net.minecraft.world.World
 */
package com.flemmli97.improvedmobs.entity.ai;

import com.flemmli97.improvedmobs.ImprovedMobs;
import com.flemmli97.improvedmobs.handler.tilecap.ITileOpened;
import com.flemmli97.improvedmobs.handler.tilecap.TileCapProvider;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.ai.EntityAIMoveToBlock;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

public class EntityAISteal
extends EntityAIMoveToBlock {
    private EntityCreature living;
    private int stealDelay;

    public EntityAISteal(EntityCreature living) {
        super(living, 1.0, 9);
        this.living = living;
    }

    public boolean func_75250_a() {
        return super.func_75250_a() && this.living.func_70638_az() == null;
    }

    public void func_75246_d() {
        super.func_75246_d();
        this.stealDelay = Math.max(0, --this.stealDelay);
        TileEntity tile = this.living.field_70170_p.func_175625_s(this.field_179494_b);
        if (tile instanceof IInventory && this.stealDelay == 0 && this.living.func_174818_b(this.field_179494_b) < 5.0 && this.canSee()) {
            IInventory inv = (IInventory)tile;
            ItemStack drop = this.randomStack(inv);
            this.living.field_70170_p.func_184133_a(null, this.living.func_180425_c(), SoundEvents.field_187657_V, SoundCategory.BLOCKS, 0.3f, 1.0f);
            this.living.func_184609_a(EnumHand.MAIN_HAND);
            EntityItem item = new EntityItem(this.living.field_70170_p, this.living.field_70165_t, this.living.field_70163_u, this.living.field_70161_v, drop);
            this.living.field_70170_p.func_72838_d((Entity)item);
            this.stealDelay = 150 + this.living.func_70681_au().nextInt(45);
        }
    }

    private boolean canSee() {
        Vec3d block;
        Vec3d eyes = this.living.func_174824_e(1.0f);
        RayTraceResult res = this.living.field_70170_p.func_72933_a(eyes, block = new Vec3d((Vec3i)this.field_179494_b));
        return res != null && res.func_178782_a().equals((Object)this.field_179494_b);
    }

    private ItemStack randomStack(IInventory inv) {
        try {
            if (!inv.func_191420_l()) {
                ItemStack drop = inv.func_70298_a(this.living.func_70681_au().nextInt(inv.func_70302_i_()), 1);
                for (int tries = 0; drop.func_190926_b() && tries < 10; ++tries) {
                    drop = inv.func_70298_a(this.living.func_70681_au().nextInt(inv.func_70302_i_()), 1);
                }
                return drop;
            }
            return ItemStack.field_190927_a;
        }
        catch (Exception e) {
            ImprovedMobs.logger.error("#getSizeInventory and actual size of the inventory (" + inv + ") is not the same.");
            return ItemStack.field_190927_a;
        }
    }

    protected boolean func_179488_a(World world, BlockPos pos) {
        ITileOpened cap;
        TileEntity tile = world.func_175625_s(pos);
        boolean opened = false;
        if (tile instanceof IInventory && (cap = (ITileOpened)tile.getCapability(TileCapProvider.OpenedCap, null)) != null) {
            opened = cap.playerOpened();
        }
        return opened && !((IInventory)tile).func_191420_l();
    }
}

