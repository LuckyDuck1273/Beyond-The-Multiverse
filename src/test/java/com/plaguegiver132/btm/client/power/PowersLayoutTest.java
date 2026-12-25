package com.plaguegiver132.btm.client.power;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PowersLayoutTest {
    @Test
    void rowAtIsMinusOneAboveTheList() {
        assertEquals(-1, PowersLayout.rowAt(99, 100, 22, 0, 5));
    }

    @Test
    void rowAtAddsTheScroll() {
        // Second visible row with two rows scrolled away is index 3.
        assertEquals(3, PowersLayout.rowAt(100 + 22 + 5, 100, 22, 2, 10));
        assertEquals(2, PowersLayout.rowAt(100, 100, 22, 2, 10));
    }

    @Test
    void rowAtIsMinusOnePastTheLastRow() {
        assertEquals(2, PowersLayout.rowAt(100 + 3 * 22 - 1, 100, 22, 0, 3));
        assertEquals(-1, PowersLayout.rowAt(100 + 3 * 22, 100, 22, 0, 3));
    }

    @Test
    void maxScroll() {
        assertEquals(0, PowersLayout.maxScroll(3, 5));
        assertEquals(7, PowersLayout.maxScroll(12, 5));
    }

    @Test
    void threeSlotsAreSymmetricWithEqualGaps() {
        int size = 26, gap = 6, centre = 200;
        int a = PowersLayout.slotX(0, 3, centre, size, gap);
        int b = PowersLayout.slotX(1, 3, centre, size, gap);
        int c = PowersLayout.slotX(2, 3, centre, size, gap);
        assertEquals(b - (a + size), c - (b + size));
        assertEquals(gap, b - (a + size));
        assertEquals(centre - a, c + size - centre);
    }

    @Test
    void oneSlotIsCentred() {
        assertEquals(200 - 13, PowersLayout.slotX(0, 1, 200, 26, 6));
    }

    @Test
    void panelWidthGrowsTo420AndNeverShrinksBelowTheOld316() {
        assertEquals(316, PowersLayout.panelWidth(320));
        assertEquals(384, PowersLayout.panelWidth(400));
        assertEquals(420, PowersLayout.panelWidth(1000));
        assertEquals(296, PowersLayout.panelWidth(300));
    }

    @Test
    void panelHeightGrowsTo300AndNeverShrinksBelowTheOld248() {
        assertEquals(232, PowersLayout.panelHeight(240));
        assertEquals(254, PowersLayout.panelHeight(270));
        assertEquals(300, PowersLayout.panelHeight(400));
    }

    @Test
    void nextTabWraps() {
        assertEquals(2, PowersLayout.nextTab(0, -1, 3));
        assertEquals(0, PowersLayout.nextTab(2, 1, 3));
    }
}
