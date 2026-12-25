package com.plaguegiver132.btm.client.hologram;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector2f;
import org.joml.Vector3f;

/** Pure hologram math: where the planet cubes sit, which one the mouse is on, how far you may zoom. Units are cube widths. */
public final class HologramLayout {
    public static final float MIN_ZOOM = 0.5f;
    public static final float MAX_ZOOM = 3.0f;

    private HologramLayout() {}

    /**
     * One planet sits at the origin; more go evenly round a horizontal circle, the first in front (+z). The radius grows
     * with the count (0.35 per planet), so neighbours stay more than 1.2 apart and the unit cubes never overlap.
     */
    public static List<Vector3f> ring(int count, float radius) {
        List<Vector3f> points = new ArrayList<>(Math.max(count, 0));
        if (count == 1) points.add(new Vector3f());
        if (count < 2) return points;
        float r = Math.max(radius, count * 0.35f);
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            points.add(new Vector3f((float) (r * Math.sin(angle)), 0, (float) (r * Math.cos(angle))));
        }
        return points;
    }

    /** The index of the screen centre nearest the mouse within the radius, the closer one (smaller depth) on a tie; -1 if none. */
    public static int pick(List<Vector2f> screenCentres, List<Float> depths, double mouseX, double mouseY, float pickRadiusPx) {
        int best = -1;
        double bestDist = pickRadiusPx * (double) pickRadiusPx;
        for (int i = 0; i < screenCentres.size(); i++) {
            Vector2f c = screenCentres.get(i);
            double dx = c.x - mouseX, dy = c.y - mouseY, dist = dx * dx + dy * dy;
            if (dist > bestDist) continue;
            if (best < 0 || dist < bestDist || depths.get(i) < depths.get(best)) {
                best = i;
                bestDist = dist;
            }
        }
        return best;
    }

    public static float clampZoom(float zoom) {
        return Math.clamp(zoom, MIN_ZOOM, MAX_ZOOM);
    }
}
