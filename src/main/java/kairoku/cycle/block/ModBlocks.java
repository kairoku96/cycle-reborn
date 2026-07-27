package kairoku.cycle.block;

import kairoku.cycle.CycleReborn;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Registers the mod's blocks: the Undying Skull trophy. */
public final class ModBlocks {
	public static final Block UNDYING_SKULL = register("undying_skull", UndyingSkullBlock::new,
			BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.BONE_BLOCK).noOcclusion());

	private ModBlocks() {
	}

	private static Block register(String name, java.util.function.Function<BlockBehaviour.Properties, Block> factory,
								  BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, CycleReborn.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
	}

	/** Forces class-load so the static registrations above run during mod init. */
	public static void register() {
	}
}
