package kairoku.cycle.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import kairoku.cycle.CycleReborn;
import kairoku.cycle.client.model.IcicleModel;
import kairoku.cycle.entity.IcicleEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * Renders the Icicle Spear as its custom blue-ice model, oriented along its flight. Replaces the old
 * pointed-dripstone {@code ThrownItemRenderer}. The spear flies dead straight, so the interpolated
 * yaw/pitch fully describe its heading.
 */
public class IcicleRenderer extends EntityRenderer<IcicleEntity, IcicleRenderState> {
	private static final Identifier TEXTURE = CycleReborn.id("textures/entity/icicle.png");
	private final IcicleModel model;

	public IcicleRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new IcicleModel(context.bakeLayer(IcicleModel.LAYER));
	}

	@Override
	public IcicleRenderState createRenderState() {
		return new IcicleRenderState();
	}

	@Override
	public void extractRenderState(IcicleEntity entity, IcicleRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.yRot = entity.getViewYRot(partialTick);
		state.xRot = entity.getViewXRot(partialTick);
	}

	@Override
	public void submit(IcicleRenderState state, PoseStack pose, SubmitNodeCollector collector,
			CameraRenderState camera) {
		pose.pushPose();
		// Point the spike's long axis down the flight line (model's boxes run along local X).
		pose.mulPose(Axis.YP.rotationDegrees(state.yRot - 90.0F));
		pose.mulPose(Axis.ZP.rotationDegrees(state.xRot));
		collector.submitModel(model, state, pose, TEXTURE, state.lightCoords,
				OverlayTexture.NO_OVERLAY, -1, null);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
