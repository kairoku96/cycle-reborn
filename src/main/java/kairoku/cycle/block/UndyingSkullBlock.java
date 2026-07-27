package kairoku.cycle.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Undying Skull's placed form: a small skull-sized (8x8x8) trophy block. All of the item's
 * life-restoring behaviour lives on {@link kairoku.cycle.item.UndyingSkullItem}; the block itself
 * is pure decoration — a grim monument of banked lives.
 */
public class UndyingSkullBlock extends Block {
	private static final VoxelShape SHAPE = Block.box(4.0, 0.0, 4.0, 12.0, 8.0, 12.0);

	public UndyingSkullBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}
}
