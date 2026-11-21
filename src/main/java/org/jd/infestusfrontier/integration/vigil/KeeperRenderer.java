package org.jd.infestusfrontier.integration.vigil;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/**
 * The Vigil: a floating bell of flesh under an ivory crown and crest, one amber eye in front and a frilled skirt from
 * which six three-jointed tendrils hang; two membrane fins row at its flanks. Only the client animates it: the body
 * bobs and sways, the bell breathes and its skirt flares after it, the fins row and waves run down every tendril,
 * each a little behind the last, so the motion never stops or repeats in step. The eye and the photophores round the
 * bell glow. Texture offsets match art/gen_power_vigil.py (KEEPER), which paints the skin and glowmask.
 */
public final class KeeperRenderer extends MobRenderer<Mob, KeeperRenderer.Model> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("infestusfrontier", "vigil_keeper"), "main");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("infestusfrontier", "textures/entity/vigil_keeper.png");
    private static final RenderType GLOW = RenderType.eyes(
            ResourceLocation.fromNamespaceAndPath("infestusfrontier", "textures/entity/vigil_keeper_glow.png"));
    private static final int TENDRILS = 6;
    private static final int SEGMENTS = 3;
    /** Where the body hangs, in model pixels above the feet's 24: its crest reaches the top of the hitbox. */
    private static final float BODY_Y = 12;

    public KeeperRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), 0.5F);
        addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return GLOW;
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(Mob entity) {
        return TEXTURE;
    }

    public static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition body =
                mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create(), PartPose.offset(0, BODY_Y, 0));
        PartDefinition bell = body.addOrReplaceChild(
                "bell",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-6, -4, -6, 12, 8, 12)
                        .texOffs(48, 0)
                        .addBox(-2.5F, -2, -6.5F, 5, 4, 1)
                        .texOffs(0, 20)
                        .addBox(-5, -6, -5, 10, 2, 10)
                        .texOffs(40, 20)
                        .addBox(-1, -8, -4, 2, 2, 8),
                PartPose.ZERO);
        for (int side = -1; side <= 1; side += 2)
            bell.addOrReplaceChild(
                    "horn" + side,
                    CubeListBuilder.create().texOffs(26, 48).addBox(-0.5F, -3, -0.5F, 1, 3, 1),
                    PartPose.offsetAndRotation(side * 4, -5, -3, -0.3F, 0, side * 0.5F));
        body.addOrReplaceChild(
                "skirt",
                CubeListBuilder.create().texOffs(0, 32).addBox(-7, 0, -7, 14, 2, 14),
                PartPose.offset(0, 4, 0));
        for (int side = -1; side <= 1; side += 2)
            body.addOrReplaceChild(
                    "fin" + side,
                    CubeListBuilder.create()
                            .texOffs(12, 48)
                            .mirror(side < 0)
                            .addBox(side < 0 ? -1 : 0, -2.5F, -3, 1, 5, 6),
                    PartPose.offset(side * 6, 0, 1));
        for (int i = 0; i < TENDRILS; i++) {
            double angle = 2 * Math.PI * i / TENDRILS;
            PartDefinition joint = body.addOrReplaceChild(
                    "tendril" + i,
                    CubeListBuilder.create().texOffs(0, 48).addBox(-1, 0, -1, 2, 4, 2),
                    PartPose.offset((float) (5 * Math.cos(angle)), 6, (float) (5 * Math.sin(angle))));
            for (int j = 1; j < SEGMENTS; j++)
                joint = joint.addOrReplaceChild(
                        "segment",
                        j == SEGMENTS - 1
                                ? CubeListBuilder.create().texOffs(8, 48).addBox(-0.5F, 0, -0.5F, 1, 4, 1)
                                : CubeListBuilder.create().texOffs(0, 48).addBox(-1, 0, -1, 2, 4, 2),
                        PartPose.offset(0, 4, 0));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    public static final class Model extends EntityModel<Mob> {
        private final ModelPart root;
        private final ModelPart body;
        private final ModelPart bell;
        private final ModelPart skirt;
        private final ModelPart[] fins;
        private final ModelPart[][] tendrils = new ModelPart[TENDRILS][SEGMENTS];

        Model(ModelPart root) {
            this.root = root;
            body = root.getChild("body");
            bell = body.getChild("bell");
            skirt = body.getChild("skirt");
            fins = new ModelPart[] {body.getChild("fin-1"), body.getChild("fin1")};
            for (int i = 0; i < TENDRILS; i++) {
                ModelPart joint = body.getChild("tendril" + i);
                tendrils[i][0] = joint;
                for (int j = 1; j < SEGMENTS; j++) tendrils[i][j] = joint = joint.getChild("segment");
            }
        }

        @Override
        public void setupAnim(Mob entity, float swing, float amount, float age, float yaw, float pitch) {
            float breath = Mth.sin(age * 0.16F);
            body.y = BODY_Y + Mth.sin(age * 0.08F);
            body.zRot = Mth.sin(age * 0.05F) * 0.05F;
            body.xRot = Mth.sin(age * 0.06F + 1) * 0.05F;
            bell.yRot = yaw * Mth.DEG_TO_RAD * 0.3F;
            bell.xRot = pitch * Mth.DEG_TO_RAD * 0.3F;
            bell.xScale = bell.zScale = 1 + breath * 0.045F;
            bell.yScale = 1 - breath * 0.035F;
            float flare = 1 + Mth.sin(age * 0.16F - 0.7F) * 0.09F;
            skirt.xScale = skirt.zScale = flare;
            float row = 0.35F + Mth.sin(age * 0.22F) * 0.3F;
            fins[0].zRot = -row;
            fins[1].zRot = row;
            for (int i = 0; i < TENDRILS; i++) {
                double angle = 2 * Math.PI * i / TENDRILS;
                float phase = i * 1.05F;
                for (int j = 0; j < SEGMENTS; j++) {
                    float splay = j == 0 ? (flare - 1) * 2 + 0.15F : 0;
                    tendrils[i][j].xRot =
                            Mth.sin(age * 0.13F - j * 0.8F + phase) * 0.2F + splay * (float) Math.sin(angle);
                    tendrils[i][j].zRot =
                            Mth.cos(age * 0.11F - j * 0.8F + phase) * 0.2F - splay * (float) Math.cos(angle);
                }
            }
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
            root.render(pose, buffer, light, overlay, color);
        }
    }
}
