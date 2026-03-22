/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.block.state.IBlockState
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.entity.ai.EntityAIBase
 *  net.minecraft.pathfinding.Path
 *  net.minecraft.pathfinding.PathPoint
 *  net.minecraft.world.IBlockAccess
 */
package com.flemmli97.improvedmobs.entity.ai;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.pathfinding.Path;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.world.IBlockAccess;

public class EntityAIClimbLadder
extends EntityAIBase {
    private EntityLiving living;
    private Path path;

    public EntityAIClimbLadder(EntityLiving living) {
        this.living = living;
        this.func_75248_a(4);
    }

    public boolean func_75250_a() {
        if (!this.living.func_70661_as().func_75500_f()) {
            this.path = this.living.func_70661_as().func_75505_d();
            return this.path != null && this.living.func_70617_f_();
        }
        return false;
    }

    public void func_75246_d() {
        int i = this.path.func_75873_e();
        if (i + 1 < this.path.func_75874_d()) {
            int y = this.path.func_75877_a((int)i).field_75837_b;
            PathPoint pointNext = this.path.func_75877_a(i + 1);
            IBlockState down = this.living.field_70170_p.func_180495_p(this.living.func_180425_c().func_177977_b());
            this.living.field_70181_x = pointNext.field_75837_b < y || pointNext.field_75837_b == y && !down.func_177230_c().isLadder(down, (IBlockAccess)this.living.field_70170_p, this.living.func_180425_c().func_177977_b(), (EntityLivingBase)this.living) ? -0.15 : 0.15;
        }
    }
}

