package com.villagerarmy.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/** What each recruit is saying right now, for the bubble over its head. Client side only. */
public final class SpeechBubbles {
    /** Fade out over the last half second. */
    public static final int FADE_TICKS = 10;

    private static final Map<Integer, Bubble> BUBBLES = new HashMap<>();

    /** A line of speech shown over a recruit's head until {@code expiresAt}. */
    public record Bubble(Component text, long shownAt, long expiresAt) {
        /** 1 while fully shown, dropping to 0 as it fades out. */
        public float alpha(long now, float partialTick) {
            float left = expiresAt - now - partialTick;
            return Math.max(0.0F, Math.min(1.0F, left / FADE_TICKS));
        }
    }

    private SpeechBubbles() {}

    /** Shows a speech bubble over the entity with this id, replacing any it already has. */
    public static void show(int entityId, Component text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        // Long enough to read: three seconds plus a little per letter, at most eight.
        int ticks = Math.min(160, 60 + text.getString().length() * 2);
        BUBBLES.put(entityId, new Bubble(text, now, now + ticks));
    }

    /** The bubble currently shown over this entity, or null if there is none. */
    @Nullable
    public static Bubble get(int entityId, long now) {
        Bubble bubble = BUBBLES.get(entityId);
        if (bubble == null) return null;
        if (now >= bubble.expiresAt || now < bubble.shownAt) {
            BUBBLES.remove(entityId);
            return null;
        }
        return bubble;
    }

    /** Removes every speech bubble. */
    public static void clear() {
        BUBBLES.clear();
    }
}
