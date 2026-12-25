package com.plaguegiver132.btm.client.hologram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.joml.Vector2f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class HologramLayoutTest {
    @Test
    void onePlanetSitsAtTheOrigin() {
        assertEquals(List.of(new Vector3f()), HologramLayout.ring(1, 2));
    }

    @Test
    void fourPlanetsRingAtTheRadius() {
        List<Vector3f> ring = HologramLayout.ring(4, 2);
        assertEquals(4, ring.size());
        for (Vector3f p : ring) {
            assertEquals(2, p.length(), 1e-4);
            assertEquals(0, p.y, 1e-6);
        }
        assertEquals(new Vector3f(0, 0, 2).distance(ring.get(0)), 0, 1e-4); // first planet in front
        assertApart(ring);
    }

    @Test
    void twelvePlanetsWidenTheRing() {
        List<Vector3f> ring = HologramLayout.ring(12, 2);
        assertEquals(12, ring.size());
        for (Vector3f p : ring) assertTrue(p.length() >= 4.2f - 1e-4, "radius " + p.length());
        assertApart(ring);
    }

    @Test
    void noPlanetsNoPoints() {
        assertTrue(HologramLayout.ring(0, 2).isEmpty());
    }

    @Test
    void pickEmptyIsNone() {
        assertEquals(-1, HologramLayout.pick(List.of(), List.of(), 10, 10, 20));
    }

    @Test
    void pickTieGoesToTheCloser() {
        List<Vector2f> centres = List.of(new Vector2f(0, 0), new Vector2f(20, 0));
        assertEquals(1, HologramLayout.pick(centres, List.of(5f, 3f), 10, 0, 20));
        assertEquals(0, HologramLayout.pick(centres, List.of(3f, 5f), 10, 0, 20));
    }

    @Test
    void pickNearestWithinRadius() {
        List<Vector2f> centres = List.of(new Vector2f(0, 0), new Vector2f(100, 0));
        assertEquals(1, HologramLayout.pick(centres, List.of(1f, 9f), 95, 0, 20));
    }

    @Test
    void pickOutOfRangeIsNone() {
        assertEquals(-1, HologramLayout.pick(List.of(new Vector2f(0, 0)), List.of(1f), 50, 50, 20));
    }

    @Test
    void zoomIsClamped() {
        assertEquals(3f, HologramLayout.clampZoom(10));
        assertEquals(0.5f, HologramLayout.clampZoom(0.1f));
        assertEquals(1.5f, HologramLayout.clampZoom(1.5f));
    }

    private static void assertApart(List<Vector3f> ring) {
        for (int i = 0; i < ring.size(); i++)
            for (int j = i + 1; j < ring.size(); j++)
                assertTrue(ring.get(i).distance(ring.get(j)) > 1.2f, i + "-" + j);
    }
}
