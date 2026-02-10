package com.yourname.intelligentmobs.render;

import com.yourname.intelligentmobs.entity.EntityStrayLeader;
import net.minecraft.client.model.ModelSkeleton;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.layers.LayerBipedArmor;
import net.minecraft.util.ResourceLocation;

public class RenderStrayLeader extends RenderBiped<EntityStrayLeader> {
    // TODO: Change to stray_leader.png when texture is ready
    private static final ResourceLocation TEXTURE = new ResourceLocation("intelligentmobs:textures/entity/zombie_leader.png");

    public RenderStrayLeader(RenderManager renderManager) {
        super(renderManager, new ModelSkeleton(), 0.5F);
        this.addLayer(new LayerBipedArmor(this));
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityStrayLeader entity) {
        return TEXTURE;
    }
}
