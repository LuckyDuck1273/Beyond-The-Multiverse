package com.plaguegiver132.btm.client.power;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.plaguegiver132.btm.client.power.SkillTreeLayout.NodeState;

class SkillTreeLayoutTest {
    @Test
    void toScreenOffsetsFromTheLowestGridCellLessThePan() {
        // 100 + 6 + (2 - -1) * 36 - 10
        assertEquals(204, SkillTreeLayout.toScreen(2, -1, 100, 10));
    }

    @Test
    void contentSizeSpansTheCellsPlusOneNodeAndBothMargins() {
        assertEquals(180, SkillTreeLayout.contentSize(-1, 3));
    }

    @Test
    void clampPanCentresContentThatFits() {
        assertEquals(-50, SkillTreeLayout.clampPan(50, 100, 200));
    }

    @Test
    void clampPanKeepsLargerContentInView() {
        assertEquals(0, SkillTreeLayout.clampPan(-10, 300, 200));
        assertEquals(100, SkillTreeLayout.clampPan(150, 300, 200));
    }

    @Test
    void stateFollowsItsPrecedence() {
        assertEquals(NodeState.OWNED, SkillTreeLayout.state(true, false, false, false));
        assertEquals(NodeState.LOCKED, SkillTreeLayout.state(false, false, false, true));
        assertEquals(NodeState.GATED, SkillTreeLayout.state(false, true, false, false));
        assertEquals(NodeState.UNAFFORDABLE, SkillTreeLayout.state(false, true, true, false));
        assertEquals(NodeState.AVAILABLE, SkillTreeLayout.state(false, true, true, true));
    }
}
