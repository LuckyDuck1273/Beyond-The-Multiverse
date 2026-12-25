package com.plaguegiver132.btm.client.hologram;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plaguegiver132.btm.BeyondTheMultiverse;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;
import software.bernie.geckolib.util.RenderUtil;

/** Draws the hologram's pieces inside {@link HologramScreen}: the planet cubes in 3D, the projector cone, sprites. */
public final class HologramRenderer {
    static final ResourceLocation DEFAULT_TEXTURE = id("textures/hologram/planet/default.png");
    private static final ResourceLocation MODEL = id("geo/hologram/planet_cube.geo.json");
    private static final ResourceLocation ANIMATION = id("animations/hologram/planet_cube.animation.json");
    private static final ResourceLocation SCANLINES = gui("scanlines");
    private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("animation.planet_cube.spin");
    private static final RawAnimation SELECTED = RawAnimation.begin().thenLoop("animation.planet_cube.selected");
    private static final int BLUE = 0x3FA9FF;

    private static final GeoObjectRenderer<PlanetCube> CUBES = new GeoObjectRenderer<>(new GeoModel<>() {
        @Override
        public ResourceLocation getModelResource(PlanetCube cube) {
            return MODEL;
        }

        @Override
        public ResourceLocation getTextureResource(PlanetCube cube) {
            return cube.texture;
        }

        @Override
        public ResourceLocation getAnimationResource(PlanetCube cube) {
            return ANIMATION;
        }

        @Override
        public RenderType getRenderType(PlanetCube cube, ResourceLocation texture) {
            // Front faces only (the texture is already blue and translucent; no tint): see the Task 5 render notes.
            return RenderType.entityTranslucentCull(texture);
        }
    });

    private HologramRenderer() {}

    /** Missing GeckoLib assets throw while rendering, so the cubes are skipped until the hologram art is loaded. */
    static boolean ready() {
        return GeckoLibCache.getBakedModels().containsKey(MODEL) && GeckoLibCache.getBakedAnimations().containsKey(ANIMATION);
    }

    /**
     * Draws each cube at its hologram point under {@code view} (hologram units to GUI pixels, y up), the hovered one a
     * little larger. Clears the depth buffer afterwards so the 2D UI drawn next is never hidden behind a cube.
     */
    static void cubes(GuiGraphics graphics, Matrix4f view, List<PlanetCube> cubes, List<Vector3f> points, int hovered, float partialTick) {
        if (!ready()) return;
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.mulPose(view);
        Lighting.setupForEntityInInventory();
        // Back to front (GUI z grows toward the viewer): every texture is its own translucent batch that writes depth.
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < cubes.size(); i++) order.add(i);
        order.sort(Comparator.comparingDouble(i -> view.transformPosition(points.get(i), new Vector3f()).z));
        for (int i : order) {
            Vector3f p = points.get(i);
            float size = i == hovered ? 1.15f : 1;
            pose.pushPose();
            pose.translate(p.x, p.y, p.z);
            pose.scale(size, size, size);
            // Cancel GeoObjectRenderer.preRender's (0.5, 0.51, 0.5): the planet_cube model is centred on its origin.
            pose.translate(-0.5f, -0.51f, -0.5f);
            CUBES.render(pose, cubes.get(i), graphics.bufferSource(), null, null, LightTexture.FULL_BRIGHT, partialTick);
            graphics.flush(); // one cube at a time, so the batches keep the back-to-front order
            pose.popPose();
        }
        Lighting.setupFor3DItems();
        pose.popPose();
        RenderSystem.clear(256, false); // GL_DEPTH_BUFFER_BIT
    }

    /** A faint blue beam widening from the emitter (bottom) up to the hologram's centre. */
    static void cone(GuiGraphics graphics, float bottomX, float bottomY, float topX, float topY, float topHalfWidth) {
        Matrix4f pose = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        int bottom = 0x80 << 24 | BLUE, top = 0x08 << 24 | BLUE;
        // Same corner order as GuiGraphics.fill (top-left, bottom-left, bottom-right, top-right); reversed when the
        // hologram is panned below the emitter, so the quad keeps its winding and is not culled.
        float[][] corners = {{topX - topHalfWidth, topY}, {bottomX - 1.5f, bottomY}, {bottomX + 1.5f, bottomY}, {topX + topHalfWidth, topY}};
        for (int i = 0; i < 4; i++) {
            float[] c = corners[topY > bottomY ? 3 - i : i];
            buffer.addVertex(pose, c[0], c[1], 0).setColor(c[1] == topY ? top : bottom);
        }
        graphics.flush();
    }

    /** Tiles the 64x64 scanline texture inside one panel's rectangle only (clipped), never the whole screen. */
    public static void scanlines(GuiGraphics graphics, int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) return;
        graphics.enableScissor(x, y, x + width, y + height);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (int tx = x; tx < x + width; tx += 64)
            for (int ty = y; ty < y + height; ty += 64)
                graphics.blit(SCANLINES, tx, ty, 0, 0, 64, 64, 64, 64);
        RenderSystem.disableBlend();
        graphics.disableScissor();
    }

    /** A whole sprite (plain texture, not in an atlas) at its own size, alpha blended. */
    public static void sprite(GuiGraphics graphics, ResourceLocation texture, int x, int y, int width, int height) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(texture, x, y, 0, 0, width, height, width, height);
        RenderSystem.disableBlend();
    }

    /** A btm GUI sprite (textures/gui/sprites/<name>.png, nine-sliced by its .mcmeta when it has one), alpha blended. */
    public static void ui(GuiGraphics graphics, String name, int x, int y, int width, int height) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blitSprite(id(name), x, y, width, height);
        RenderSystem.disableBlend();
    }

    public static ResourceLocation gui(String name) {
        return id("textures/gui/hologram/" + name + ".png");
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, path);
    }

    /** One planet's cube: its texture, and whether it plays the selected animation instead of the plain spin. */
    static final class PlanetCube implements GeoAnimatable {
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
        private final ResourceLocation texture;
        boolean selected;

        PlanetCube(ResourceLocation texture) {
            this.texture = texture;
        }

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            // Both animations drive the same bones, so one controller switches between them.
            controllers.add(new AnimationController<>(this, "cube", 4, state -> state.setAndContinue(selected ? SELECTED : SPIN)));
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() {
            return cache;
        }

        @Override
        public double getTick(Object object) {
            return RenderUtil.getCurrentTick();
        }
    }
}
