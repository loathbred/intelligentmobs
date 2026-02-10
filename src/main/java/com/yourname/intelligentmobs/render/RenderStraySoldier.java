package com.yourname.intelligentmobs.render;

import com.yourname.intelligentmobs.entity.EntityStraySoldier;
import net.minecraft.client.model.ModelSkeleton;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.layers.LayerBipedArmor;
import net.minecraft.util.ResourceLocation;

public class RenderStraySoldier extends RenderBiped<EntityStraySoldier> {
    // TODO: Change to stray_soldier.png when texture is ready
    private static final ResourceLocation TEXTURE = new ResourceLocation("intelligentmobs:textures/entity/zombie_soldier.png");

    public RenderStraySoldier(RenderManager renderManager) {
        super(renderManager, new ModelSkeleton(), 0.5F);
        this.addLayer(new LayerBipedArmor(this));
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityStraySoldier entity) {
        return TEXTURE;
    }
}
