package com.villagerarmy.client.screen;

import com.villagerarmy.army.ArmyData;
import com.villagerarmy.network.GroupManagePacket;
import com.villagerarmy.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/**
 * Names a new group, or renames or deletes one, from the command wheel. A new group can take in the
 * soldiers the wheel had selected (say, all the crossbowmen in range) as it's made.
 */
public class GroupEditScreen extends Screen {
    private static final int W = 200;

    /** The group being edited, or 0 when making a new one. */
    private final int groupId;
    private final String oldName;
    /** For a new group: the selector whose soldiers join it, how many, and what it's called. */
    private final int from;
    private final int fromCount;
    @Nullable private final Component fromName;

    private EditBox nameBox;
    @Nullable private Checkbox addSelected;
    private boolean confirmDelete;

    private GroupEditScreen(int groupId, String oldName, int from, int fromCount, @Nullable Component fromName) {
        super(Component.translatable(groupId == 0 ? "screen.villagerarmy.group.new" : "screen.villagerarmy.group.edit"));
        this.groupId = groupId;
        this.oldName = oldName;
        this.from = from;
        this.fromCount = fromCount;
        this.fromName = fromName;
    }

    /** A screen for making a new group, offering to add the soldiers currently selected. */
    public static GroupEditScreen create(int from, int fromCount, Component fromName) {
        return new GroupEditScreen(0, "", from, fromCount, fromName);
    }

    /** A screen for renaming or deleting an existing group. */
    public static GroupEditScreen edit(int groupId, @Nullable String name) {
        return new GroupEditScreen(groupId, name == null ? "" : name, -1, 0, null);
    }

    @Override
    protected void init() {
        int left = (width - W) / 2;
        int top = height / 2 - 40;
        nameBox = new EditBox(font, left, top, W, 20, Component.translatable("screen.villagerarmy.group.name"));
        nameBox.setMaxLength(ArmyData.GROUP_NAME_LENGTH);
        nameBox.setValue(oldName);
        nameBox.setHint(Component.translatable("screen.villagerarmy.group.name"));
        addRenderableWidget(nameBox);
        setInitialFocus(nameBox);

        int y = top + 26;
        if (groupId == 0 && fromName != null && fromCount > 0) {
            addSelected = new Checkbox(left, y, W, 20,
                    Component.translatable("screen.villagerarmy.group.add_selected", fromCount, fromName), true);
            addRenderableWidget(addSelected);
            y += 26;
        }
        int third = (W - 4) / 3;
        addRenderableWidget(Button.builder(Component.translatable(groupId == 0 ? "screen.villagerarmy.group.create"
                : "screen.villagerarmy.group.save"), b -> save()).bounds(left, y, third, 20).build());
        if (groupId != 0) {
            addRenderableWidget(Button.builder(Component.translatable("screen.villagerarmy.group.delete"), b -> delete())
                    .bounds(left + third + 2, y, third, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(left + 2 * (third + 2), y, third, 20).build());
    }

    private void save() {
        String name = nameBox.getValue().trim();
        if (name.isEmpty()) return;
        if (groupId == 0) {
            int joining = addSelected != null && addSelected.selected() ? from : -1;
            ModNetwork.CHANNEL.sendToServer(new GroupManagePacket(GroupManagePacket.Action.CREATE, 0, name, joining));
        } else {
            ModNetwork.CHANNEL.sendToServer(new GroupManagePacket(GroupManagePacket.Action.RENAME, groupId, name, -1));
        }
        onClose();
    }

    /** Takes two clicks, so a group isn't deleted by accident. */
    private void delete() {
        if (!confirmDelete) {
            confirmDelete = true;
            return;
        }
        ModNetwork.CHANNEL.sendToServer(new GroupManagePacket(GroupManagePacket.Action.DELETE, groupId, "", -1));
        onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
            save();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, height / 2 - 58, 0xFFFFFF);
        if (confirmDelete) {
            g.drawCenteredString(font, Component.translatable("screen.villagerarmy.group.confirm_delete", oldName),
                    width / 2, height / 2 + 40, 0xFF6B6B);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
