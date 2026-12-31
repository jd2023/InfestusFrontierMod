package org.jd.infestusfrontier.core.equipment;

import java.util.List;

public enum ArmorFrame {
    LIVING(8, 0, 4, 100, List.of(1, 2, 2, 1)),
    IRON(16, 0.25, 6, 300, List.of(2, 5, 4, 2)),
    AURIC(12, 0, 8, 400, List.of(2, 3, 3, 1));

    public enum Piece {
        HOOD,
        THORAX,
        LEGWRAPS,
        TREADS
    }

    public final int durability;
    public final double toughness;
    public final int slots;
    public final int capacity;
    private final List<Integer> defense;

    ArmorFrame(int durability, double toughness, int slots, int capacity, List<Integer> defense) {
        this.durability = durability;
        this.toughness = toughness;
        this.slots = slots;
        this.capacity = capacity;
        this.defense = defense;
    }

    public int protection(Piece piece) {
        return defense.get(piece.ordinal());
    }
}
