package org.jd.infestusfrontier.core.equipment;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class EvolutionTest {
    @Test
    void everyPathHasThreePermanentChoicesAndThreeDistinctGenomes() {
        assertEquals(252, Evolution.values().length);
        for (var host : Evolution.Host.values()) {
            var tree = host.tree();
            assertEquals(21, tree.size());
            for (int stage = 1; stage <= 3; stage++) {
                int depth = stage;
                assertEquals(
                        3 << (depth - 1),
                        tree.stream().filter(n -> n.stage() == depth).count());
            }
            for (var node : tree) {
                assertEquals(node, Evolution.named(node.id).orElseThrow());
                assertEquals(node.stage(), Set.copyOf(node.genes).size());
                assertTrue(node.eligible(host, node.parent, node.required()));
                assertFalse(node.eligible(host, node.parent, node.required() - 1));
                assertEquals(
                        node.stage() == 3 ? 0 : 2,
                        tree.stream()
                                .filter(c -> c.parent.equals(Optional.of(node)))
                                .count());
                var line = new Lineage(node.id, 0, 0, true, 1, 0);
                for (var other : Evolution.values()) {
                    if (other.parent.equals(Optional.of(node))) {
                        assertTrue(other.includes(node));
                        assertEquals(
                                other,
                                line.train(other.required())
                                        .advance(other)
                                        .current()
                                        .orElseThrow());
                    } else assertThrows(IllegalArgumentException.class, () -> line.advance(other));
                }
                assertEquals(line, line.toggle().toggle());
            }
        }
    }
}
