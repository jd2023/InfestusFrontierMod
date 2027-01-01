package org.jd.infestusfrontier.core.equipment;

import java.util.Optional;

/** A stack without this component is an existing, unspecialized individual. */
public record Lineage(String node, int work, int grafts, boolean enabled, int failures, int charge) {
    public static final Lineage NEW = new Lineage("", 0, 0, true, 0, 0);
    public static final int MAX_WORK = 12 * ArmorLearning.POINT;
    public static final int LAST_CHANCE = 3;
    public static final int CHARGE_LIMIT = 100;

    public enum Graft {
        MEMBRANE("bee"),
        SAC("cow"),
        EFFICIENCY("pig"),
        TENDRIL("spider"),
        REINFORCEMENT("turtle"),
        PAPILLA("bat");
        public final String construct;

        Graft(String gene) {
            construct = gene + "_construct";
        }

        public int bit() {
            return 1 << ordinal();
        }
    }

    public Optional<Evolution> current() {
        return Evolution.named(node);
    }

    public boolean has(Graft g) {
        return (grafts & g.bit()) != 0;
    }

    public boolean valid(Evolution.Host host) {
        return node.isEmpty() || current().filter(n -> n.host == host).isPresent();
    }

    public Lineage train(int units) {
        return new Lineage(node, Math.min(MAX_WORK, Math.addExact(work, units)), grafts, enabled, failures, charge);
    }

    public Lineage advance(Evolution n) {
        if (!current().equals(n.parent) || (!node.isEmpty() && current().isEmpty()))
            throw new IllegalArgumentException("Unrelated mutation");
        return new Lineage(n.id, 0, grafts, enabled, failures, charge);
    }

    public Lineage graft(Graft g) {
        return new Lineage(node, work, grafts | g.bit(), enabled, failures, charge);
    }

    public Lineage toggle() {
        return new Lineage(node, work, grafts, !enabled, failures, charge);
    }

    public Lineage failed(int count) {
        return new Lineage(node, work, grafts, enabled, count, charge);
    }

    public Lineage charged(int ticks) {
        return new Lineage(node, work, grafts, enabled, failures, ticks);
    }
}
