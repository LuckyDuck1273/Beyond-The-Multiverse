package com.plaguegiver132.btm.client.hologram;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;
import com.plaguegiver132.btm.client.BtmKeys;
import com.plaguegiver132.btm.client.DeviceAnimations;
import com.plaguegiver132.btm.client.hologram.HologramRenderer.PlanetCube;
import com.plaguegiver132.btm.client.render.WristHologramLayer;
import com.plaguegiver132.btm.network.OpenDevicePayload;
import com.plaguegiver132.btm.network.TravelRequestPayload;
import com.plaguegiver132.btm.travel.TravelService.VisiblePlanet;
import com.plaguegiver132.btm.travel.TravelService.VisibleUniverse;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Portal Device hologram: the world stays visible and the game runs on. A ring of planet cubes for one universe;
 * left-drag orbits, right- or shift-drag pans, scroll zooms, click a cube for its info and Travel. Shows only what the
 * server sent; the server re-checks the travel request.
 */
public class HologramScreen extends Screen {
    private static final float RING_RADIUS = 2;
    private static final float MAX_PITCH = (float) Math.toRadians(60);
    private static final int PANEL_W = 160, PAD = 6, NAME_H = 16, TRAVEL_W = 64, TRAVEL_H = 18;
    private static final int TITLE_W = 192, TITLE_H = 20, ARROW_W = 10, ARROW_H = 16;
    /** The ring's width at zoom 1, as a share of the screen height: a hand-held hologram over the forearm. */
    private static final float RING_SHARE = 0.28f;
    private static final int CLICK_SLOP = 4; // px the mouse may move between press and release and still count as a click
    private static final int MAX_DESC_LINES = 6;

    private final List<VisibleUniverse> universes;
    private int universe;
    private final List<PlanetCube> cubes = new ArrayList<>();
    private List<Vector3f> points = List.of();
    private int selected = -1;
    /** The device's emitter on screen, GUI px: the beam starts here and the hologram floats just above it. */
    private float anchorX, anchorY;
    private float yaw, pitch = (float) Math.toRadians(25), zoom = 1, panX, panY;
    private double pressX, pressY;
    /** False while the open key is still held from opening the device: its key-repeat must not close the screen. */
    private boolean openKeyArmed = !openKeyDown();
    /** Set by Travel: the server lowers the arm for every travel request, so closing must not send a second lower. */
    private boolean travelling;

    private HologramScreen(List<VisibleUniverse> universes) {
        super(Component.translatable("item.btm.portal_device"));
        this.universes = universes;
        showUniverse(0);
    }

    public static void open(OpenDevicePayload payload) {
        Minecraft.getInstance().setScreen(new HologramScreen(payload.universes()));
    }

    @Override
    protected void init() {
        // Until the first frame draws the raised wrist (or if it never does, e.g. F1): bottom centre, like a held device.
        anchorX = width / 2f;
        anchorY = height * 0.85f;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // No dim, no blur: the world stays visible behind the hologram.
    }

