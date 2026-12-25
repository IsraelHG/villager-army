package com.villagerarmy.client;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

/**
 * A villager with free arms: villager head, nose, robe and legs, laid out like a humanoid so it can
 * swing weapons and wear armor. Texture coordinates match the vanilla villager texture.
 */
public class RecruitModel extends HumanoidModel<RecruitEntity> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(new ResourceLocation(VillagerArmy.MODID, "recruit"), "main");
    public static final ModelLayerLocation INNER_ARMOR =
            new ModelLayerLocation(new ResourceLocation(VillagerArmy.MODID, "recruit"), "inner_armor");
    public static final ModelLayerLocation OUTER_ARMOR =
            new ModelLayerLocation(new ResourceLocation(VillagerArmy.MODID, "recruit"), "outer_armor");

    /** The long villager robe. Hidden while the recruit wears leggings, so the leggings show. */
    private final ModelPart robe;

    /** Builds the model from its baked layer. */
    public RecruitModel(ModelPart root) {
        super(root);
        this.robe = root.getChild("body").getChild("robe");
    }

    /** A villager-style head on a humanoid body, so armor fits. */
    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F);
        PartDefinition root = mesh.getRoot();

        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("nose",
                CubeListBuilder.create().texOffs(24, 0).addBox(-1.0F, -1.0F, -6.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offset(0.0F, -2.0F, 0.0F));
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);

        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(16, 20).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 12.0F, 6.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("robe",
                CubeListBuilder.create().texOffs(0, 38).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 18.0F, 6.0F, new CubeDeformation(0.05F)),
                PartPose.ZERO);

        root.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(44, 22).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 8.0F, 4.0F)
                        .texOffs(40, 38).addBox(-3.0F, 6.0F, -2.0F, 4.0F, 4.0F, 4.0F),
                PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(44, 22).mirror().addBox(-1.0F, -2.0F, -2.0F, 4.0F, 8.0F, 4.0F)
                        .texOffs(40, 38).mirror().addBox(-1.0F, 6.0F, -2.0F, 4.0F, 4.0F, 4.0F),
                PartPose.offset(5.0F, 2.0F, 0.0F));

        root.addOrReplaceChild("right_leg",
                CubeListBuilder.create().texOffs(0, 22).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(-2.0F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg",
                CubeListBuilder.create().texOffs(0, 22).mirror().addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(2.0F, 12.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    /**
     * Armor shaped for a recruit. A villager's body is 6 pixels deep and its head 10 pixels tall,
     * where a player's are 4 and 8, so vanilla armor would sink inside the robe. These boxes use the
     * player armor texture layout but are stretched to sit over the villager body.
     *
     * @param inner true for the leggings layer, false for helmet, chestplate and boots
     */
    public static LayerDefinition createArmorLayer(boolean inner) {
        float g = inner ? 0.5F : 1.0F;
        MeshDefinition mesh = HumanoidModel.createMesh(new CubeDeformation(g), 0.0F);
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -9.0F, -4.0F, 8.0F, 8.0F, 8.0F,
                        new CubeDeformation(g, g + 0.5F, g)),
                PartPose.ZERO);
        root.addOrReplaceChild("hat",
                CubeListBuilder.create().texOffs(32, 0).addBox(-4.0F, -9.0F, -4.0F, 8.0F, 8.0F, 8.0F,
                        new CubeDeformation(g + 0.5F, g + 1.0F, g + 0.5F)),
                PartPose.ZERO);
        root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F,
                        new CubeDeformation(g, g, g + 1.0F)),
                PartPose.ZERO);
        CubeDeformation legs = new CubeDeformation(g + 0.1F, g, g + 0.6F);
        root.addOrReplaceChild("right_leg",
                CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, legs),
                PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg",
                CubeListBuilder.create().texOffs(0, 16).mirror().addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, legs),
                PartPose.offset(1.9F, 12.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public void setupAnim(RecruitEntity recruit, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // Sneaking along a recorded patrol route.
        this.crouching = recruit.isCrouching();
        super.setupAnim(recruit, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        robe.visible = recruit.getItemBySlot(EquipmentSlot.LEGS).isEmpty();
        if (recruit.isUsingItem()) {
            UseAnim anim = recruit.getUseItem().getUseAnimation();
            if (anim == UseAnim.EAT || anim == UseAnim.DRINK) {
                // Hand up to the mouth, bobbing as it chews.
                boolean right = (recruit.getUsedItemHand() == InteractionHand.MAIN_HAND) == (recruit.getMainArm() == HumanoidArm.RIGHT);
                ModelPart arm = right ? rightArm : leftArm;
                arm.xRot = -1.35F + Mth.cos(ageInTicks * 1.6F) * 0.12F;
                arm.yRot = right ? -0.45F : 0.45F;
                arm.zRot = 0.0F;
            }
        }
        if (recruit.isDown()) lieDown(recruit, ageInTicks);
        else if (recruit.isVehicle()) {
            // Both hands behind, on the comrade it's dragging.
            rightArm.xRot = 0.75F;
            leftArm.xRot = 0.75F;
            rightArm.zRot = 0.12F;
            leftArm.zRot = -0.12F;
            body.xRot = 0.0F;
        }
    }

    /**
     * Flat on its back (the renderer turns the whole body), a hand on the wound and breathing hard. While
     * it's dragged its arms are over its head, where its comrade has hold of them.
     */
    private void lieDown(RecruitEntity recruit, float ageInTicks) {
        float breath = Mth.sin(ageInTicks * 0.12F);
        head.xRot = 0.1F + breath * 0.04F;
        head.yRot = Mth.sin(ageInTicks * 0.03F) * 0.35F;
        head.zRot = 0.0F;
        rightLeg.xRot = -0.05F;
        rightLeg.yRot = 0.0F;
        rightLeg.zRot = 0.1F;
        leftLeg.xRot = -0.35F;
        leftLeg.yRot = 0.0F;
        leftLeg.zRot = -0.12F;
        if (recruit.isPassenger()) {
            rightArm.xRot = -2.95F;
            leftArm.xRot = -2.95F;
            rightArm.yRot = leftArm.yRot = 0.0F;
            rightArm.zRot = 0.1F;
            leftArm.zRot = -0.1F;
        } else {
            rightArm.xRot = -0.75F + breath * 0.05F;
            rightArm.yRot = -0.85F;
            rightArm.zRot = 0.0F;
            leftArm.xRot = 0.0F;
            leftArm.yRot = 0.0F;
            leftArm.zRot = -0.75F;
        }
        hat.copyFrom(head);
    }

    /** Poses the arms for what the recruit is doing: drawing a bow, loading a crossbow, blocking. */
    @Override
    public void prepareMobModel(RecruitEntity recruit, float limbSwing, float limbSwingAmount, float partialTick) {
        ArmPose mainPose = poseFor(recruit, InteractionHand.MAIN_HAND);
        ArmPose offPose = poseFor(recruit, InteractionHand.OFF_HAND);
        // Two-handed poses take both arms.
        if (mainPose.isTwoHanded()) offPose = recruit.getOffhandItem().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
        boolean rightHanded = recruit.getMainArm() == HumanoidArm.RIGHT;
        rightArmPose = rightHanded ? mainPose : offPose;
        leftArmPose = rightHanded ? offPose : mainPose;
        super.prepareMobModel(recruit, limbSwing, limbSwingAmount, partialTick);
    }

    private static ArmPose poseFor(RecruitEntity recruit, InteractionHand hand) {
        ItemStack stack = recruit.getItemInHand(hand);
        if (stack.isEmpty()) return ArmPose.EMPTY;
        if (recruit.isUsingItem() && recruit.getUsedItemHand() == hand) {
            UseAnim anim = stack.getUseAnimation();
            if (anim == UseAnim.BLOCK) return ArmPose.BLOCK;
            if (anim == UseAnim.BOW) return ArmPose.BOW_AND_ARROW;
            if (anim == UseAnim.CROSSBOW) return ArmPose.CROSSBOW_CHARGE;
        }
        if (hand == InteractionHand.MAIN_HAND) {
            if (stack.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(stack)) return ArmPose.CROSSBOW_HOLD;
            // Hold a drawn-ready bow up while in a fight, like a skeleton does.
            if (stack.getItem() instanceof BowItem && recruit.isAggressive()) return ArmPose.BOW_AND_ARROW;
        }
        return ArmPose.ITEM;
    }
}
