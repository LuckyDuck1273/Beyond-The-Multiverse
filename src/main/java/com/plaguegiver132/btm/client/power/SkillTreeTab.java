package com.plaguegiver132.btm.client.power;

import static com.plaguegiver132.btm.client.power.PowersUi.DIM;
import static com.plaguegiver132.btm.client.power.PowersUi.GOLD;
import static com.plaguegiver132.btm.client.power.PowersUi.TEXT;
import static com.plaguegiver132.btm.client.power.PowersUi.WHITE;
import static com.plaguegiver132.btm.client.power.PowersUi.inside;
import static com.plaguegiver132.btm.client.power.SkillTreeLayout.NODE;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.lwjgl.glfw.GLFW;

import com.plaguegiver132.btm.client.hologram.HologramRenderer;
import com.plaguegiver132.btm.client.power.SkillTreeLayout.NodeState;
import com.plaguegiver132.btm.network.BuySkillPayload;
import com.plaguegiver132.btm.network.PowerSyncPayload.MasteryView;
import com.plaguegiver132.btm.network.PowerSyncPayload.NodeView;
import com.plaguegiver132.btm.network.PowerSyncPayload.PowerView;
import com.plaguegiver132.btm.network.PowerSyncPayload.TreeView;
import com.plaguegiver132.btm.network.ResetSkillTreePayload;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Every owned power in a picker column on the left (dimmed without a tree); for the shown one (picked, else the selected
 * power) a header with its name, currency, mastery and Reset, over its skill tree on a scissored canvas. Drag to pan,
 * the wheel pans down (Shift: across), click a node to buy it. The server decides every buy and reset and answers a
 * refusal on the action bar; what is drawn is always the last sync.
 */
final class SkillTreeTab implements PowersTab {
    private static final int CELL = 24, CELL_STEP = 28, ICON = 16, PICKER_W = CELL + 6, HEAD_H = 28, GAP = 4, PAD = 6;
    private static final int BUTTON_H = 16, MASTERY_W = 64, DRAG = 3, WHEEL = 20, CONFIRM_MS = 3000, FRAME = 2, RED = 0xFFFF6A6A;

    private final Font font = Minecraft.getInstance().font;
    /** The body rectangle of the last frame, for hit tests. */
    private int x, y, w, h;
    /** The picked power, by id so a new sync keeps it; null shows the selected power. */
    private ResourceLocation power;
    /** The power shown last frame: when it changes the tree is re-centred and a pending reset forgotten. */
    private ResourceLocation lastShown;
    private int pickerScroll;
    /** In fractions of a pixel, as drags move by fractions at most GUI scales; clamped like {@link SkillTreeLayout#clampPan}. */
    private double panX, panY;
    private boolean centre;
    /** The shown tree's lowest grid cell and size in pixels, from the last frame; size 0 without a tree. */
    private int minX, minY, contentW, contentH;
    /** Until when (in {@link Util#getMillis}) a second click on Reset sends it. */
    private long confirmUntil;
    /** A left press in the canvas: where, and the node under it (null for none). */
    private boolean pressed, dragging;
    private double pressX, pressY;
    private String pressNode;

    @Override
    public Component title() {
        return Component.translatable("screen.btm.powers.tab.skills");
    }

    @Override
    public void refresh() {
        pickerScroll = Math.min(pickerScroll, maxPickerScroll());
        if (power != null && powers().stream().noneMatch(view -> view.id().equals(power))) power = null;
    }

    @Override
    public void hidden() {
        pressed = dragging = false;
    }

    // ---- layout ----

    private static List<PowerView> powers() {
        return ClientPowers.unlocked();
    }

    /** The picked power, else the selected one, else the first; empty only with no powers. */
    private Optional<PowerView> shown() {
        List<PowerView> powers = powers();
        return powers.stream().filter(view -> view.id().equals(power)).findFirst().or(ClientPowers::selected).or(() -> powers.stream().findFirst());
    }

    private int pickerRows() {
        return Math.max(1, (h + CELL_STEP - CELL) / CELL_STEP);
    }

    private int maxPickerScroll() {
        return PowersLayout.maxScroll(powers().size(), pickerRows());
    }

