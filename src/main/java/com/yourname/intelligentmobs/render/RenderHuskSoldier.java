package com.yourname.intelligentmobs.render;

import com.yourname.intelligentmobs.entity.EntityHuskSoldier;
import net.minecraft.client.model.ModelZombie;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.layers.LayerBipedArmor;
import net.minecraft.util.ResourceLocation;

public class RenderHuskSoldier extends RenderBiped<EntityHuskSoldier> {
    // TODO: Change to husk_soldier.png when texture is ready
    private static final ResourceLocation TEXTURE = new ResourceLocation("intelligentmobs:textures/entity/zombie_soldier.png");

    public RenderHuskSoldier(RenderManager renderManager) {
        super(renderManager, new ModelZombie(), 0.5F);
        this.addLayer(new LayerBipedArmor(this));
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityHuskSoldier entity) {
        return TEXTURE;
    }
}
