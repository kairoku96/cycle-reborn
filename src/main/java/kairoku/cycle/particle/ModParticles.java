package kairoku.cycle.particle;

import kairoku.cycle.CycleReborn;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.SimpleParticleType;

/** Custom particles: the Adjudication bullet tracer (untextured — the shot itself is hitscan). */
public final class ModParticles {
	public static final SimpleParticleType FULLAUTO_BULLET = FabricParticleTypes.simple(true);

	private ModParticles() {
	}

	public static void register() {
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, CycleReborn.id("fullauto_bullet"), FULLAUTO_BULLET);
	}
}
