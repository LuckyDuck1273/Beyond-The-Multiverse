package com.plaguegiver132.btm.client.power;

/** Pure layout math for {@link PowersScreen}. */
public final class PowersLayout {
    private PowersLayout() {}

    /** The list index under {@code mouseY}, or -1 above the list or past its last row. */
    public static int rowAt(double mouseY, int listTop, int rowHeight, int scroll, int count) {
        if (mouseY < listTop) return -1;
        int index = (int) ((mouseY - listTop) / rowHeight) + scroll;
        return index < count ? index : -1;
    }

    public static int maxScroll(int count, int visibleRows) {
        return Math.max(0, count - visibleRows);
    }

    /** Left edge of slot {@code index} in a row of {@code slots} centred on {@code centreX}. */
    public static int slotX(int index, int slots, int centreX, int slotSize, int gap) {
        int total = slots * slotSize + (slots - 1) * gap;
        return centreX - total / 2 + index * (slotSize + gap);
    }

    /** Up to 420 wide with 8 px of screen each side; never narrower than the old fixed 316 (or the screen less 4 px). */
    public static int panelWidth(int guiWidth) {
        return Math.max(Math.min(guiWidth - 16, 420), Math.min(316, guiWidth - 4));
    }

    /** Up to 300 tall with 8 px of screen above and below; never shorter than the old 248 (or the screen less 8 px). */
    public static int panelHeight(int guiHeight) {
        return Math.max(Math.min(guiHeight - 16, 300), Math.min(248, guiHeight - 8));
    }

    /** The tab {@code delta} steps from {@code tab}, wrapping round {@code tabs}. */
    public static int nextTab(int tab, int delta, int tabs) {
        return Math.floorMod(tab + delta, tabs);
    }
}