    /** The picker power under the mouse (the gap below a cell counts as the cell), or -1. */
    private int pickerAt(double mx, double my) {
        if (mx < x || mx >= x + CELL || my >= y + pickerRows() * CELL_STEP) return -1;
        return PowersLayout.rowAt(my, y, CELL_STEP, pickerScroll, powers().size());
    }

    private int canvasX() {
        return x + PICKER_W;
    }

    private int canvasY() {
        return y + HEAD_H + GAP;
    }

    private int canvasW() {
        return w - PICKER_W;
    }

    private int canvasH() {
        return h - HEAD_H - GAP;
    }

    private boolean inCanvas(double mx, double my) {
        return inside(mx, my, canvasX() + FRAME, canvasY() + FRAME, canvasW() - 2 * FRAME, canvasH() - 2 * FRAME);
    }

    private boolean confirming() {
        return Util.getMillis() < confirmUntil;
    }

    private int labelW(String key) {
        return font.width(Component.translatable(key)) + 2 * PAD;
    }

    /** Reset is sized to its label: it grows left over the mastery while it waits for the second click. */
    private int buttonW() {
        return labelW(confirming() ? "screen.btm.skills.reset_confirm" : "screen.btm.skills.reset");
    }

    private int buttonX() {
        return x + w - PAD - buttonW();
    }

    private int buttonY() {
        return y + (HEAD_H - BUTTON_H) / 2;
    }

    private int nodeX(NodeView node) {
        return SkillTreeLayout.toScreen(node.x(), minX, canvasX(), (int) Math.round(panX));
    }

    private int nodeY(NodeView node) {
        return SkillTreeLayout.toScreen(node.y(), minY, canvasY(), (int) Math.round(panY));
    }

    private NodeView nodeAt(TreeView tree, double mx, double my) {
        if (!inCanvas(mx, my)) return null;
        for (NodeView node : tree.nodes())
            if (inside(mx, my, nodeX(node), nodeY(node), NODE, NODE)) return node;
        return null;
    }

    private static int playerLevels() {
        return Minecraft.getInstance().player == null ? 0 : Minecraft.getInstance().player.experienceLevel;
    }

    private static double clamp(double pan, int content, int view) {
        return Mth.clamp(pan, SkillTreeLayout.clampPan(Integer.MIN_VALUE, content, view), SkillTreeLayout.clampPan(Integer.MAX_VALUE, content, view));
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || powers().isEmpty()) return false;
        int cell = pickerAt(mx, my);
        if (cell >= 0) {
            power = powers().get(cell).id();
            return true;
        }
        PowerView view = shown().orElseThrow();
        if (view.tree().isEmpty()) return false;
        if (inside(mx, my, buttonX(), buttonY(), buttonW(), BUTTON_H)) {
            if (confirming()) {
                PacketDistributor.sendToServer(new ResetSkillTreePayload(view.id()));
                confirmUntil = 0;
            } else {
                confirmUntil = Util.getMillis() + CONFIRM_MS;
            }
            return true;
        }
        if (!inCanvas(mx, my)) return false;
        NodeView node = nodeAt(view.tree().get(), mx, my);
        pressed = true;
        dragging = false;
        pressX = mx;
        pressY = my;
        pressNode = node == null ? null : node.id();
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!pressed || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (!dragging && Math.hypot(mx - pressX, my - pressY) > DRAG) {
            dragging = true;
            dx = mx - pressX; // catch up with the cursor
            dy = my - pressY;
        }
        if (dragging) {
            panX = clamp(panX - dx, contentW, canvasW());
            panY = clamp(panY - dy, contentH, canvasH());
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (!pressed || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        pressed = false;
        if (!dragging && Math.hypot(mx - pressX, my - pressY) <= DRAG) shown().ifPresent(view -> view.tree().ifPresent(tree -> {
            NodeView node = nodeAt(tree, mx, my);
            if (node != null && node.id().equals(pressNode) && !node.owned()) PacketDistributor.sendToServer(new BuySkillPayload(view.id(), node.id()));
        }));
        dragging = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (inside(mx, my, x, y, PICKER_W, h)) {
            pickerScroll = Mth.clamp(pickerScroll - (int) Math.signum(sy), 0, maxPickerScroll());
            return true;
        }
        if (contentW == 0 || !inCanvas(mx, my)) return false;
        double amount = (sy != 0 ? sy : sx) * WHEEL;
        if (Screen.hasShiftDown() || sy == 0) panX = clamp(panX - amount, contentW, canvasW()); // macOS sends Shift+wheel as sx
        else panY = clamp(panY - amount, contentH, canvasH());
        return true;
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        List<PowerView> powers = powers();
        if (powers.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("screen.btm.skills.no_powers"), x + w / 2, y + h / 2 - 4, TEXT);
            return;
        }
        PowerView view = shown().orElseThrow();
        if (!view.id().equals(lastShown)) {
            lastShown = view.id();
            centre = true;
            confirmUntil = 0;
            pressed = dragging = false;
            int index = powers.indexOf(view); // scroll the picker to it
            pickerScroll = Mth.clamp(pickerScroll, index - pickerRows() + 1, index);
        }
        pickerScroll = Mth.clamp(pickerScroll, 0, maxPickerScroll());

        int hoveredCell = pickerAt(mouseX, mouseY);
        renderPicker(g, powers, view, hoveredCell);
        renderHeader(g, view, mouseX, mouseY);
        HologramRenderer.ui(g, "inset", canvasX(), canvasY(), canvasW(), canvasH());
        List<Component> card = null;
        if (view.tree().isPresent()) {
            card = renderTree(g, view, view.tree().get(), mouseX, mouseY);
        } else {
            contentW = contentH = 0;
            g.drawCenteredString(font, Component.translatable("screen.btm.skills.none"), canvasX() + canvasW() / 2, canvasY() + canvasH() / 2 - 4, DIM);
        }
        if (hoveredCell >= 0 && !dragging) {
            PowerView hovered = powers.get(hoveredCell);
            card = hovered.tree().isPresent() ? List.of(hovered.name())
                    : List.of(hovered.name(), Component.translatable("screen.btm.skills.none").withColor(DIM));
        }
        if (card != null) PowersUi.card(g, font, card, mouseX, mouseY, g.guiWidth(), g.guiHeight());
    }

