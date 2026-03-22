/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityLiving
 *  net.minecraft.entity.ai.EntityAIBase
 */
package com.flemmli97.improvedmobs.entity.ai;

import com.flemmli97.improvedmobs.entity.EntityGuardianBoat;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityAIBase;

public class EntityAIRideBoat
extends EntityAIBase {
    EntityLiving living;
    int wait = 0;

    public EntityAIRideBoat(EntityLiving living) {
        this.living = living;
    }

    public boolean func_75250_a() {
        if (this.living.func_70090_H() && !this.living.func_184218_aH() && this.living.func_70638_az() != null) {
            if (this.wait == 40) {
                return true;
            }
            this.wait = this.wait < 40 ? ++this.wait : 0;
        }
        return false;
    }

    public void func_75249_e() {
        EntityGuardianBoat boat = new EntityGuardianBoat(this.living.field_70170_p);
        boat.func_70012_b(this.living.field_70165_t, this.living.field_70163_u, this.living.field_70161_v, this.living.field_70177_z, this.living.field_70125_A);
        this.living.field_70170_p.func_72838_d((Entity)boat);
        this.living.func_184220_m((Entity)boat);
        this.wait = 0;
    }
}

