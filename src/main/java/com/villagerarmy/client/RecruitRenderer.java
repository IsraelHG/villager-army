package com.villagerarmy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.medical.Wounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Draws recruits with the villager skin of their home biome, plus armor and held items, their rank
 * insignia beside the name, and a speech bubble when they say something.
 */
public class RecruitRenderer extends HumanoidMobRenderer<RecruitEntity, RecruitModel> {
    private static final ResourceLocation BASE = new ResourceLocation("textures/entity/villager/villager.png");
    private static final double NAME_RANGE_SQR = 64.0D * 64.0D;
    private static final double BUBBLE_RANGE_SQR = 24.0D * 24.0D;
    private static final double INSIGNIA_RANGE_SQR = 20.0D * 20.0D;
    private static final int BUBBLE_WIDTH = 140;
    /** How far off the ground the middle of a soldier on its back is, and how tall one is. */
    private static final double LYING_HEIGHT = 0.22D;
    private static final float BODY_LENGTH = 1.95F;
    /** With less than this many seconds left, the time over a wounded soldier's head flashes. */
    private static final int LAST_SECONDS = 20;

    /** True while a soldier is drawn on a screen and not in the world. */
    private static boolean drawingPreview;

    /** Sets up the recruit model with its villager skin and armor layers. */
    public RecruitRenderer(EntityRendererProvider.Context context) {
        super(context, new RecruitModel(context.bakeLayer(RecruitModel.LAYER)), 0.5F);
        // The usual layer for held items, swapped for one that knows when a soldier's hands are full.
        this.layers.removeIf(layer -> layer.getClass() == ItemInHandLayer.class);
        this.addLayer(new HeldItemLayer(this, context.getItemInHandRenderer()));
        this.addLayer(new VillagerTypeLayer(this));
        this.addLayer(new ArmbandLayer(this));
        this.addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(context.bakeLayer(RecruitModel.INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(RecruitModel.OUTER_ARMOR)),
                context.getModelManager()));
        this.addLayer(new SupplyBarrelLayer(this, context.getBlockRenderDispatcher()));
    }

    @Override
    public ResourceLocation getTextureLocation(RecruitEntity entity) {
        return BASE;
    }

    /** Crouched soldiers sit a little lower, like a sneaking player. */
    @Override
    public Vec3 getRenderOffset(RecruitEntity entity, float partialTick) {
        if (entity.isDown()) return new Vec3(0.0D, LYING_HEIGHT, 0.0D);
        return entity.isCrouching() ? new Vec3(0.0D, -0.125D, 0.0D) : super.getRenderOffset(entity, partialTick);
    }

    /** A wounded soldier lies on its back, feet towards where it was facing. */
    @Override
    protected void setupRotations(RecruitEntity entity, PoseStack poseStack, float bob, float bodyYaw, float partialTick) {
        if (!entity.isDown()) {
            super.setupRotations(entity, poseStack, bob, bodyYaw, partialTick);
            return;
        }
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        // The middle of the body, not the feet, goes where the soldier is.
        poseStack.translate(0.0F, -BODY_LENGTH / 2.0F, 0.0F);
    }

    @Override
    public void render(RecruitEntity entity, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int light) {
        entity.updateNameInView(Minecraft.getInstance().player);
        super.render(entity, yaw, partialTick, poseStack, buffer, light);
        if (drawingPreview) return;
        if (entity.isDown() && entity.isAlive()) renderWound(entity, poseStack, buffer);
        else if (!shouldShowName(entity)) renderFloatingInsignia(entity, poseStack, buffer, light);
        renderSpeechBubble(entity, partialTick, poseStack, buffer);
    }

    /** Runs a drawing of a soldier on a screen, which has its name and insignia somewhere else already. */
    public static void withoutName(Runnable drawing) {
        drawingPreview = true;
        try {
            drawing.run();
        } finally {
            drawingPreview = false;
        }
    }

    static boolean isDrawingPreview() {
        return drawingPreview;
    }

    @Override
    public boolean shouldShowName(RecruitEntity entity) {
        return !drawingPreview && super.shouldShowName(entity);
    }

    /**
     * Just the rank insignia, small, above a hired recruit's head while its name isn't showing, so you
     * can tell your soldiers' ranks at a glance.
     */
    private void renderFloatingInsignia(RecruitEntity entity, PoseStack poseStack, MultiBufferSource buffer, int light) {
        // Your soldiers always; recruits for hire only when they already hold a rank.
        if (!entity.isHired() && entity.getRank() == Rank.PRIVATE_E1) return;
        if (entity.isInvisible() || entityRenderDispatcher.distanceToSqr(entity) > INSIGNIA_RANGE_SQR) return;
        ResourceLocation insignia = RankInsignia.texture(entity.getRank());
        if (insignia == null) return;
        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getNameTagOffsetY() - 0.15F, 0.0F);
        poseStack.mulPose(entityRenderDispatcher.cameraOrientation());
        poseStack.scale(-0.025F, -0.025F, 0.025F);
        int alpha = entity.isDiscrete() ? 0x80 : 0xE0;
        quad(buffer.getBuffer(RenderType.text(insignia)), poseStack.last().pose(), -4.0F, 0.0F, 4.0F, 16.0F, alpha, light);
        poseStack.popPose();
    }

    /**
     * The time a wounded soldier has left, or how far along its first aid is. Its commander sees this
     * through walls and from further off, to find it by.
     */
    private void renderWound(RecruitEntity entity, PoseStack poseStack, MultiBufferSource buffer) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean mine = minecraft.player != null && entity.isOwnedBy(minecraft.player);
        double distance = Math.sqrt(entityRenderDispatcher.distanceToSqr(entity));
        if (minecraft.options.hideGui || distance > (mine ? 96.0D : 16.0D)) return;
        int seconds = entity.getBleedingSeconds();
        int care = entity.getCarePercent();
        Component text = care > 0 ? Component.translatable("hud.villagerarmy.first_aid", care)
                : Component.translatable("hud.villagerarmy.bleeding", Wounds.clock(seconds * 20));
        boolean flash = care == 0 && seconds <= LAST_SECONDS && entity.tickCount / 8 % 2 == 0;
        int color = care > 0 ? 0xFF6BE36B : flash ? 0xFFFFFFFF : 0xFFFF5548;
        // Stays readable from a way off.
        float scale = 0.03F * (float) Math.max(1.0D, distance / 14.0D);
        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getNameTagOffsetY() + (shouldShowName(entity) ? 0.35F : 0.05F), 0.0F);
        poseStack.mulPose(entityRenderDispatcher.cameraOrientation());
        poseStack.scale(-scale, -scale, scale);
        Font font = getFont();
        float x = -font.width(text) / 2.0F;
        if (mine) {
            font.drawInBatch(text, x, 0.0F, color, false, poseStack.last().pose(), buffer, Font.DisplayMode.SEE_THROUGH,
                    0x60000000, LightTexture.FULL_BRIGHT);
        }
        font.drawInBatch(text, x, 0.0F, color, false, poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL,
                mine ? 0 : 0x60000000, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    private static void quad(VertexConsumer quad, Matrix4f matrix, float left, float top, float right, float bottom,
                             int alpha, int light) {
        quad.vertex(matrix, left, top, 0.0F).color(255, 255, 255, alpha).uv(0.0F, 0.0F).uv2(light).endVertex();
        quad.vertex(matrix, left, bottom, 0.0F).color(255, 255, 255, alpha).uv(0.0F, 1.0F).uv2(light).endVertex();
        quad.vertex(matrix, right, bottom, 0.0F).color(255, 255, 255, alpha).uv(1.0F, 1.0F).uv2(light).endVertex();
        quad.vertex(matrix, right, top, 0.0F).color(255, 255, 255, alpha).uv(1.0F, 0.0F).uv2(light).endVertex();
    }

    /** The rank insignia beside the name. */
    @Override
    protected void renderNameTag(RecruitEntity entity, Component name, PoseStack poseStack, MultiBufferSource buffer,
                                 int light) {
        super.renderNameTag(entity, name, poseStack, buffer, light);
        if (!entity.isHired() && entity.getRank() == Rank.PRIVATE_E1) return;
        if (entityRenderDispatcher.distanceToSqr(entity) > NAME_RANGE_SQR) return;
        ResourceLocation insignia = RankInsignia.texture(entity.getRank());
        if (insignia == null) return;
        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getNameTagOffsetY(), 0.0F);
        poseStack.mulPose(entityRenderDispatcher.cameraOrientation());
        poseStack.scale(-0.025F, -0.025F, 0.025F);
        // Same size as a line of text is tall, plus a bit, just left of the name.
        float right = -getFont().width(name) / 2.0F - 2.0F;
        float left = right - 6.0F;
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer quad = buffer.getBuffer(RenderType.text(insignia));
        int alpha = entity.isDiscrete() ? 0x80 : 0xFF;
        quad.vertex(matrix, left, -2.0F, 0.0F).color(255, 255, 255, alpha).uv(0.0F, 0.0F).uv2(light).endVertex();
        quad.vertex(matrix, left, 10.0F, 0.0F).color(255, 255, 255, alpha).uv(0.0F, 1.0F).uv2(light).endVertex();
        quad.vertex(matrix, right, 10.0F, 0.0F).color(255, 255, 255, alpha).uv(1.0F, 1.0F).uv2(light).endVertex();
        quad.vertex(matrix, right, -2.0F, 0.0F).color(255, 255, 255, alpha).uv(1.0F, 0.0F).uv2(light).endVertex();
        poseStack.popPose();
    }

    /** What the recruit just said, in a light bubble above its head that fades out. */
    private void renderSpeechBubble(RecruitEntity entity, float partialTick, PoseStack poseStack, MultiBufferSource buffer) {
        if (entity.level() == null || entityRenderDispatcher.distanceToSqr(entity) > BUBBLE_RANGE_SQR) return;
        SpeechBubbles.Bubble bubble = SpeechBubbles.get(entity.getId(), entity.level().getGameTime());
        if (bubble == null) return;
        float alpha = bubble.alpha(entity.level().getGameTime(), partialTick);
        if (alpha <= 0.05F) return;

        Font font = getFont();
        List<FormattedCharSequence> lines = font.split(bubble.text(), BUBBLE_WIDTH);
        int textAlpha = Math.max(4, (int) (alpha * 255));
        int textColor = textAlpha << 24 | 0x202020;
        int background = (int) (alpha * 0xD8) << 24 | 0xF4F4F4;

        poseStack.pushPose();
        // Above the name tag, so both can be read at once.
        poseStack.translate(0.0F, entity.getNameTagOffsetY() + 0.3F + lines.size() * 0.25F, 0.0F);
        poseStack.mulPose(entityRenderDispatcher.cameraOrientation());
        poseStack.scale(-0.025F, -0.025F, 0.025F);
        Matrix4f matrix = poseStack.last().pose();
        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i);
            float x = -font.width(line) / 2.0F;
            font.drawInBatch(line, x, i * 10.0F, textColor, false, matrix, buffer, Font.DisplayMode.NORMAL,
                    background, LightTexture.FULL_BRIGHT);
        }
        poseStack.popPose();
    }

    /** Held items, except on a soldier that's down, or one with both hands on a wounded comrade. */
    private static class HeldItemLayer extends ItemInHandLayer<RecruitEntity, RecruitModel> {
        HeldItemLayer(RenderLayerParent<RecruitEntity, RecruitModel> parent, ItemInHandRenderer items) {
            super(parent, items);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int light, RecruitEntity entity,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            if (entity.isDown() || entity.isVehicle()) return;
            super.render(poseStack, buffer, light, entity, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
        }
    }

    /** A small barrel on the back of a soldier carrying supplies. */
    private static class SupplyBarrelLayer extends RenderLayer<RecruitEntity, RecruitModel> {
        private static final float SIZE = 0.45F;
        private final BlockRenderDispatcher blocks;

        SupplyBarrelLayer(RenderLayerParent<RecruitEntity, RecruitModel> parent, BlockRenderDispatcher blocks) {
            super(parent);
            this.blocks = blocks;
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int light, RecruitEntity entity,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            if (!entity.isCarryingLoad() || entity.isInvisible()) return;
            poseStack.pushPose();
            getParentModel().body.translateAndRotate(poseStack);
            // Model space is upside down, with the back towards +z.
            poseStack.translate(SIZE / 2.0F, 0.1F + SIZE, 0.2F);
            poseStack.scale(-SIZE, -SIZE, SIZE);
            blocks.renderSingleBlock(Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP), poseStack,
                    buffer, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            poseStack.popPose();
        }
    }

    /** A white armband with a green cross on each arm of a Medic. */
    private static class ArmbandLayer extends RenderLayer<RecruitEntity, RecruitModel> {
        private static final ResourceLocation ARMBAND =
                new ResourceLocation(VillagerArmy.MODID, "textures/entity/medic_armband.png");

        ArmbandLayer(RenderLayerParent<RecruitEntity, RecruitModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int light, RecruitEntity entity,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            if (!entity.isMedic() || entity.isInvisible()) return;
            renderColoredCutoutModel(getParentModel(), ARMBAND, poseStack, buffer, light, entity, 1.0F, 1.0F, 1.0F);
        }
    }

    /** The biome outfit overlay (plains, desert, taiga and so on). */
    private static class VillagerTypeLayer extends RenderLayer<RecruitEntity, RecruitModel> {
        VillagerTypeLayer(RenderLayerParent<RecruitEntity, RecruitModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int light, RecruitEntity entity,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            if (entity.isInvisible()) return;
            ResourceLocation type = ResourceLocation.tryParse(entity.getVillagerTypeId());
            // Only vanilla types are guaranteed to have an outfit texture.
            if (type == null || !"minecraft".equals(type.getNamespace())) {
                type = new ResourceLocation("plains");
            }
            ResourceLocation texture = new ResourceLocation("textures/entity/villager/type/" + type.getPath() + ".png");
            renderColoredCutoutModel(getParentModel(), texture, poseStack, buffer, light, entity, 1.0F, 1.0F, 1.0F);
        }
    }
}
