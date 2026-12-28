package net.kiko.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds nothing; it only exists so that the shadow block can be drawn by a renderer. */
public class ShadowBlockEntity extends BlockEntity {
    public ShadowBlockEntity(BlockPos pos, BlockState state) {
        super(ShadowBlock.blockEntityType(), pos, state);
    }
}
