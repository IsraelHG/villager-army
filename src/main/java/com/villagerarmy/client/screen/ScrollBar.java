package com.villagerarmy.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * The scroll bar beside a list that shows a fixed number of rows at a time. The screen passes its mouse
 * events on and draws the rows from {@link #offset()} down.
 */
final class ScrollBar {
    static final int WIDTH = 6;
    private static final int MIN_HANDLE = 12;

    private final int visible;
    private final int height;
    private int x;
    private int y;
    private int rows;
    private int offset;
    private boolean dragging;

    /** A bar for a list {@code height} pixels tall that shows {@code visible} rows. */
    ScrollBar(int visible, int height) {
        this.visible = visible;
        this.height = height;
    }

    /** Puts the bar's top left corner somewhere else. */
    void moveTo(int x, int y) {
        this.x = x;
        this.y = y;
    }

    /** Sets how many rows the list has in all. */
    void setRows(int rows) {
        this.rows = rows;
        offset = Mth.clamp(offset, 0, max());
    }

    /** The first row to show. */
    int offset() {
        return offset;
    }

    void toTop() {
        offset = 0;
    }

    boolean isDragging() {
        return dragging;
    }

    private int max() {
        return Math.max(0, rows - visible);
    }

    private int handle() {
        return Math.max(MIN_HANDLE, height * visible / Math.max(visible, rows));
    }

    void scroll(double delta, int step) {
        offset = Mth.clamp(offset - (int) Math.signum(delta) * step, 0, max());
    }

    /** Takes a click if it's on the bar. */
    boolean click(double mouseX, double mouseY) {
        if (max() == 0 || !GuiDraw.isOver((int) mouseX, (int) mouseY, x, y, WIDTH, height)) return false;
        dragging = true;
        drag(mouseY);
        return true;
    }

    /** Moves the handle while it's held. Returns false if it isn't. */
    boolean drag(double mouseY) {
        if (!dragging) return false;
        double at = (mouseY - y - handle() / 2.0D) / Math.max(1, height - handle());
        offset = Mth.clamp((int) Math.round(at * max()), 0, max());
        return true;
    }

    void release() {
        dragging = false;
    }

    /** Draws the bar, unless everything fits. */
    void draw(GuiGraphics g) {
        if (max() == 0) return;
        int top = y + (height - handle()) * offset / max();
        g.fill(x, y, x + WIDTH, y + height, 0xFF202020);
        g.fill(x, top, x + WIDTH, top + handle(), dragging ? 0xFFC0C0C0 : 0xFF8A8A8A);
    }
}
