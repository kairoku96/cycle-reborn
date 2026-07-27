package kairoku.cycle.client.model;

import kairoku.cycle.CycleReborn;
import kairoku.cycle.client.render.KineticSpearRenderState;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * The Prowler's kinetic spear model (a hurled shaft with a bladed head), exported from Blockbench and
 * adapted to 26.2's {@link EntityModel} render-state signature. A single {@code bb_main} part whose
 * shaft runs along local -Y; {@code KineticSpearRenderer} rolls that onto the flight line.
 */
public class SpearModel extends EntityModel<KineticSpearRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(CycleReborn.id("kinetic_spear"), "main");

	public SpearModel(ModelPart root) {
		super(root);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition part = mesh.getRoot();
		part.addOrReplaceChild("bb_main", CubeListBuilder.create()
				.texOffs(0, 10).addBox(-1.0F, -14.0F, 1.0F, 1.0F, 14.0F, 1.0F, new CubeDeformation(0.0F))
				.texOffs(4, 10).addBox(-1.5F, -15.0F, 0.5F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(0, 0).addBox(-4.0F, -21.0F, 1.5F, 7.0F, 10.0F, 0.0F, new CubeDeformation(0.0F)),
				PartPose.offset(0.0F, 24.0F, 0.0F));
		return LayerDefinition.create(mesh, 32, 32);
	}
}
