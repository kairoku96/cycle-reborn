package kairoku.cycle.entity;

import kairoku.cycle.CycleReborn;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/** Registers the mod's entities: the Icicle Spear and Kinetic Spear projectiles. */
public final class ModEntities {
	public static final EntityType<IcicleEntity> ICICLE = register("icicle",
			EntityType.Builder.<IcicleEntity>of(IcicleEntity::new, MobCategory.MISC)
					.sized(0.25F, 0.25F)
					.clientTrackingRange(8)
					.updateInterval(2)
					.noSave());

	public static final EntityType<KineticSpearEntity> KINETIC_SPEAR = register("kinetic_spear",
			EntityType.Builder.<KineticSpearEntity>of(KineticSpearEntity::new, MobCategory.MISC)
					.sized(0.25F, 0.25F)
					.clientTrackingRange(8)
					.updateInterval(2)
					.noSave());

	private ModEntities() {
	}

	private static <T extends net.minecraft.world.entity.Entity> EntityType<T> register(
			String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, CycleReborn.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	/** Forces class-load so the static registrations above run during mod init. */
	public static void register() {
	}
}
