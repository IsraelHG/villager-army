package com.villagerarmy.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** Key bindings. They appear under "Villager Army" in Options > Controls > Key Binds. */
public final class ModKeyMappings {
    public static final String CATEGORY = "key.categories.villagerarmy";

    /** Hold to open the command wheel; release over a command to give it. */
    public static final KeyMapping COMMAND_WHEEL = new KeyMapping("key.villagerarmy.command_wheel",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);

    /** Opens the army list, and closes it again. */
    public static final KeyMapping ARMY_LIST = new KeyMapping("key.villagerarmy.army_list",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_SEMICOLON, CATEGORY);

    private ModKeyMappings() {}

    /**
     * Whether the wheel key is physically held right now. Key bindings stop updating while a screen
     * is open, so the wheel asks GLFW directly. Works for keyboard keys and mouse buttons.
     */
    public static boolean isWheelKeyHeld() {
        InputConstants.Key key = COMMAND_WHEEL.getKey();
        long window = Minecraft.getInstance().getWindow().getWindow();
        if (key.getValue() == InputConstants.UNKNOWN.getValue()) return false;
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        return InputConstants.isKeyDown(window, key.getValue());
    }
}
