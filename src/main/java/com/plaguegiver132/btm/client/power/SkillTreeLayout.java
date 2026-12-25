package com.plaguegiver132.btm.client.power;

/** Pure layout math for {@link SkillTreeTab}: grid cells to canvas pixels, panning, and how a node is drawn. */
public final class SkillTreeLayout {
    /** Grid step, node size and the empty border round the tree, in GUI pixels. */
    public static final int CELL = 36, NODE = 24, MARGIN = 6;

    public enum NodeState { OWNED, AVAILABLE, UNAFFORDABLE, GATED, LOCKED }

    private SkillTreeLayout() {}

    /** The left (or top) edge of the node at {@code grid} in a view starting at {@code viewStart}, panned by {@code pan}. */
    public static int toScreen(int grid, int minGrid, int viewStart, int pan) {
        return viewStart + MARGIN + (grid - minGrid) * CELL - pan;
    }

    /** The tree's width (or height) from its lowest to its highest grid cell. */
    public static int contentSize(int minGrid, int maxGrid) {
        return (maxGrid - minGrid) * CELL + NODE + 2 * MARGIN;
    }

    /** Content that fits is centred (a negative pan); larger content can't be panned past either edge. */
    public static int clampPan(int pan, int content, int view) {
        return content <= view ? -(view - content) / 2 : Math.clamp(pan, 0, content - view);
    }

    /** Owned first; then unmet requires lock it, an unmet condition or mastery gates it, too little to pay leaves it unaffordable. */
    public static NodeState state(boolean owned, boolean requiresMet, boolean gateMet, boolean canPay) {
        if (owned) return NodeState.OWNED;
        if (!requiresMet) return NodeState.LOCKED;
        if (!gateMet) return NodeState.GATED;
        return canPay ? NodeState.AVAILABLE : NodeState.UNAFFORDABLE;
    }
}
