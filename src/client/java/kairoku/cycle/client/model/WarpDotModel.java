package kairoku.cycle.client.model;

import kairoku.cycle.CycleReborn;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/**
 * The Rift Stalker's warp-dot marker model (a small core cube ringed by a flat disc), exported from
 * Blockbench. Not an entity — {@code WarpMarker} bakes and renders it by hand at the recall matrix /
 * tagged target. The geometry is re-centered on the part origin (Blockbench's y=15/16 offsets dropped)
 * so the render transform can just anchor it straight at the marker point. The dot/ring motion is the
 * baked {@link WarpDotAnimation} idle loop, applied via {@link #animate(long)} each frame.
 */
public class WarpDotModel extends Model<WarpDotModel.State> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(CycleReborn.id("warp_dot"), "main");

	private final KeyframeAnimation idle;

	public WarpDotModel(ModelPart root) {
		super(root, RenderTypes::entityTranslucent);
		this.idle = WarpDotAnimation.IDLE.bake(root);
	}

	/** How far into the idle loop this marker is, in milliseconds. */
	public record State(long timeMs) {
	}

	/**
	 * Applies the idle spin/scale. This has to happen here rather than before submitting:
	 * {@code submitModel} only queues the model, and the renderer calls {@code setupAnim(state)}
	 * right before drawing — the base implementation resets every part, so an earlier pose is lost.
	 */
	@Override
	public void setupAnim(State state) {
		super.setupAnim(state); // resets ALL parts (ModelPart.resetPose does not recurse)
		idle.apply(state.timeMs(), 1.0F);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition part = mesh.getRoot();
		part.addOrReplaceChild("dot", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F, new CubeDeformation(0.0F)),
				PartPose.offset(0.0F, 0.0F, 0.0F));
		part.addOrReplaceChild("ring", CubeListBuilder.create()
				.texOffs(8, 0).addBox(-4.0F, 0.0F, -4.0F, 8.0F, 0.0F, 8.0F, new CubeDeformation(0.0F)),
				PartPose.offset(0.0F, 0.0F, 0.0F));
		return LayerDefinition.create(mesh, 32, 32);
	}
}
