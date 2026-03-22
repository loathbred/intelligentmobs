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
 * Debug-visible variant of BlockNavSolid.
 *
 * Identical nav and collision behaviour to BlockNavSolid:
 *   - PathNodeType.BLOCKED  — mobs route around it as a solid wall
 *   - No collision box      — entities pass through physically
 *   - No light opacity      — does not block light
 *   - Explosion-resistant   — not destroyed by blasts
 *   - Instant-break by hand in survival
 *
 * Unlike BlockNavSolid, this block renders with a glass texture so shaft
 * entrance seals are visible in-world during debugging.
 */
public class BlockNavSolidGlass extends Block {

    public static final BlockNavSolidGlass INSTANCE = new BlockNavSolidGlass();

    private BlockNavSolidGlass() {
        super(Material.ROCK);
        this.setHardness(0.0f);
        this.setResistance(6000000.0f);
        this.setLightLevel(0.0f);
        this.setLightOpacity(0);
    }

    // -------------------------------------------------------------------------
    // Pathfinding — same as BlockNavSolid
    // -------------------------------------------------------------------------

    @Override
    public PathNodeType getAiPathNodeType(IBlockState state, IBlockAccess world, BlockPos pos) {
        return PathNodeType.BLOCKED;
    }

    // -------------------------------------------------------------------------
    // Rendering — cross/plant shape with glass texture
    // -------------------------------------------------------------------------

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return EnumBlockRenderType.MODEL;
    }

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

    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return NULL_AABB;
    }

    @Override
    public boolean causesSuffocation(IBlockState state) {
        return false;
    }
}
