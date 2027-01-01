package org.jd.infestusfrontier.equipment;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import org.jd.infestusfrontier.core.equipment.*;
import org.jd.infestusfrontier.core.equipment.Lineage.Graft;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.core.storage.BiomassTank;
import org.jd.infestusfrontier.equipment.api.Reserves;

final class Traits {
    static final String KEY = "evolution.infestusfrontier.";

    private Traits() {}

    static int capacity(ItemStack s, int base) {
        return state(s).has(Graft.REINFORCEMENT) ? Math.addExact(base, base / 4) : base;
    }

    static Lineage state(ItemStack s) {
        return s.getOrDefault(EquipmentModule.EVOLUTION.get(), Lineage.NEW);
    }

    static void save(ItemStack s, Lineage line) {
        s.set(EquipmentModule.EVOLUTION.get(), line);
    }

    static boolean living(ItemStack s) {
        return !s.isEmpty()
                && s.has(EquipmentModule.RESERVE.get())
                && s.isDamageableItem()
                && (s.getItem() instanceof AwakenedPieceItem
                        || s.has(EquipmentModule.TOOL_GROWTH.get())
                                && (s.getItem() instanceof LivingPickItem
                                        || s.getItem() instanceof LivingHatchetItem
                                        || s.getItem() instanceof LivingSpadeItem
                                        || s.getItem() instanceof LivingHoeItem
                                        || s.getItem() instanceof LivingFangItem
                                        || s.getItem() instanceof LivingBowItem
                                        || s.getItem() instanceof LivingCrossbowItem
                                        || s.getItem() instanceof LivingShieldItem));
    }

    static boolean down(ItemStack s) {
        return living(s) && AwakenedPieceItem.collapsed(s);
    }

    static Evolution.Host host(ItemStack s) {
        String path = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        return Evolution.Host.valueOf(path.substring(path.indexOf('_') + 1).toUpperCase(Locale.ROOT));
    }

    static boolean fused(ItemStack s) {
        return s.getItem() instanceof AwakenedPieceItem
                ? AwakenedPieceItem.frame(s) != ArmorFrame.LIVING
                : LivingTools.growth(s).path() != ToolGrowth.Path.LIVING;
    }

    static int free(ItemStack s) {
        boolean iron = AwakenedPieceItem.frame(s) == ArmorFrame.IRON
                || LivingTools.growth(s).path() == ToolGrowth.Path.IRON;
        return (iron ? 2 : 4)
                - Integer.bitCount(state(s).grafts())
                - (AwakenedPieceItem.healing(s) || s.has(EquipmentModule.TOOL_MUTATION.get()) ? 1 : 0);
    }

    static int work(ItemStack s) {
        if (!state(s).node().isEmpty()) return state(s).work();
        return s.getItem() instanceof AwakenedPieceItem
                ? AwakenedPieceItem.learning(s).total()
                : LivingTools.growth(s).work();
    }

    static void train(ItemStack s, int units) {
        var line = state(s);
        if (!line.node().isEmpty()
                && line.current().filter(n -> n.stage() < 3).isPresent()
                && line.work() < Lineage.MAX_WORK
                && !down(s)) save(s, line.train(units));
    }

    static Optional<Evolution> active(ItemStack s) {
        var line = state(s);
        if (!line.enabled() || line.node().isEmpty() || !living(s) || down(s) || !fused(s)) return Optional.empty();
        return line.current().filter(n -> n.host == host(s));
    }

    static boolean has(ItemStack s, Evolution n) {
        return active(s).filter(e -> e.includes(n)).isPresent();
    }

    static boolean pay(ItemStack s, int units) {
        return Reserves.spend(s, Biomass.of(state(s).has(Graft.EFFICIENCY) && units >= 2 ? units - 1 : units));
    }

    static void expand(ItemStack s, int extra) {
        if (extra <= 0) return;
        var t = Reserves.of(s).orElseThrow();
        s.set(
                EquipmentModule.RESERVE.get(),
                new BiomassTank(t.stored(), t.reserved(), t.capacity().plus(Biomass.of(extra))));
    }

    static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    static boolean hungry(ItemStack s) {
        if (!s.isDamaged()) return false;
        var line = state(s);
        int digesting = line.enabled() && line.has(Graft.TENDRIL) ? s.getOrDefault(EquipmentModule.MEAL.get(), 0) : 0;
        return Reserves.of(s).orElseThrow().stored().units() + digesting
                < (s.getItem() instanceof AwakenedPieceItem ? 2 : 4);
    }

    static void describe(ItemStack s, List<Component> lines) {
        var line = state(s);
        line.current().ifPresent(n -> {
            lines.add(text("line", text(n.id), n.stage(), text(line.enabled() ? "on" : "off")));
            lines.add(text(n.id + ".effect"));
        });
        if (s.getOrDefault(EquipmentModule.MEAL.get(), 0) > 0)
            lines.add(text("meal", s.get(EquipmentModule.MEAL.get())));
        if (fused(s)) lines.add(text("hint", free(s)));
        for (Graft g : Graft.values()) if (line.has(g)) lines.add(text(g.name().toLowerCase(Locale.ROOT)));
        if (down(s))
            lines.add(text("down", Lineage.LAST_CHANCE - line.failures()).withStyle(net.minecraft.ChatFormatting.RED));
        else if (hungry(s)) lines.add(text("hungry").withStyle(net.minecraft.ChatFormatting.RED));
    }
}
