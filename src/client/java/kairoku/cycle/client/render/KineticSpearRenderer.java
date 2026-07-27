package kairoku.cycle.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import kairoku.cycle.CycleReborn;
import kairoku.cycle.client.model.SpearModel;
import kairoku.cycle.entity.KineticSpearEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * Renders the Kinetic Spear as its custom model, oriented along its flight. The spear flies dead
 * straight, so the interpolated yaw/pitch fully describe its heading. The model's shaft runs along
 * local -Y, so a {@code +90°} Z roll lays it onto the +X flight axis before the yaw/pitch aim — the
 * two rotation terms are tunable if the spear ever points the wrong way.
 */
public class KineticSpearRenderer extends EntityRenderer<KineticSpearEntity, KineticSpearRenderState> {
	private static final Identifier TEXTURE = CycleReborn.id("textures/entity/spear.png");
	private final SpearModel model;

	public KineticSpearRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new SpearModel(context.bakeLayer(SpearModel.LAYER));
	}

	@Override
	public KineticSpearRenderState createRenderState() {
		return new KineticSpearRenderState();
	}

	@Override
	public void extractRenderState(KineticSpearEntity entity, KineticSpearRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.yRot = entity.getViewYRot(partialTick);
		state.xRot = entity.getViewXRot(partialTick);
	}

	@Override
	public void submit(KineticSpearRenderState state, PoseStack pose, SubmitNodeCollector collector,
			CameraRenderState camera) {
		pose.pushPose();
		pose.mulPose(Axis.YP.rotationDegrees(state.yRot - 90.0F));
		pose.mulPose(Axis.ZP.rotationDegrees(state.xRot + 90.0F));
		collector.submitModel(model, state, pose, TEXTURE, state.lightCoords,
				OverlayTexture.NO_OVERLAY, -1, null);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