    private void renderPicker(GuiGraphics g, List<PowerView> powers, PowerView shown, int hovered) {
        int rows = pickerRows();
        for (int i = pickerScroll; i < Math.min(powers.size(), pickerScroll + rows); i++) {
            PowerView view = powers.get(i);
            int cy = y + (i - pickerScroll) * CELL_STEP;
            HologramRenderer.ui(g, view.id().equals(shown.id()) ? "socket_selected" : i == hovered ? "socket_hover" : "socket", x, cy, CELL, CELL);
            boolean dim = view.tree().isEmpty();
            if (dim) g.setColor(0.5f, 0.5f, 0.5f, 1);
            HologramRenderer.sprite(g, view.icon(), x + (CELL - ICON) / 2, cy + (CELL - ICON) / 2, ICON, ICON);
            if (dim) g.setColor(1, 1, 1, 1);
        }
        PowersUi.scrollbar(g, x + CELL + 2, y, 2, rows * CELL_STEP - (CELL_STEP - CELL), rows, powers.size(), pickerScroll, maxPickerScroll()); // in the gap right of the cells
    }

    /** Name over the currency on the left; on the right "Mastery N" over its bar, then Reset. */
    private void renderHeader(GuiGraphics g, PowerView view, int mouseX, int mouseY) {
        int hx = canvasX(), left = hx + PAD, right = x + w - PAD;
        HologramRenderer.ui(g, "inset", hx, y, canvasW(), HEAD_H);
        Optional<TreeView> tree = view.tree();
        Optional<MasteryView> mastery = view.mastery();
        Component level = mastery.map(m -> (Component) Component.translatable("screen.btm.powers.mastery", m.level())).orElse(Component.empty());
        int masteryW = mastery.isPresent() ? Math.max(MASTERY_W, font.width(level)) : 0;
        int restW = labelW("screen.btm.skills.reset");
        // The widest the right side gets (resting Reset and mastery, or the asking Reset), so the name never moves.
        int block = tree.isEmpty() ? 0 : Math.max(restW + (masteryW > 0 ? masteryW + 8 : 0), labelW("screen.btm.skills.reset_confirm")) + 8;
        int textW = right - block - left;
        g.drawString(font, PowersUi.fit(font, view.name(), textW), left, y + 5, WHITE);
        if (tree.isEmpty()) return;

        Component funds = tree.get().xpLevels() ? Component.translatable("screen.btm.skills.levels", playerLevels())
                : Component.translatable(tree.get().points() == 1 ? "screen.btm.skills.point" : "screen.btm.skills.points", tree.get().points());
        g.drawString(font, PowersUi.fit(font, funds, textW), left, y + 16, GOLD);

        boolean asking = confirming();
        if (mastery.isPresent() && !asking) {
            int mx = right - restW - 8 - masteryW;
            g.drawString(font, level, mx, y + 5, mastery.get().next() <= 0 ? GOLD : TEXT);
            PowersUi.masteryBar(g, mx, y + 18, masteryW, mastery.get());
        }
        int bx = buttonX(), by = buttonY(), bw = buttonW();
        boolean hover = inside(mouseX, mouseY, bx, by, bw, BUTTON_H);
        HologramRenderer.ui(g, hover ? "button_hover" : "button", bx, by, bw, BUTTON_H);
        Component label = Component.translatable(asking ? "screen.btm.skills.reset_confirm" : "screen.btm.skills.reset");
        g.drawCenteredString(font, label, bx + bw / 2, by + (BUTTON_H - 8) / 2, asking ? GOLD : hover ? WHITE : 0xFFDDF4FF);
    }

