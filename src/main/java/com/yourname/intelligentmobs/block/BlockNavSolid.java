package com.yourname.intelligentmobs.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.pathfinding.PathNodeType;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import javax.annotation.Nullable;

/**
 * Invisible, zero-collision block that appears fully solid to the mob pathfinder.
 *
 * The pathfinder treats this as PathNodeType.BLOCKED — mobs route around it exactly
 * as they would a normal solid wall. However, entities (players, soldiers) pass
 * through it physically since there is no collision box.
 *
 * Use case: sculpt invisible nav-barriers to channel mob movement, close off
 * corridors, or prevent soldiers from pathfinding into hazardous areas without
 * any visual obstruction in the world.
 *
 * Breaking: hardness 0 — instant-break by hand in survival.
 * Place/obtain: creative inventory (Intelligent Mobs tab) or /give.
 */
public class BlockNavSolid extends Block {

    public static final BlockNavSolid INSTANCE = new BlockNavSolid();

    private BlockNavSolid() {
        super(Material.ROCK);
        this.setHardness(0.0f);
        this.setResistance(6000000.0f); // indestructible by explosions
        this.setLightLevel(0.0f);
        this.setLightOpacity(0);        // does not block light
    }

    // -------------------------------------------------------------------------
    // Pathfinding — this is the whole point of the block
    // -------------------------------------------------------------------------

    /**
     * Return BLOCKED so every mob pathfinder treats this position as impassable.
     * Note: Forge 14.23.5.2768 does not support an entity-aware overload, so this
     * affects all mobs equally — place accordingly.
     */
    @Override
    public PathNodeType getAiPathNodeType(IBlockState state, IBlockAccess world, BlockPos pos) {
        return PathNodeType.BLOCKED;
    }

    /**
     * Report as a normal cube so legacy code paths that call isNormalCube() directly
     * also see this block as solid.
     */
    @Override
    public boolean isNormalCube(IBlockState state) {
        return true;
    }

    // -------------------------------------------------------------------------
    // Rendering — invisible in the world
    // -------------------------------------------------------------------------

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return EnumBlockRenderType.INVISIBLE;
    }

    /** Not opaque — does not block light or occlude neighbor faces. */
    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    // -------------------------------------------------------------------------
    // Collision — entities pass through
    // -------------------------------------------------------------------------

    /** No collision box — entities and projectiles pass through freely. */
    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return NULL_AABB;
    }

    /** Never suffocate an entity that somehow ends up inside. */
    @Override
    public boolean causesSuffocation(IBlockState state) {
        return false;
    }
}
