package com.villagerarmy.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.item.PatrolOrdersItem;
import com.villagerarmy.patrol.PatrolRoute;
import com.villagerarmy.patrol.RoutePoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Draws the route on the Patrol Orders in your hand, so you can see it while you plan it:
 * <ul>
 *   <li>a line along the ground, gold where soldiers walk, orange where they run, blue where they
 *       sneak and pale blue where they swim (faint on the way back to the start of a loop);</li>
 *   <li>a white square at the start, a red one at each stop, and a green mark at each jump.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID, value = Dist.CLIENT)
public final class RouteRenderer {
    private static final float HALF_WIDTH = 0.06F;
    /** Only the part of the route this close to the camera is drawn. */
    private static final double RANGE = 64.0D;
    private static final double LIFT = 0.06D;

    private RouteRenderer() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ItemStack orders = PatrolOrdersItem.held(mc.player);
        if (orders.isEmpty()) return;
        PatrolRoute route = PatrolOrdersItem.getRoute(orders);
        if (route.isEmpty() || !route.isIn(mc.level)) return;

        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = pose.last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        double rangeSqr = RANGE * RANGE;
        for (int i = 1; i < route.size(); i++) {
            RoutePoint a = route.get(i - 1);
            RoutePoint b = route.get(i);
            if (a.distanceToSqr(cam.x, cam.y, cam.z) > rangeSqr && b.distanceToSqr(cam.x, cam.y, cam.z) > rangeSqr) continue;
            band(buffer, m, a, b, colorOf(b.gait()), 200);
        }
        if (route.mode() == PatrolRoute.Mode.LOOP && route.size() > 2) {
            band(buffer, m, route.get(route.size() - 1), route.get(0), colorOf(route.get(0).gait()), 70);
        }
        for (int i = 0; i < route.size(); i++) {
            RoutePoint p = route.get(i);
            if (p.distanceToSqr(cam.x, cam.y, cam.z) > rangeSqr) continue;
            if (i == 0) square(buffer, m, p, 0.3D, 0xFFFFFF, 230);
            if (p.pause() > 0) square(buffer, m, p, 0.22D, 0xE03030, 230);
            if (p.has(RoutePoint.JUMP)) square(buffer, m, p, 0.14D, 0x40D040, 230);
        }

        Tesselator.getInstance().end();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private static int colorOf(int gait) {
        if ((gait & RoutePoint.SNEAK) != 0) return 0x4080E0;
        if ((gait & RoutePoint.SWIM) != 0) return 0x80D0F0;
        if ((gait & RoutePoint.RUN) != 0) return 0xF07030;
        return 0xE8C040;
    }

    /** A flat strip along the ground from one point to the next. */
    private static void band(BufferBuilder buffer, Matrix4f m, RoutePoint a, RoutePoint b, int rgb, int alpha) {
        double dx = b.x() - a.x();
        double dz = b.z() - a.z();
        double length = Math.sqrt(dx * dx + dz * dz);
        double sx = length < 1.0E-4D ? HALF_WIDTH : -dz / length * HALF_WIDTH;
        double sz = length < 1.0E-4D ? 0.0D : dx / length * HALF_WIDTH;
        double ay = a.y() + LIFT;
        double by = b.y() + LIFT;
        vertex(buffer, m, a.x() - sx, ay, a.z() - sz, rgb, alpha);
        vertex(buffer, m, a.x() + sx, ay, a.z() + sz, rgb, alpha);
        vertex(buffer, m, b.x() + sx, by, b.z() + sz, rgb, alpha);
        vertex(buffer, m, b.x() - sx, by, b.z() - sz, rgb, alpha);
    }

    private static void square(BufferBuilder buffer, Matrix4f m, RoutePoint p, double half, int rgb, int alpha) {
        double y = p.y() + LIFT + 0.01D;
        vertex(buffer, m, p.x() - half, y, p.z() - half, rgb, alpha);
        vertex(buffer, m, p.x() - half, y, p.z() + half, rgb, alpha);
        vertex(buffer, m, p.x() + half, y, p.z() + half, rgb, alpha);
        vertex(buffer, m, p.x() + half, y, p.z() - half, rgb, alpha);
    }

    private static void vertex(BufferBuilder buffer, Matrix4f m, double x, double y, double z, int rgb, int alpha) {
        buffer.vertex(m, (float) x, (float) y, (float) z).color(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, alpha).endVertex();
    }
}