    /** Links, then nodes, inside the canvas; returns the hovered node's card, or null. */
    private List<Component> renderTree(GuiGraphics g, PowerView view, TreeView tree, int mouseX, int mouseY) {
        IntSummaryStatistics xs = tree.nodes().stream().mapToInt(NodeView::x).summaryStatistics();
        IntSummaryStatistics ys = tree.nodes().stream().mapToInt(NodeView::y).summaryStatistics();
        minX = xs.getMin();
        minY = ys.getMin();
        contentW = SkillTreeLayout.contentSize(minX, xs.getMax());
        contentH = SkillTreeLayout.contentSize(minY, ys.getMax());
        if (centre) { // a newly shown tree: centred across, from its top
            panX = (contentW - canvasW()) / 2.0;
            panY = 0;
            centre = false;
        }
        panX = clamp(panX, contentW, canvasW()); // the body may have changed size
        panY = clamp(panY, contentH, canvasH());

        Map<String, NodeView> byId = tree.nodes().stream().collect(Collectors.toMap(NodeView::id, node -> node, (a, b) -> a));
        int level = view.mastery().map(MasteryView::level).orElse(0);
        int funds = tree.xpLevels() ? playerLevels() : tree.points();

        g.enableScissor(canvasX() + FRAME, canvasY() + FRAME, canvasX() + canvasW() - FRAME, canvasY() + canvasH() - FRAME);
        List<Link> links = new ArrayList<>();
        for (NodeView node : tree.nodes())
            for (String required : node.requires()) {
                NodeView from = byId.get(required);
                if (from != null) elbow(links, nodeX(from) + NODE / 2, nodeY(from) + NODE / 2, nodeX(node) + NODE / 2, nodeY(node) + NODE / 2, from.owned() && node.owned());
            }
        links.sort(Comparator.comparing(Link::owned)); // gold centres last, over the cyan ones they share
        links.forEach(link -> link.draw(g, false));
        links.forEach(link -> link.draw(g, true));

        NodeView hovered = dragging ? null : nodeAt(tree, mouseX, mouseY);
        float glow = 0.675f + 0.325f * Mth.sin(Util.getMillis() / 250f); // 0.35 to 1, about 1.6 s a pulse
        for (NodeView node : tree.nodes()) {
            int nx = nodeX(node), ny = nodeY(node);
            NodeState state = SkillTreeLayout.state(node.owned(), node.requires().stream().allMatch(r -> byId.containsKey(r) && byId.get(r).owned()),
                    node.conditionMet() && level >= node.mastery(), funds >= node.cost());
            HologramRenderer.ui(g, switch (state) {
                case OWNED -> "node_owned";
                case AVAILABLE -> "node_available";
                case LOCKED -> "node_dim";
                case UNAFFORDABLE, GATED -> "node";
            }, nx, ny, NODE, NODE);
            if (state == NodeState.LOCKED) g.setColor(0.5f, 0.5f, 0.5f, 1);
            HologramRenderer.sprite(g, ClientPowers.icon(view, node.icon()), nx + (NODE - ICON) / 2, ny + (NODE - ICON) / 2, ICON, ICON);
            if (state == NodeState.LOCKED) g.setColor(1, 1, 1, 1);
            if (state == NodeState.GATED) HologramRenderer.ui(g, "padlock", nx + NODE - 10, ny + NODE - 12, 7, 9);
            if (state == NodeState.AVAILABLE) {
                g.setColor(1, 1, 1, glow);
                HologramRenderer.ui(g, "node_glow", nx - 2, ny - 2, NODE + 4, NODE + 4);
                g.setColor(1, 1, 1, 1);
            }
            if (node == hovered) g.fill(nx + 2, ny + 2, nx + NODE - 2, ny + NODE - 2, 0x28FFFFFF);
        }
        g.disableScissor();
        return hovered == null ? null : about(hovered, tree, funds, level, byId);
    }

