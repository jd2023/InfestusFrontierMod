package org.jd.infestusfrontier.core.equipment;

/**
 * Two activities per piece, in counter ID order. Both compete for one budget.
 * Only the settled balance travels with the item.
 */
public record ArmorLearning(int first, int second) {
    public static final int POINT = 600;
    public static final int WINDOW = 600;
    public static final int MAX = Math.multiplyExact(ArmorFrame.AURIC.capacity, POINT);
    public static final ArmorLearning EMPTY = new ArmorLearning(0, 0);

    public ArmorLearning {
        if (first < 0 || second < 0 || (long) first + second > MAX)
            throw new IllegalArgumentException("Invalid practice");
    }

    public int total() {
        return Math.addExact(first, second);
    }

    public static int rank(int units) {
        if (units >= 300 * POINT) return 3;
        if (units >= 100 * POINT) return 2;
        return units >= 25 * POINT ? 1 : 0;
    }

    public ArmorLearning settle(ArmorFrame frame, int rawFirst, int rawSecond) {
        int a = Math.clamp(rawFirst, 0, POINT);
        int b = Math.clamp(rawSecond, 0, POINT);
        int sum = Math.addExact(a, b);
        int room = Math.subtractExact(Math.multiplyExact(frame.capacity, POINT), total());
        int gain = Math.min(Math.min(sum, POINT), room);
        if (gain <= 0) return this;
        // With two counters nearest rounding gives the largest remainder. Ties go to the first.
        int share = Math.addExact(Math.multiplyExact(gain, a), sum / 2) / sum;
        return new ArmorLearning(Math.addExact(first, share), Math.addExact(second, Math.subtractExact(gain, share)));
    }
}
