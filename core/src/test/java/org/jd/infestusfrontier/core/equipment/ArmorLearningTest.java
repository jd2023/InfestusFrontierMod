package org.jd.infestusfrontier.core.equipment;

import static org.jd.infestusfrontier.core.equipment.ArmorLearning.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ArmorLearningTest {
    @Test
    void onlyOnePointSharedProportionally() {
        assertEquals(new ArmorLearning(400, 200), EMPTY.settle(ArmorFrame.LIVING, Integer.MAX_VALUE, 300));
        assertEquals(new ArmorLearning(360, 240), EMPTY.settle(ArmorFrame.IRON, 540, 360));
        assertEquals(new ArmorLearning(0, 1), EMPTY.settle(ArmorFrame.LIVING, -1, 1));
        assertEquals(new ArmorLearning(300, 300), EMPTY.settle(ArmorFrame.AURIC, POINT, POINT));
    }

    @Test
    void clipBeforeRoundingAndKeepEarnedPractice() {
        var full = new ArmorLearning(100 * POINT - 1, 0).settle(ArmorFrame.LIVING, POINT, POINT);
        assertEquals(100 * POINT, full.first());
        assertSame(full, full.settle(ArmorFrame.LIVING, 0, POINT));
        var iron = full;
        var auric = full;
        for (int i = 0; i < 401; i++) {
            iron = iron.settle(ArmorFrame.IRON, 0, POINT);
            auric = auric.settle(ArmorFrame.AURIC, 0, POINT);
        }
        assertEquals(2, rank(iron.second()));
        assertEquals(3, rank(auric.second()));
        assertEquals(2, rank(auric.first()));
        assertEquals(0, rank(25 * POINT - 1));
        assertEquals(1, rank(25 * POINT));
        assertThrows(IllegalArgumentException.class, () -> new ArmorLearning(MAX, 1));
    }
}
