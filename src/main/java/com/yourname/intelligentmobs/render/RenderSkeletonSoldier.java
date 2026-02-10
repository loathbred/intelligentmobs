package com.yourname.intelligentmobs.render;

import com.yourname.intelligentmobs.entity.EntitySkeletonSoldier;
import net.minecraft.client.model.ModelSkeleton;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.layers.LayerBipedArmor;
import net.minecraft.util.ResourceLocation;

public class RenderSkeletonSoldier extends RenderBiped<EntitySkeletonSoldier> {
    // TODO: Change to skeleton_soldier.png when texture is ready
    private static final ResourceLocation TEXTURE = new ResourceLocation("intelligentmobs:textures/entity/zombie_soldier.png");

    public RenderSkeletonSoldier(RenderManager renderManager) {
        super(renderManager, new ModelSkeleton(), 0.5F);
        this.addLayer(new LayerBipedArmor(this));
    }

    @Override
    protected ResourceLocation getEntityTexture(EntitySkeletonSoldier entity) {
        return TEXTURE;
    }
}
