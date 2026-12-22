package com.villagerarmy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.client.screen.CommandWheelScreen;
import com.villagerarmy.supply.Depot;
import com.villagerarmy.supply.DepotData;
import com.villagerarmy.supply.DepotType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Names over your upkeep chests and armories: on the one you look at, and on all of them, through
 * walls, while the command wheel is open.
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID, value = Dist.CLIENT)
public final class DepotLabels {
    private static final double RANGE = 96.0D;
    private static final int GOLD = 0xFFFFC94A;
    private static final int GREEN = 0xFF9BE07A;
    private static final int BLUE = 0xFF8FC7FF;

    private static List<Depot> depots = List.of();

    private DepotLabels() {}

    /** The depots the server last told us about. */
    public static void set(List<Depot> list) {
        depots = List.copyOf(list);
    }

    /** Forget them on leaving a world. */
    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        depots = List.of();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || depots.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.options.hideGui) return;
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        if (mc.screen instanceof CommandWheelScreen) {
            for (Depot depot : depots) {
                if (Vec3.atCenterOf(depot.pos()).closerThan(cam, RANGE)) draw(event, buffer, mc, depot, true);
            }
        } else if (mc.screen == null && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos looked = hit.getBlockPos();
            for (Depot depot : depots) {
                if (depot.pos().equals(looked) || depot.pos().equals(DepotData.otherHalf(mc.level, looked))) {
                    draw(event, buffer, mc, depot, false);
                    break;
                }
            }
        }
        buffer.endBatch();
    }

    private static void draw(RenderLevelStageEvent event, MultiBufferSource buffer, Minecraft mc, Depot depot, boolean throughWalls) {
        Vec3 cam = event.getCamera().getPosition();
        Vec3 at = Vec3.atCenterOf(depot.pos()).add(0.0D, 0.85D, 0.0D).subtract(cam);
        // Far labels grow with distance, so they stay readable from across the base.
        float scale = 0.025F * (float) Math.max(1.0D, at.length() / 12.0D);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(event.getCamera().rotation());
        pose.scale(-scale, -scale, scale);
        Component text = Component.translatable(depot.type().translationKey(depot.main()));
        int color = depot.main() ? GOLD : depot.type() == DepotType.ARMORY ? BLUE : GREEN;
        Font font = mc.font;
        font.drawInBatch(text, -font.width(text) / 2.0F, 0.0F, color, false, pose.last().pose(), buffer,
                throughWalls ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL, 0x80000000, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
