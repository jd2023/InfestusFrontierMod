package org.jd.infestusfrontier.core.equipment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.jd.infestusfrontier.core.equipment.ToolGrowth.Path;
import org.junit.jupiter.api.Test;

class CombatGearTest {
    @Test
    void onlyIronAddsDamageAndOnlyAuricChangesFlight() {
        for (var path : Path.values()) {
            assertEquals(path == Path.IRON ? 2.5 : 2, CombatGear.damage(path, 2));
            assertEquals(path == Path.AURIC ? 3.45f : 3f, CombatGear.velocity(path, 3f), 0.0001);
            assertEquals(path == Path.AURIC ? 0.5f : 1f, CombatGear.spread(path, 1f));
        }
    }
}
