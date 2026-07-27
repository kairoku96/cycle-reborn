package kairoku.cycle.client;

import kairoku.cycle.CycleReborn;
import kairoku.cycle.client.hud.BlackoutHud;
import kairoku.cycle.client.hud.CycleHud;
import kairoku.cycle.client.model.IcicleModel;
import kairoku.cycle.client.model.WarpDotModel;
import kairoku.cycle.client.net.ClientNet;
import kairoku.cycle.client.particle.BulletParticle;
import kairoku.cycle.client.render.IcicleRenderer;
import kairoku.cycle.client.render.VoidBlackout;
import kairoku.cycle.client.render.WarpMarker;
import kairoku.cycle.entity.ModEntities;
import kairoku.cycle.particle.ModParticles;
import kairoku.cycle.power.PowerChecks;
import kairoku.cycle.power.PowerType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;

public class CycleRebornClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientNet.register();
		ClientFx.register();
		CycleKeybinds.register();
		PatchNotes.register();
		VoidBlackout.register();
		ModelLayerRegistry.registerModelLayer(WarpDotModel.LAYER, WarpDotModel::createBodyLayer);
		WarpMarker.register();
		// Mahoraga's Dharma Wheel: a hitbox-free aura model over every Adaptation bearer's head.
		ModelLayerRegistry.registerModelLayer(kairoku.cycle.client.model.DharmaWheel.LAYER,
				kairoku.cycle.client.model.DharmaWheel::createBodyLayer);
		kairoku.cycle.client.render.DharmaWheelRenderer.register();
		kairoku.cycle.client.render.VoidDomainRenderer.register();
		kairoku.cycle.client.render.ShockwaveRenderer.register();

		// The Icicle Spear flies as its custom blue-ice model.
		ModelLayerRegistry.registerModelLayer(IcicleModel.LAYER, IcicleModel::createBodyLayer);
		EntityRendererRegistry.register(ModEntities.ICICLE, IcicleRenderer::new);
		// The Kinetic Spear flies as its custom SpearModel.
		ModelLayerRegistry.registerModelLayer(kairoku.cycle.client.model.SpearModel.LAYER,
				kairoku.cycle.client.model.SpearModel::createBodyLayer);
		EntityRendererRegistry.register(ModEntities.KINETIC_SPEAR,
				kairoku.cycle.client.render.KineticSpearRenderer::new);

		// Client prediction for the shared-code mixins: powder-snow footing.
		PowerChecks.clientIce = player -> {
			if (player == Minecraft.getInstance().player) {
				return ClientPowerData.power() == PowerType.ICE;
			}
			return ClientPowerTags.get(player.getId()) == PowerType.ICE;
		};
		HudElementRegistry.addLast(CycleReborn.id("hud"), new CycleHud());
		HudElementRegistry.addLast(CycleReborn.id("blackout"), new BlackoutHud());
		HudElementRegistry.addLast(CycleReborn.id("echo_marks"), new kairoku.cycle.client.hud.EchoMarkHud());
		ParticleProviderRegistry.getInstance().register(ModParticles.FULLAUTO_BULLET,
				spriteSet -> (type, level, x, y, z, vx, vy, vz, random) ->
						new BulletParticle(level, x, y, z, vx, vy, vz, spriteSet.get(random)));
	}
}