    private static boolean openKeyDown() {
        InputConstants.Key key = BtmKeys.OPEN_DEVICE.getKey(); // a mouse button or unbound key has no keysym to poll
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() >= 0
                && InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), key.getValue());
    }

    // removed(), not onClose(): setScreen calls it for every way the screen goes (Escape, death screen, a server-opened container, teleport).
    @Override
    public void removed() {
        if (!travelling && minecraft.getConnection() != null) DeviceAnimations.close(); // lower + DeviceClosedPayload
    }

    // ---- layout ----

    /** Takes the emitter position the wrist layer projected while drawing this frame's world; keeps the last one otherwise. */
    private void updateAnchor() {
        Vector2f ndc = WristHologramLayer.takeEmitterOnScreen();
        if (ndc == null) return;
        anchorX = Mth.clamp((ndc.x + 1) / 2 * width, 0, width);
        anchorY = Mth.clamp((1 - ndc.y) / 2 * height, 0, height);
    }

    /** The ring's radius plus a cube, in hologram units. */
    private float ringExtent() {
        return points.isEmpty() ? 1 : points.get(0).length() + 1;
    }

    // In first person the raised wrist sits at the screen's edge, which would push the ring off screen: keep the ring's
    // centre in the middle 60% across and 35-65% down; the beam still starts at the emitter.
    private float centreX() {
        return (firstPerson() ? Mth.clamp(anchorX, width * 0.2f, width * 0.8f) : anchorX) + panX;
    }

    /** Just above the emitter: the ring's near edge clears the lens at the starting tilt. */
    private float centreY() {
        float y = anchorY - unit() * (ringExtent() * 0.5f + 0.8f);
        return (firstPerson() ? Mth.clamp(y, height * 0.35f, height * 0.65f) : y) + panY;
    }

    private boolean firstPerson() {
        return minecraft.options.getCameraType().isFirstPerson();
    }

    /** GUI pixels per hologram unit: the ring spans RING_SHARE of the screen height at zoom 1. */
    private float unit() {
        return height * RING_SHARE / 2 / ringExtent() * zoom;
    }

    /** The title plate's centre and top: over the hologram, kept on screen. */
    private int titleX() {
        return Mth.clamp(Math.round(centreX()), TITLE_W / 2 + ARROW_W + 4, Math.max(TITLE_W / 2 + ARROW_W + 4, width - TITLE_W / 2 - ARROW_W - 4));
    }

    private int titleY() {
        int lift = showsPowers() ? 15 : 0; // room for the "Powers found" line between the plate and the ring
        return Mth.clamp(Math.round(centreY() - unit() * ringExtent() * 0.7f) - TITLE_H - 4 - lift, 4, Math.max(4, height - TITLE_H - 4));
    }

    private boolean showsPowers() {
        return !universes.isEmpty() && universes.get(universe).powersTotal() > 0;
    }

    private boolean overTitle(double mx, double my) {
        return inside(mx, my, titleX() - TITLE_W / 2 - ARROW_W - 2, titleY(), TITLE_W + 2 * ARROW_W + 4, TITLE_H);
    }

    /** Hologram units (y up) to GUI pixels (y down); the same matrix draws and picks. Ortho, so z is only depth. */
    private Matrix4f view() {
        float u = unit();
        return new Matrix4f().translate(centreX(), centreY(), 500).scale(u, -u, u).rotateX(pitch).rotateY(yaw);
    }

    private int hovered(double mouseX, double mouseY) {
        if (overTitle(mouseX, mouseY) || (selected >= 0 && overPanel(mouseX, mouseY))) return -1;
        Matrix4f view = view();
        List<Vector2f> centres = new ArrayList<>();
        List<Float> depths = new ArrayList<>();
        for (Vector3f p : points) {
            Vector3f s = view.transformPosition(p, new Vector3f());
            centres.add(new Vector2f(s.x, s.y));
            depths.add(-s.z); // GUI z grows toward the viewer
        }
        return HologramLayout.pick(centres, depths, mouseX, mouseY, unit() * 0.6f);
    }

    private List<FormattedCharSequence> descriptionLines(VisiblePlanet planet) {
        List<FormattedCharSequence> lines = planet.description().map(d -> font.split(d, PANEL_W - 2 * PAD)).orElse(List.of());
        return lines.subList(0, Math.min(lines.size(), MAX_DESC_LINES));
    }

    private int panelHeight(VisiblePlanet planet) {
        int lines = 1 + (planet.breathable() ? 0 : 1) + descriptionLines(planet).size(); // gravity, air, description
        return PAD + NAME_H + 4 + lines * 10 + 4 + TRAVEL_H + PAD;
    }

    /** {@code text} cut to {@code maxWidth} px with an ellipsis when it is too long. */
    private String fit(Component text, int maxWidth) {
        String s = text.getString();
        if (font.width(s) <= maxWidth) return s;
        return font.plainSubstrByWidth(s, maxWidth - font.width("\u2026")) + "\u2026";
    }

    /** Beside the hologram, on the side away from the device arm. */
    private int panelX() {
        return anchorX > width / 2f ? 8 : width - PANEL_W - 8;
    }

    /** Level with the hologram, kept on screen so Travel stays visible. */
    private int panelY(VisiblePlanet planet) {
        int h = panelHeight(planet);
        return Math.max(0, Math.min(Math.round(centreY()) - h / 2, height - h - 8));
    }

    private boolean overPanel(double mx, double my) {
        return inside(mx, my, panelX(), panelY(planet()), PANEL_W, panelHeight(planet()));
    }

    private int travelX() {
        return panelX() + (PANEL_W - TRAVEL_W) / 2;
    }

    private int travelY(VisiblePlanet planet) {
        return panelY(planet) + panelHeight(planet) - PAD - TRAVEL_H;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private boolean overLeftArrow(double mx, double my) {
        return universes.size() > 1 && inside(mx, my, titleX() - TITLE_W / 2 - ARROW_W - 2, titleY(), ARROW_W, TITLE_H);
    }

    private boolean overRightArrow(double mx, double my) {
        return universes.size() > 1 && inside(mx, my, titleX() + TITLE_W / 2 + 2, titleY(), ARROW_W, TITLE_H);
    }

    private boolean overTravel(double mx, double my) {
        return selected >= 0 && inside(mx, my, travelX(), travelY(planet()), TRAVEL_W, TRAVEL_H);
    }

    private VisiblePlanet planet() {
        return universes.get(universe).planets().get(selected);
    }

    // ---- state ----

    /** Shows universe {@code index} (wrapping) with nothing selected, no pan and zoom 1. */
    private void showUniverse(int index) {
        cubes.clear();
        selected = -1;
        panX = panY = 0;
        zoom = 1;
        if (universes.isEmpty()) {
            points = List.of();
            return;
        }
        universe = Math.floorMod(index, universes.size());
        for (VisiblePlanet p : universes.get(universe).planets()) {
            cubes.add(new PlanetCube(p.hologram().orElse(HologramRenderer.DEFAULT_TEXTURE)));
        }
        points = HologramLayout.ring(cubes.size(), RING_RADIUS);
    }

    private void select(int index) {
        if (selected >= 0) cubes.get(selected).selected = false;
        selected = index;
        if (index >= 0) cubes.get(index).selected = true;
    }

    private void travel() {
        VisibleUniverse u = universes.get(universe);
        PacketDistributor.sendToServer(new TravelRequestPayload(u.id().location(), planet().dimension()));
        travelling = true;
        minecraft.setScreen(null);
    }

    // ---- input ----

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (BtmKeys.OPEN_DEVICE.matches(keyCode, scanCode)) {
            if (openKeyArmed) onClose();
            return true;
        }
        if (universes.size() > 1 && (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT)) {
            showUniverse(universe + (keyCode == GLFW.GLFW_KEY_LEFT ? -1 : 1));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers); // Escape: onClose -> setScreen(null) -> removed
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (BtmKeys.OPEN_DEVICE.matches(keyCode, scanCode)) openKeyArmed = true;
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        pressX = mouseX;
        pressY = mouseY;
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
        if (overLeftArrow(mouseX, mouseY)) showUniverse(universe - 1);
        else if (overRightArrow(mouseX, mouseY)) showUniverse(universe + 1);
        else if (overTravel(mouseX, mouseY)) travel();
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        // A press and release in place is a click on a cube (or empty space, which clears the selection); a drag is not.
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && Math.abs(mouseX - pressX) <= CLICK_SLOP && Math.abs(mouseY - pressY) <= CLICK_SLOP
                && !overLeftArrow(mouseX, mouseY) && !overRightArrow(mouseX, mouseY) && !overTravel(mouseX, mouseY)
                && !(selected >= 0 && overPanel(mouseX, mouseY))) {
            select(hovered(mouseX, mouseY));
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && hasShiftDown())) {
            panX += (float) dragX;
            panY += (float) dragY;
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            yaw += (float) dragX * 0.01f;
            pitch = Mth.clamp(pitch + (float) dragY * 0.01f, -MAX_PITCH, MAX_PITCH);
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        zoom = HologramLayout.clampZoom(zoom * (float) Math.pow(1.1, scrollY));
        return true;
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick); // no widgets; keeps NeoForge's screen render hooks
        updateAnchor(); // before any layout: drawing and the input handlers' picking then use the same anchor
        if (!points.isEmpty()) {
            float ringHalfWidth = (points.get(0).length() + 0.5f) * unit();
            HologramRenderer.cone(graphics, anchorX, anchorY, centreX(), centreY(), ringHalfWidth);
            HologramRenderer.cubes(graphics, view(), cubes, points, hovered(mouseX, mouseY), partialTick);
        }

        int cx = titleX(), ty = titleY();
        HologramRenderer.ui(graphics, "header", cx - TITLE_W / 2, ty, TITLE_W, TITLE_H);
        HologramRenderer.scanlines(graphics, cx - TITLE_W / 2 + 2, ty + 2, TITLE_W - 4, TITLE_H - 4);
        Component title = universes.isEmpty() ? Component.translatable("screen.btm.hologram.empty")
                : Component.translatable("screen.btm.hologram.universe", universes.get(universe).number(),
                        Component.translatable(universes.get(universe).name()));
        graphics.drawCenteredString(font, fit(title, TITLE_W - 20), cx, ty + (TITLE_H - 8) / 2, 0xFFFFFFFF);
        if (showsPowers()) {
            // On its own plate, so it reads over bright sky.
            VisibleUniverse u = universes.get(universe);
            Component powers = Component.translatable("screen.btm.hologram.powers", u.powersFound(), u.powersTotal());
            int w = font.width(powers) + 10;
            HologramRenderer.ui(graphics, "inset", cx - w / 2, ty + TITLE_H + 1, w, 13);
            graphics.drawCenteredString(font, powers, cx, ty + TITLE_H + 4, 0xFF9FD4FF);
        }
        if (universes.size() > 1) {
            int ay = ty + (TITLE_H - ARROW_H) / 2;
            HologramRenderer.ui(graphics, overLeftArrow(mouseX, mouseY) ? "arrow_left_hover" : "arrow_left", cx - TITLE_W / 2 - ARROW_W - 2, ay, ARROW_W, ARROW_H);
            HologramRenderer.ui(graphics, overRightArrow(mouseX, mouseY) ? "arrow_right_hover" : "arrow_right", cx + TITLE_W / 2 + 2, ay, ARROW_W, ARROW_H);
        }
        if (selected >= 0) renderInfo(graphics, planet(), mouseX, mouseY);
    }

    private void renderInfo(GuiGraphics graphics, VisiblePlanet planet, int mouseX, int mouseY) {
        int x = panelX(), y = panelY(planet);
        HologramRenderer.ui(graphics, "panel", x, y, PANEL_W, panelHeight(planet));
        HologramRenderer.scanlines(graphics, x + 2, y + 2, PANEL_W - 4, panelHeight(planet) - 4);
        HologramRenderer.ui(graphics, "header", x + 3, y + 3, PANEL_W - 6, NAME_H);
        graphics.drawCenteredString(font, fit(planet.name(), PANEL_W - 2 * PAD - 12), x + PANEL_W / 2, y + 3 + (NAME_H - 8) / 2, 0xFFFFFFFF);
        int textX = x + PAD, line = y + PAD + NAME_H + 4;
        for (FormattedCharSequence s : descriptionLines(planet)) {
            graphics.drawString(font, s, textX, line, 0xFFBFE4FF);
            line += 10;
        }
        graphics.drawString(font, Component.translatable("screen.btm.hologram.gravity", planet.gravity()), textX, line, 0xFF9FD4FF);
        if (!planet.breathable()) graphics.drawString(font, Component.translatable("screen.btm.hologram.no_air"), textX, line + 10, 0xFFFF6A6A);

        int bx = travelX(), by = travelY(planet);
        boolean hover = overTravel(mouseX, mouseY);
        HologramRenderer.ui(graphics, hover ? "button_hover" : "button", bx, by, TRAVEL_W, TRAVEL_H);
        graphics.drawCenteredString(font, Component.translatable("screen.btm.hologram.travel"), bx + TRAVEL_W / 2, by + (TRAVEL_H - 8) / 2, hover ? 0xFFFFFFFF : 0xFFDDF4FF);
    }
}
