package kairoku.cycle;

import kairoku.cycle.command.CycleCommands;
import kairoku.cycle.event.CycleCombatEvents;
import kairoku.cycle.event.LifeCycle;
import kairoku.cycle.item.ModItems;
import kairoku.cycle.net.CycleNetworking;
import net.fabricmc.api.ModInitializer;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cycle: Reborn — a 12-life power-cycling system. Every player carries one of twelve archetypes
 * (passive + activated ability + weakness); dying burns a life and banks a reroll, spent on demand
 * for a fresh archetype.
 */
public class CycleReborn implements ModInitializer {
	public static final String MOD_ID = "cycle-reborn";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		kairoku.cycle.block.ModBlocks.register();
		ModItems.register();
		kairoku.cycle.entity.ModEntities.register();
		kairoku.cycle.particle.ModParticles.register();
		kairoku.cycle.sound.ModSounds.register();
		CycleNetworking.registerPayloads();
		CycleNetworking.registerServer();
		CycleServerTick.register();
		CycleCombatEvents.register();
		LifeCycle.register();
		CycleCommands.register();

		LOGGER.info("Cycle: Reborn initialized — the cycle turns.");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
