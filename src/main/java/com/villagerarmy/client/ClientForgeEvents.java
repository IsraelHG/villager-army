package com.villagerarmy.client;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.client.screen.ArmyListScreen;
import com.villagerarmy.client.screen.CommandWheelScreen;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Opens the command wheel when its key is pressed, and keeps soldiers' names readable next to other mods.
 *
 * <p>Big modpacks often put several mods on the same key. Forge then gives a key binding's press to
 * only one of them, so the wheel would sometimes never open and another mod's screen would show up
 * instead. To avoid that, the wheel watches the raw key press itself, opens straight away, and for a
 * moment afterwards stops other mods' screens from replacing it. Players also get a chat note on
 * joining a world listing whatever else shares the key, so they can rebind one of them.
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID, value = Dist.CLIENT)
public final class ClientForgeEvents {
    private static final int MAX_CLASHES_LISTED = 4;

    private ClientForgeEvents() {}

    /** Opens the command wheel or the army list when its key is pressed. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS && ModKeyMappings.COMMAND_WHEEL.matches(event.getKey(), event.getScanCode())) {
            tryOpenWheel();
        } else if (event.getAction() == GLFW.GLFW_PRESS && ModKeyMappings.ARMY_LIST.matches(event.getKey(), event.getScanCode())) {
            tryOpenArmyList();
        }
    }

    /** Lets the command wheel key work when it is bound to a mouse button. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouse(InputEvent.MouseButton.Pre event) {
        if (event.getAction() == GLFW.GLFW_PRESS && ModKeyMappings.COMMAND_WHEEL.matchesMouse(event.getButton())) {
            tryOpenWheel();
        } else if (event.getAction() == GLFW.GLFW_PRESS && ModKeyMappings.ARMY_LIST.matchesMouse(event.getButton())) {
            tryOpenArmyList();
        }
    }

    /**
     * Has the last word on a soldier's name tag. Health bar mods tend to blank out the names of all mobs to
     * draw their own, or hide the tag altogether, which would leave you with an army of strangers.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onNameTag(RenderNameTagEvent event) {
        if (!(event.getEntity() instanceof RecruitEntity soldier)
                || !(event.getEntityRenderer() instanceof RecruitRenderer renderer)) return;
        if (renderer.shouldShowName(soldier)) {
            if (event.getContent().getString().isBlank()) event.setContent(event.getOriginalContent());
            event.setResult(Event.Result.ALLOW);
        } else if (RecruitRenderer.isDrawingPreview()) {
            event.setResult(Event.Result.DENY);
        }
    }

    /** Fallback for anything the raw key events miss. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        while (ModKeyMappings.COMMAND_WHEEL.consumeClick()) {
            tryOpenWheel();
        }
        while (ModKeyMappings.ARMY_LIST.consumeClick()) {
            tryOpenArmyList();
        }
    }

    private static void tryOpenWheel() {
        if (canOpen(ModKeyMappings.COMMAND_WHEEL)) Minecraft.getInstance().setScreen(new CommandWheelScreen());
    }

    private static void tryOpenArmyList() {
        if (canOpen(ModKeyMappings.ARMY_LIST)) Minecraft.getInstance().setScreen(new ArmyListScreen());
    }

    private static boolean canOpen(KeyMapping key) {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen == null && mc.player != null && !mc.player.isSpectator() && mc.getOverlay() == null
                && key.getKeyModifier().isActive(key.getKeyConflictContext());
    }

    /** Right after the wheel opens, a mod sharing its key may try to open its own screen on top. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onScreenOpening(ScreenEvent.Opening event) {
        Screen next = event.getNewScreen();
        if (next == null || next.getClass().getName().startsWith("com.villagerarmy.")) return;
        if (event.getCurrentScreen() instanceof CommandWheelScreen wheel && wheel.isJustOpened()) {
            event.setCanceled(true);
        }
    }

    /** Clears speech bubbles when leaving a world. */
    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        SpeechBubbles.clear();
    }

    /** Warns the player if another mod uses the command wheel key. */
    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        Minecraft mc = Minecraft.getInstance();
        KeyMapping wheel = ModKeyMappings.COMMAND_WHEEL;
        if (wheel.isUnbound()) return;
        List<Component> clashes = new ArrayList<>();
        for (KeyMapping other : mc.options.keyMappings) {
            if (other != wheel && !other.isUnbound() && other.same(wheel)) {
                clashes.add(Component.translatable(other.getName()));
            }
        }
        if (clashes.isEmpty()) return;

        MutableComponent list = Component.empty();
        for (int i = 0; i < Math.min(clashes.size(), MAX_CLASHES_LISTED); i++) {
            if (i > 0) list.append(", ");
            list.append(clashes.get(i));
        }
        if (clashes.size() > MAX_CLASHES_LISTED) {
            list.append(Component.translatable("message.villagerarmy.key_clash.more", clashes.size() - MAX_CLASHES_LISTED));
        }
        event.getPlayer().sendSystemMessage(Component.translatable("message.villagerarmy.key_clash",
                wheel.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.YELLOW), list.withStyle(ChatFormatting.GRAY))
                .withStyle(ChatFormatting.GOLD));
    }
}
