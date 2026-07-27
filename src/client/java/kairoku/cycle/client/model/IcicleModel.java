package kairoku.cycle.client.model;

import kairoku.cycle.CycleReborn;
import kairoku.cycle.client.render.IcicleRenderState;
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
 * The Icicle Spear model (a hurled ice spike), exported from Blockbench and adapted to 26.2's
 * {@link EntityModel} render-state signature. A single {@code bb_main} part of three tapering boxes.
 */
public class IcicleModel extends EntityModel<IcicleRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(CycleReborn.id("icicle"), "main");

	public IcicleModel(ModelPart root) {
		super(root);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition part = mesh.getRoot();
		part.addOrReplaceChild("bb_main", CubeListBuilder.create()
				.texOffs(-2, 0).addBox(-3.0F, -9.0F, -1.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(-3, -1).addBox(1.0F, -9.5F, -1.5F, 4.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
				.texOffs(-1, 1).addBox(-7.0F, -8.5F, -0.5F, 4.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)),
				PartPose.offset(0.0F, 24.0F, 0.0F));
		return LayerDefinition.create(mesh, 16, 16);
	}
}