    /**
     * Between two node centres: straight when the nodes share a row or column; else down from the requirement, across just
     * past its row (siblings share that line), down. Each end stops at its node's edge, as the node wells are translucent.
     */
    private static void elbow(List<Link> links, int x0, int y0, int x1, int y1, boolean owned) {
        int sx = Integer.signum(x1 - x0), sy = Integer.signum(y1 - y0), half = NODE / 2;
        if (sx == 0 || sy == 0) {
            if (sx != 0 || sy != 0) links.add(new Link(x0 + sx * half, y0 + sy * half, x1 - sx * half, y1 - sy * half, owned));
            return;
        }
        int mid = y0 + sy * SkillTreeLayout.CELL / 2;
        links.add(new Link(x0, y0 + sy * half, x0, mid, owned));
        links.add(new Link(x0, mid, x1, mid, owned));
        links.add(new Link(x1, mid, x1, y1 - sy * half, owned));
    }

    /** Name, effect, then cost and every gate, an unmet one in red while the node can still be bought. */
    private static List<Component> about(NodeView node, TreeView tree, int funds, int level, Map<String, NodeView> byId) {
        List<Component> lines = new ArrayList<>(List.of(node.name(), node.effect()));
        MutableComponent cost = node.cost() == 0 ? Component.translatable("screen.btm.skills.free")
                : Component.translatable((tree.xpLevels() ? "screen.btm.skills.cost_level" : "screen.btm.skills.cost_point") + (node.cost() == 1 ? "" : "s"), node.cost());
        lines.add(unmet(cost, funds >= node.cost(), node));
        if (node.mastery() > 0) lines.add(unmet(Component.translatable("screen.btm.skills.needs_mastery", node.mastery()), level >= node.mastery(), node));
        node.condition().ifPresent(condition -> lines.add(unmet(Component.translatable("screen.btm.skills.needs", condition)
                .append(node.conditionMet() ? " \u2713" : ""), node.conditionMet(), node)));
        if (!node.requires().isEmpty())
            lines.add(Component.translatable("screen.btm.skills.requires", ComponentUtils.formatList(node.requires(), Component.literal(", "), required -> {
                NodeView from = byId.get(required);
                return unmet(from == null ? Component.literal(required) : from.name().copy(), from != null && from.owned(), node);
            })));
        return lines;
    }

    private static MutableComponent unmet(MutableComponent line, boolean met, NodeView node) {
        return met || node.owned() ? line : line.withColor(RED);
    }

    /**
     * One straight piece of a link between two node-centre points. Every link's whole 3 px sprite (its dark edges) is
     * drawn before any link's 1 px centre, so elbows and shared lines join without the edges cutting across.
     */
    private record Link(int x0, int y0, int x1, int y1, boolean owned) {
        void draw(GuiGraphics g, boolean centreOnly) {
            int left = Math.min(x0, x1), top = Math.min(y0, y1), right = Math.max(x0, x1), bottom = Math.max(y0, y1);
            if (centreOnly) g.enableScissor(left, top, right + 1, bottom + 1);
            HologramRenderer.ui(g, owned ? "link_owned" : "link", left - 1, top - 1, right - left + 3, bottom - top + 3);
            if (centreOnly) g.disableScissor();
        }
    }
}
