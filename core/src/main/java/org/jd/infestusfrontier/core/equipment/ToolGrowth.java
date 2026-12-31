package org.jd.infestusfrontier.core.equipment;

/** Work belongs to one tool. At the cap only a paid fusion can change its path. */
public record ToolGrowth(int work, Path path) {
    public enum Path {
        LIVING,
        IRON,
        AURIC
    }

    public static final int REQUIRED = 32;
    public static final ToolGrowth NEW = new ToolGrowth(0, Path.LIVING);

    public ToolGrowth {
        if (work < 0 || work > REQUIRED || path == null || (path != Path.LIVING && work != REQUIRED))
            throw new IllegalArgumentException("Invalid tool growth");
    }

    public ToolGrowth practice() {
        return work == REQUIRED ? this : new ToolGrowth(Math.incrementExact(work), path);
    }
}
