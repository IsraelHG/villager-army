package com.villagerarmy.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.villagerarmy.VillagerArmy;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

/**
 * Draws the attack order's area on the ground: a red ring hugging the terrain. It shows while the
 * Attack order is highlighted on the command wheel, and for a few seconds after it is given, so you
 * can see which mobs your soldiers will go for first.
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID, value = Dist.CLIENT)
public final class AttackAreaRenderer {
    private static final int SEGMENTS = 64;
    private static final float HALF_WIDTH = 0.09F;
    private static final long LINGER_MILLIS = 3000L;

    @Nullable private static Vec3 previewCenter;
    private static double previewRadius;
    private static long previewFrameMillis;
    @Nullable private static Vec3 lingerCenter;
    private static double lingerRadius;
    private static long lingerUntil;

    private AttackAreaRenderer() {}

    /** Shows the ring this frame. The wheel calls it every frame while Attack is highlighted. */
    public static void preview(Vec3 center, double radius) {
        previewCenter = center;
        previewRadius = radius;
        previewFrameMillis = Util.getMillis();
    }

    /** Keeps the ring up for a few seconds after the order is given. */
    public static void linger(Vec3 center, double radius) {
        lingerCenter = center;
        lingerRadius = radius;
        lingerUntil = Util.getMillis() + LINGER_MILLIS;
    }

    /**
     * Draws the attack circle on the ground while the Attack order is highlighted and for a few
     * seconds after.
     */
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = Util.getMillis();
        Vec3 center = null;
        double radius = 0.0D;
        float alpha = 0.85F;
        if (previewCenter != null && now - previewFrameMillis < 150L) {
            center = previewCenter;
            radius = previewRadius;
        } else if (lingerCenter != null && now < lingerUntil) {
            center = lingerCenter;
            radius = lingerRadius;
            alpha = 0.85F * Mth.clamp((lingerUntil - now) / 1000.0F, 0.0F, 1.0F);
        }
        if (center == null) return;
        // A slow pulse so it reads as an order rather than part of the world.
        float pulse = 0.75F + 0.25F * Mth.sin(now / 160.0F);
        drawRing(event.getPoseStack(), event.getCamera(), mc.level, center, radius, alpha * pulse);
    }

    private static void drawRing(PoseStack pose, Camera camera, ClientLevel level, Vec3 center, double radius, float alpha) {
        Vec3 cam = camera.getPosition();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f matrix = pose.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        int a = (int) (Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F);
        double[] xs = new double[SEGMENTS + 1];
        double[] zs = new double[SEGMENTS + 1];
        double[] ys = new double[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = i * (Math.PI * 2.0D / SEGMENTS);
            xs[i] = center.x + Math.cos(angle) * radius;
            zs[i] = center.z + Math.sin(angle) * radius;
            ys[i] = groundY(level, xs[i], zs[i], center.y) + 0.05D;
        }
        for (int i = 0; i < SEGMENTS; i++) {
            band(buffer, matrix, center, xs[i], ys[i], zs[i], xs[i + 1], ys[i + 1], zs[i + 1], a);
        }
        // A small cross at the centre.
        double cy = groundY(level, center.x, center.z, center.y) + 0.05D;
        cross(buffer, matrix, center.x, cy, center.z, a);

        Tesselator.getInstance().end();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    /** One piece of the ring: a flat band between two points on the circle. */
    private static void band(BufferBuilder buffer, Matrix4f m, Vec3 c, double x1, double y1, double z1,
                             double x2, double y2, double z2, int a) {
        Vec3 out1 = new Vec3(x1 - c.x, 0.0D, z1 - c.z).normalize().scale(HALF_WIDTH);
        Vec3 out2 = new Vec3(x2 - c.x, 0.0D, z2 - c.z).normalize().scale(HALF_WIDTH);
        vertex(buffer, m, x1 - out1.x, y1, z1 - out1.z, a);
        vertex(buffer, m, x1 + out1.x, y1, z1 + out1.z, a);
        vertex(buffer, m, x2 + out2.x, y2, z2 + out2.z, a);
        vertex(buffer, m, x2 - out2.x, y2, z2 - out2.z, a);
    }

    private static void cross(BufferBuilder buffer, Matrix4f m, double x, double y, double z, int a) {
        double l = 0.45D;
        double w = HALF_WIDTH;
        vertex(buffer, m, x - l, y, z - w, a);
        vertex(buffer, m, x - l, y, z + w, a);
        vertex(buffer, m, x + l, y, z + w, a);
        vertex(buffer, m, x + l, y, z - w, a);
        vertex(buffer, m, x - w, y, z - l, a);
        vertex(buffer, m, x + w, y, z - l, a);
        vertex(buffer, m, x + w, y, z + l, a);
        vertex(buffer, m, x - w, y, z + l, a);
    }

    private static void vertex(BufferBuilder buffer, Matrix4f m, double x, double y, double z, int a) {
        buffer.vertex(m, (float) x, (float) y, (float) z).color(235, 60, 50, a).endVertex();
    }

    /** The top of the ground at a point, searched a few blocks above and below the centre's height. */
    private static double groundY(ClientLevel level, double x, double z, double nearY) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int top = Mth.floor(nearY) + 4;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = top; y >= top - 10; y--) {
            pos.set(bx, y, bz);
            var shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                pos.set(bx, y + 1, bz);
                if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return y + shape.max(net.minecraft.core.Direction.Axis.Y);
            }
        }
        return nearY;
    }
}
