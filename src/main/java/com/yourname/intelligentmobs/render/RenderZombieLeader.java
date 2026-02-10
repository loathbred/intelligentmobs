package com.yourname.intelligentmobs.render;

import com.yourname.intelligentmobs.entity.EntityZombieLeader;
import net.minecraft.client.model.ModelZombie;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.layers.LayerBipedArmor;
import net.minecraft.util.ResourceLocation;

public class RenderZombieLeader extends RenderBiped<EntityZombieLeader> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("intelligentmobs:textures/entity/zombie_leader.png");

    public RenderZombieLeader(RenderManager renderManager) {
        super(renderManager, new ModelZombie(), 0.5F);
        this.addLayer(new LayerBipedArmor(this));
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityZombieLeader entity) {
        return TEXTURE;
    }
}
