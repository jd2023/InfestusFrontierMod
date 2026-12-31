package org.jd.infestusfrontier.core.equipment;

import org.jd.infestusfrontier.core.equipment.ToolGrowth.Path;

/** Starting balance for mineral weapons and shields. */
public final class CombatGear {
    public static final int SHIELD_USES = 336;
    public static final int STEP_TICKS = 60;
    public static final int STEP_COST = 2;
    private static final double IRON_BONUS = 0.5;
    private static final float AURIC_VELOCITY = 1.15f;
    private static final float AURIC_SPREAD = 0.5f;

    private CombatGear() {}

    public static double damage(Path path, double base) {
        return path == Path.IRON ? base + IRON_BONUS : base;
    }

    public static float velocity(Path path, float base) {
        return path == Path.AURIC ? base * AURIC_VELOCITY : base;
    }

    public static float spread(Path path, float base) {
        return path == Path.AURIC ? base * AURIC_SPREAD : base;
    }
}
