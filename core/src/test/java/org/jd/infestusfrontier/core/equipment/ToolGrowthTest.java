package org.jd.infestusfrontier.core.equipment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ToolGrowthTest {
    @Test
    void workStopsAtTheChoiceAndNeverReopensIt() {
        ToolGrowth tool = ToolGrowth.NEW;
        for (int i = 0; i < ToolGrowth.REQUIRED; i++) {
            assertEquals(i, tool.work());
            tool = tool.practice();
        }
        assertEquals(new ToolGrowth(ToolGrowth.REQUIRED, ToolGrowth.Path.LIVING), tool);
        for (var path : ToolGrowth.Path.values()) {
            var full = new ToolGrowth(ToolGrowth.REQUIRED, path);
            assertEquals(full, full.practice());
        }
    }

    @Test
    void rejectsUnpaidProgressAndEarlyBranches() {
        assertThrows(IllegalArgumentException.class, () -> new ToolGrowth(-1, ToolGrowth.Path.LIVING));
        assertThrows(
                IllegalArgumentException.class, () -> new ToolGrowth(ToolGrowth.REQUIRED + 1, ToolGrowth.Path.LIVING));
        assertThrows(
                IllegalArgumentException.class, () -> new ToolGrowth(ToolGrowth.REQUIRED - 1, ToolGrowth.Path.IRON));
    }
}
