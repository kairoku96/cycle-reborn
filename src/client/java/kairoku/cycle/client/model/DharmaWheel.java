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
 * Mahoraga's Dharma Wheel (exported from Blockbench): an eight-spoked ring with hub blocks, hovering
 * over an Adaptation bearer's head. Not an entity — it has no hitbox and never collides; the wheel is
 * pure client-side decoration submitted by hand from {@code DharmaWheelRenderer}, exactly like the
 * Rift Stalker's warp dot.
 *
 * <p>Blockbench's {@code PartPose.offset(0, 24, 0)} (its feet-anchored entity convention) is dropped
 * so the geometry sits on the part origin and the render transform can anchor it straight at the
 * point above the head. The five baked animations are selected per frame by the renderer's state
 * machine; {@link #animate} resets the pose before each so they never compound.
 */
public class DharmaWheel extends Model<DharmaWheel.State> {
	public static final ModelLayerLocation LAYER =
			new ModelLayerLocation(CycleReborn.id("dharma_wheel"), "main");

	private final KeyframeAnimation spawn;
	private final KeyframeAnimation idle;
	private final KeyframeAnimation turn45;
	private final KeyframeAnimation turn90;
	private final KeyframeAnimation ult;
	private final KeyframeAnimation vanish;
	private final KeyframeAnimation demanifested;
	private final KeyframeAnimation showTurnLeave45;
	private final KeyframeAnimation showTurnLeave90;

	public DharmaWheel(ModelPart root) {
		super(root, RenderTypes::entityTranslucent);
		this.spawn = DharmaWheelAnimation.SPAWN.bake(root);
		this.idle = DharmaWheelAnimation.IDLE.bake(root);
		this.turn45 = DharmaWheelAnimation.TURN45.bake(root);
		this.turn90 = DharmaWheelAnimation.TURN90.bake(root);
		this.ult = DharmaWheelAnimation.ULT.bake(root);
		this.vanish = DharmaWheelAnimation.VANISH.bake(root);
		this.demanifested = DharmaWheelAnimation.DEMANIFESTED.bake(root);
		this.showTurnLeave45 = DharmaWheelAnimation.SHOW_TURN_LEAVE45.bake(root);
		this.showTurnLeave90 = DharmaWheelAnimation.SHOW_TURN_LEAVE90.bake(root);
	}

	/**
	 * The animation slots the renderer's state machine walks. {@code DEMANIFESTED} is a resting
	 * state, not a transition: the wheel has been deliberately put away and stays at zero scale
	 * until it is called back — but a counter landing meanwhile still gets its {@code SHOW_TURN_LEAVE*}
	 * cameo before dropping straight back to it. Melee counters turn 45° ({@code TURN45} /
	 * {@code SHOW_TURN_LEAVE45}); ranged and magic counters turn 90° ({@code TURN90} /
	 * {@code SHOW_TURN_LEAVE90}). The renderer keeps a persistent rotation so the turns never snap back.
	 */
	public enum Phase {
		SPAWN, IDLE, TURN45, TURN90, ULT, VANISH, DEMANIFESTED, SHOW_TURN_LEAVE45, SHOW_TURN_LEAVE90
	}

	/** One wheel's pose input: which animation to play, and how far into it (in milliseconds). */
	public record State(Phase phase, long timeMs) {
	}

	/**
	 * Poses the wheel. This <b>must</b> be the posing hook rather than a method called before
	 * submitting: {@code submitModel} only queues the model, and the renderer calls
	 * {@code setupAnim(state)} immediately before drawing — the base implementation resets every
	 * part, so any pose applied earlier is wiped. Driving it from the submitted state also keeps
	 * every wheel on screen independent, since they all share this one model instance.
	 */
	@Override
	public void setupAnim(State state) {
		super.setupAnim(state); // resets ALL parts (ModelPart.resetPose does not recurse into children)
		switch (state.phase()) {
			case SPAWN -> spawn.apply(state.timeMs(), 1.0F);
			case IDLE -> idle.apply(state.timeMs(), 1.0F);
			case TURN45 -> turn45.apply(state.timeMs(), 1.0F);
			case TURN90 -> turn90.apply(state.timeMs(), 1.0F);
			case ULT -> ult.apply(state.timeMs(), 1.0F);
			case VANISH -> vanish.apply(state.timeMs(), 1.0F);
			case DEMANIFESTED -> demanifested.apply(state.timeMs(), 1.0F);
			case SHOW_TURN_LEAVE45 -> showTurnLeave45.apply(state.timeMs(), 1.0F);
			case SHOW_TURN_LEAVE90 -> showTurnLeave90.apply(state.timeMs(), 1.0F);
		}
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		PartDefinition bone = root.addOrReplaceChild("bone", CubeListBuilder.create()
				.texOffs(1, 2).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(1, 2).addBox(-1.0F, -2.0F, 6.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(1, 2).addBox(6.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(1, 2).addBox(-1.0F, -2.0F, -8.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(1, 2).addBox(-8.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(1, 2).addBox(4.0F, -2.0F, 4.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(1, 2).addBox(-6.0F, -2.0F, 4.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(1, 2).addBox(4.0F, -2.0F, -6.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(1, 2).addBox(-6.0F, -2.0F, -6.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(0, 0).addBox(-0.5F, -1.5F, -6.0F, 1.0F, 1.0F, 12.0F, new CubeDeformation(0.0F))
				.texOffs(0, 8).addBox(-6.0F, -1.5F, -0.5F, 12.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
				.texOffs(0, 8).addBox(-4.0F, -1.5F, 3.0F, 8.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
				.texOffs(0, 8).addBox(-4.0F, -1.5F, -4.0F, 8.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
				.texOffs(1, 3).addBox(3.0F, -1.5F, -3.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F))
				.texOffs(1, 2).addBox(-4.0F, -1.5F, -3.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F)),
				PartPose.offset(0.0F, 0.0F, 0.0F));

		bone.addOrReplaceChild("cube_r1", CubeListBuilder.create()
				.texOffs(-11, -12).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 14.0F, new CubeDeformation(0.0F)),
				PartPose.offsetAndRotation(-4.5F, -0.5F, -4.0F, 0.0F, 0.7854F, 0.0F));

		bone.addOrReplaceChild("cube_r2", CubeListBuilder.create()
				.texOffs(-11, -12).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 14.0F, new CubeDeformation(0.0F)),
				PartPose.offsetAndRotation(4.0F, -0.5F, -4.75F, 0.0F, -0.7854F, 0.0F));

		return LayerDefinition.create(mesh, 16, 16);
	}
}
