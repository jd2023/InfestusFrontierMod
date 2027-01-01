package org.jd.infestusfrontier.equipment;

import static org.jd.infestusfrontier.core.equipment.Evolution.*;
import static org.jd.infestusfrontier.equipment.EquipmentEvents.*;
import static org.jd.infestusfrontier.equipment.Traits.*;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.jd.infestusfrontier.core.equipment.Evolution;
import org.jd.infestusfrontier.core.foundation.Biomass;
import org.jd.infestusfrontier.equipment.api.Reserves;

final class Fieldwork {
    private Fieldwork() {}

    static final int EXTRA = 8, COST = 2, SURVEY_DELAY = 60;

    static void speed(PlayerEvent.BreakSpeed e) {
        var p = e.getEntity();
        var s = p.getMainHandItem();
        if (down(s)) {
            e.setCanceled(true);
            return;
        }
        var block = e.getState();
        double rate = active(s)
                .map(n -> switch (n.root()) {
                    case EXCAVATOR, LUMBERJACK, EARTHMOVER -> .75;
                    case PRECISION_MINER -> .7;
                    case PROSPECTOR -> block.is(Tags.Blocks.ORES) ? 1.15 : .6;
                    case FORESTER -> block.is(BlockTags.LEAVES) ? 1.6 : .65;
                    case WOODWORKER -> block.is(BlockTags.PLANKS) ? 1.4 : .6;
                    case MATERIAL_GATHERER -> block.is(BlockTags.SAND) || block.is(Blocks.CLAY) ? 1.4 : .6;
                    case LANDSCAPER, PLANTER -> .6;
                    case HARVESTER, CULTIVATOR -> .65;
                    default -> 1d;
                })
                .orElse(1d);
        var legs = p.getItemBySlot(EquipmentSlot.LEGS);
        if (has(legs, WORK_BRACE) && p.onGround() && p.getDeltaMovement().horizontalDistanceSqr() < .001)
            rate *= has(legs, MINING_BRACE) && block.is(BlockTags.MINEABLE_WITH_PICKAXE)
                            || has(legs, CULTIVATION_BRACE) && block.is(BlockTags.MINEABLE_WITH_HOE)
                    ? 1.5
                    : 1.15;
        if (rate != 1) e.setNewSpeed((float) (e.getNewSpeed() * rate));
    }

    static void drops(BlockDropsEvent e) {
        if (!(e.getBreaker() instanceof ServerPlayer p)
                || !EquipmentModule.survival(p)
                || p.getData(EquipmentModule.SPREADING)) return;
        var s = p.getMainHandItem();
        var b = e.getState();
        if (!ItemStack.isSameItem(s, e.getTool()) || active(s).isEmpty()) return;
        if ((has(s, SPECIMEN_EXTRACTOR) && b.is(Tags.Blocks.GLASS_BLOCKS)
                        || has(s, CRYSTAL_HARVESTER) && b.is(Blocks.AMETHYST_CLUSTER)
                        || has(s, CORE_EXTRACTOR) && b.is(Tags.Blocks.ORES))
                && e.getBlockEntity() == null
                && b.getBlock().asItem() != Items.AIR
                && pay(s, 3)) {
            var pos = Vec3.atCenterOf(e.getPos());
            e.getDrops().clear();
            e.setDroppedExperience(0);
            e.getDrops().add(new ItemEntity(p.level(), pos.x, pos.y, pos.z, new ItemStack(b.getBlock())));
        }
        if ((has(s, PRECISION_MINER) || has(s, MATERIAL_GATHERER) || has(s, JOINERY_EXTRACTOR))
                && !e.getDrops().isEmpty()
                && pay(s, 1)) for (var drop : e.getDrops().stream().limit(LIMIT).toList()) drop.setPos(p.position());
        if (has(s, ROOT_PLANTER)
                && b.is(BlockTags.LOGS)
                && p.getOffhandItem().is(ItemTags.SAPLINGS)
                && safe(p, e.getPos())
                && p.level().isEmptyBlock(e.getPos())) offhand(p, s, e.getPos().below());
    }

    static void mine(ServerPlayer p, ItemStack s, BlockPos origin, BlockState b, Direction face) {
        if (!admit(p) || down(s)) return;
        Direction f = p.getDirection(), side = f.getClockWise();
        var n = active(s).orElseThrow();
        var positions = new LinkedHashSet<BlockPos>();
        boolean connected = false;
        Predicate<BlockState> accepts = t -> t.is(b.getBlock());
        switch (n.root()) {
            case EXCAVATOR, EARTHMOVER -> {
                var tag = n.host == Host.PICK ? BlockTags.MINEABLE_WITH_PICKAXE : BlockTags.MINEABLE_WITH_SHOVEL;
                accepts = t -> t.is(tag) && !t.is(Tags.Blocks.ORES);
                if (!accepts.test(b)) return;
                switch (n) {
                    case GALLERY_CUTTER, FOUNDATION_DIGGER, TERRACE_CUTTER -> {
                        for (int a = -1; a <= 1; a++)
                            for (int z = -1; z <= 1; z++)
                                positions.add(
                                        origin.relative(side, a).relative(n == GALLERY_CUTTER ? Direction.UP : f, z));
                    }
                    case TUNNEL_BORER -> {
                        positions.add(origin.above());
                        positions.add(origin.relative(side));
                        positions.add(origin.relative(side).above());
                    }
                    case DESCENT_BORER, SLOPE_CUTTER -> {
                        for (int i = 1; i <= 3; i++) {
                            positions.add(origin.relative(f, i).below(i));
                            positions.add(origin.relative(f, i).below(i - 1));
                        }
                    }
                    case IMPACT_BREAKER -> {
                        if (b.getDestroySpeed(p.level(), origin) >= 1.5f)
                            line(positions, origin, face.getOpposite(), 2);
                    }
                    case QUARRY_BREAKER, GRADER, BENCH_CUTTER -> {
                        int span = n == BENCH_CUTTER ? 3 : 1;
                        line(positions, origin, side, span);
                        line(positions, origin, side.getOpposite(), span);
                    }
                    case TRENCHER, DRAINAGE_CUTTER -> line(positions, origin, f, n == TRENCHER ? 2 : 6);
                    default -> positions.add(origin.above());
                }
            }
            case PROSPECTOR -> {
                if (!n.includes(VEIN_HUNTER) || !b.is(Tags.Blocks.ORES)) return;
                if (n == DEEP_DRILLER) line(positions, origin, face.getOpposite(), 4);
                else connected = true;
            }
            case LUMBERJACK -> {
                if (!b.is(BlockTags.LOGS)) return;
                switch (n) {
                    case TREE_FELLER, CANOPY_FELLER -> connected = true;
                    case TRUNK_SPLITTER -> {
                        for (int x = 0; x <= 1; x++)
                            for (int y = 0; y <= 1; y++)
                                for (int z = 0; z <= 1; z++) positions.add(origin.offset(x, y, z));
                    }
                    case CROSSCUT_SAW -> line(positions, origin, f, 8);
                    case LOGGING_SAW -> line(positions, origin, face.getOpposite(), 2);
                    default -> line(positions, origin, Direction.UP, n == VERTICAL_SAW ? 8 : 1);
                }
            }
            case FORESTER -> {
                if (!b.is(BlockTags.LEAVES)) return;
                connected = true;
            }
            case WOODWORKER -> {
                if (!b.is(BlockTags.PLANKS)) return;
                line(positions, origin, side, n == FRAME_CUTTER ? 6 : n.includes(DISMANTLER) ? 3 : 1);
            }
            case MATERIAL_GATHERER -> {
                if (!n.includes(SEDIMENT_COLLECTOR) || !(b.is(BlockTags.SAND) || b.is(Blocks.CLAY))) return;
                connected = true;
            }
            default -> {
                return;
            }
        }
        int limit = switch (n) {
            case VEIN_HUNTER, TREE_FELLER, ORCHARD_KEEPER, SEED_COLLECTOR, FRUIT_GATHERER -> 3;
            case CLAY_DREDGER -> b.is(Blocks.CLAY) && p.isInWater() ? EXTRA : 1;
            case SAND_HARVESTER -> b.is(BlockTags.SAND) ? EXTRA : 1;
            case SEDIMENT_COLLECTOR, FORESTER -> 1;
            default -> EXTRA;
        };
        if (connected) flood(p, origin, positions, accepts, limit);
        positions.remove(origin);
        p.setData(EquipmentModule.SPREADING, true);
        try {
            int left = limit;
            for (var pos : positions) {
                if (left == 0 || p.getMainHandItem() != s || down(s)) break;
                if (!safe(p, pos)) continue;
                var other = p.level().getBlockState(pos);
                if (!accepts.test(other)
                        || other.hasBlockEntity()
                        || other.getDestroySpeed(p.level(), pos) < 0
                        || s.getDestroySpeed(other) <= 1
                        || !other.canHarvestBlock(p.level(), pos, p)) continue;
                if (breakPaid(p, s, pos)) left--;
            }
        } finally {
            p.removeData(EquipmentModule.SPREADING);
        }
    }

    private static void line(Set<BlockPos> out, BlockPos from, Direction d, int length) {
        for (int i = 1; i <= length; i++) out.add(from.relative(d, i));
    }

    private static void flood(
            ServerPlayer p, BlockPos origin, Set<BlockPos> positions, Predicate<BlockState> accepts, int limit) {
        var q = new ArrayDeque<BlockPos>();
        q.add(origin);
        while (!q.isEmpty() && positions.size() < limit) {
            var at = q.removeFirst();
            for (var d : Direction.values()) {
                var pos = at.relative(d);
                if (!pos.equals(origin)
                        && !positions.contains(pos)
                        && safe(p, pos)
                        && accepts.test(p.level().getBlockState(pos))) {
                    positions.add(pos);
                    q.add(pos);
                    if (positions.size() == limit) return;
                }
            }
        }
    }

    private static boolean breakPaid(ServerPlayer p, ItemStack s, BlockPos pos) {
        if (!pay(s, COST)) return false;
        if (p.gameMode.destroyBlock(pos)) return true;
        refund(s);
        return false;
    }

    private static void refund(ItemStack s) {
        Reserves.fill(
                s,
                Biomass.of(state(s).has(org.jd.infestusfrontier.core.equipment.Lineage.Graft.EFFICIENCY) ? 1 : COST));
    }

    static InteractionResult use(UseOnContext ctx) {
        var s = ctx.getItemInHand();
        if (down(s)) return InteractionResult.FAIL;
        if (!(ctx.getPlayer() instanceof ServerPlayer p)
                || !EquipmentModule.survival(p)
                || ctx.getHand() != InteractionHand.MAIN_HAND
                || p.getData(EquipmentModule.SPREADING)
                || active(s).isEmpty()) return InteractionResult.PASS;
        var at = ctx.getClickedPos();
        if (!safe(p, at) || !admit(p) || p.getCooldowns().isOnCooldown(s.getItem())) return InteractionResult.PASS;
        var n = active(s).orElseThrow();
        if (n.includes(PROSPECTOR)) {
            survey(p, s, at, n);
            return InteractionResult.CONSUME;
        }
        p.setData(EquipmentModule.SPREADING, true);
        boolean changed;
        try {
            changed = workArea(p, s, n, at);
        } finally {
            p.removeData(EquipmentModule.SPREADING);
        }
        if (!changed) return InteractionResult.PASS;
        LivingTools.practice(s, p);
        p.getCooldowns().addCooldown(s.getItem(), 5);
        return InteractionResult.CONSUME;
    }

    private static void survey(ServerPlayer p, ItemStack s, BlockPos at, Evolution n) {
        if (!pay(s, 4)) return;
        p.getCooldowns().addCooldown(s.getItem(), SURVEY_DELAY);
        int range = n == ECHO_LOCATOR ? 6 : n.includes(ORE_SENSOR) ? 4 : 2;
        var level = p.level();
        int count = 0;
        double best = Double.MAX_VALUE;
        var closest = at;
        for (var pos : BlockPos.betweenClosed(at.offset(-range, -range, -range), at.offset(range, range, range))) {
            double distance = pos.distSqr(at);
            if (distance > range * range
                    || !level.hasChunkAt(pos)
                    || !level.getBlockState(pos).is(Tags.Blocks.ORES)) continue;
            if (n == ECHO_LOCATOR
                    && Vec3.atCenterOf(pos).subtract(p.getEyePosition()).dot(p.getLookAngle()) <= 0) continue;
            count++;
            if (distance < best) {
                best = distance;
                closest = pos.immutable();
            }
        }
        var d = closest.subtract(p.blockPosition());
        var direction = Direction.getNearest(d.getX(), d.getY(), d.getZ());
        p.displayClientMessage(
                count == 0
                        ? text("none")
                        : n == ASSAY_PROBE
                                ? text(
                                        "count",
                                        level.getBlockState(closest).getBlock().getName(),
                                        count)
                                : text(
                                        "ore",
                                        level.getBlockState(closest).getBlock().getName(),
                                        Math.round(Math.sqrt(best)),
                                        direction.getName()),
                true);
    }

    private static boolean workArea(ServerPlayer p, ItemStack s, Evolution n, BlockPos at) {
        var b = p.level().getBlockState(at);
        var f = p.getDirection();
        var side = f.getClockWise();
        var cells = new LinkedHashSet<BlockPos>();
        cells.add(at);
        if (n == COPPICE_KEEPER
                && b.is(BlockTags.LOGS)
                && safe(p, at.above())
                && p.level().getBlockState(at.above()).is(b.getBlock())) return breakPaid(p, s, at.above());
        if (n.includes(SIFTER) && p.isShiftKeyDown()) return sift(p, s, n);
        if (n == BEAM_SHAPER
                && p.isShiftKeyDown()
                && b.is(BlockTags.LOGS)
                && b.hasProperty(RotatedPillarBlock.AXIS)
                && b.getValue(RotatedPillarBlock.AXIS) != f.getAxis()) {
            if (!pay(s, COST)) return false;
            if (!p.level().setBlockAndUpdate(at, b.setValue(RotatedPillarBlock.AXIS, f.getAxis()))) {
                refund(s);
                return false;
            }
            wear(p, s);
            return true;
        }
        if (n == IRRIGATION_TENDRIL && p.getOffhandItem().is(Items.WATER_BUCKET) && b.is(Blocks.FARMLAND))
            return water(p, s, at);
        if (n == BARK_STRIPPER || n == TIMBER_SHAPER || n == BEAM_SHAPER) {
            if (!b.is(BlockTags.LOGS)) return false;
            flood(p, at, cells, t -> t.is(b.getBlock()), n == BARK_STRIPPER ? 9 : 3);
        } else if (n == BED_MAKER || n == FIELD_REAPER || n == ROAD_ROLLER || n == COMPOST_SPREADER) {
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) cells.add(at.offset(i, 0, j));
        } else if (n == ORCHARD_SEEDER) {
            cells.add(at.relative(f, 3));
            cells.add(at.relative(side, 3));
        } else if (n == FURROW_MAKER) {
            line(cells, at, f, 2);
            var second = at.relative(side, 2);
            cells.add(second);
            line(cells, second, f, 2);
        } else
            line(
                    cells,
                    at,
                    f,
                    switch (n) {
                        case ROW_REAPER, TRAIL_CUTTER, ROW_SEEDER -> 6;
                        case PATH_MAKER,
                                SOIL_ENGINEER,
                                SEED_DISTRIBUTOR,
                                REAPER,
                                GAP_FILLER,
                                EMBANKMENT_BUILDER,
                                SELECTIVE_HARVESTER,
                                SEED_SAVER,
                                PRODUCE_GATHERER -> 2;
                        case CULTIVATOR, LANDSCAPER -> 1;
                        default -> 0;
                    });
        boolean changed = false;
        for (var pos : cells) {
            if (down(s) || s != p.getMainHandItem()) break;
            if (!safe(p, pos)) continue;
            var t = p.level().getBlockState(pos);
            if (n.includes(HARVESTER) || n.includes(CROP_MAINTAINER) && t.getBlock() instanceof CropBlock) {
                if (!(t.getBlock() instanceof CropBlock crop)
                        || !crop.isMaxAge(t)
                        || n.includes(SELECTIVE_HARVESTER) && !t.is(b.getBlock())) continue;
                if (breakPaid(p, s, pos)) {
                    changed = true;
                    wear(p, s);
                    if (n == REPLANTING_TENDRIL && !down(s) && seed(p)) offhand(p, s, pos.below());
                }
            } else if (n.includes(PLANTER) || n.includes(REGROWTH)) {
                if (seed(p) && (n.includes(PLANTER) || p.getOffhandItem().is(ItemTags.SAPLINGS)) && soil(t))
                    changed |= offhand(p, s, pos);
            } else if (n.includes(NUTRIENT_SUPPLIER)) {
                if (p.getOffhandItem().is(Items.BONE_MEAL) && t.getBlock() instanceof BonemealableBlock) {
                    changed |= offhand(p, s, pos);
                    if (n == FERTILIZER_INJECTOR
                            && !down(s)
                            && p.getOffhandItem().is(Items.BONE_MEAL)) changed |= offhand(p, s, pos);
                }
            } else if (n.includes(EARTH_SHAPER)
                    && p.isShiftKeyDown()
                    && p.getOffhandItem().is(Items.DIRT)) {
                var ground = n == GAP_FILLER ? pos.below() : pos;
                if (safe(p, ground) && p.level().isEmptyBlock(ground.above())) changed |= offhand(p, s, ground);
            } else if ((n.includes(LANDSCAPER) || n.includes(CULTIVATOR)) && soil(t)
                    || n.includes(TIMBER_SHAPER) && t.is(b.getBlock()) && t.is(BlockTags.LOGS)) {
                if (!pay(s, COST)) break;
                var result = p.gameMode.useItemOn(p, p.level(), s, InteractionHand.MAIN_HAND, hit(pos));
                if (result.consumesAction() && p.level().getBlockState(pos) != t) changed = true;
                else refund(s);
            }
        }
        return changed;
    }

    private static boolean soil(BlockState b) {
        return b.is(BlockTags.DIRT) || b.is(Blocks.FARMLAND) || b.is(Blocks.DIRT_PATH);
    }

    private static boolean seed(ServerPlayer p) {
        var s = p.getOffhandItem();
        return s.is(ItemTags.SAPLINGS) || s.getItem() instanceof BlockItem item && item.getBlock() instanceof CropBlock;
    }

    private static boolean offhand(ServerPlayer p, ItemStack s, BlockPos pos) {
        if (!safe(p, pos) || !safe(p, pos.above()) || !pay(s, COST)) return false;
        var result = p.gameMode.useItemOn(p, p.level(), p.getOffhandItem(), InteractionHand.OFF_HAND, hit(pos));
        if (!result.consumesAction()) {
            refund(s);
            return false;
        }
        wear(p, s);
        return true;
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false);
    }

    private static void wear(ServerPlayer p, ItemStack s) {
        s.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
    }

    private static boolean sift(ServerPlayer p, ItemStack s, Evolution n) {
        var stock = p.getOffhandItem();
        int count = n == ORGANIC_SIFTER ? 2 : 4;
        if (stock.getCount() < count || !stock.is(n == GRAVEL_SEPARATOR ? Items.GRAVEL : Items.DIRT) || !pay(s, COST))
            return false;
        stock.shrink(count);
        p.getInventory().placeItemBackInInventory(new ItemStack(n == GRAVEL_SEPARATOR ? Items.FLINT : Items.BONE_MEAL));
        wear(p, s);
        return true;
    }

    private static boolean water(ServerPlayer p, ItemStack s, BlockPos at) {
        boolean changed = false;
        for (var pos : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 0, 1))) {
            if (!safe(p, pos)) continue;
            var t = p.level().getBlockState(pos);
            if (!t.is(Blocks.FARMLAND) || t.getValue(FarmBlock.MOISTURE) == 7) continue;
            if (!changed && !pay(s, COST)) break;
            changed |= p.level().setBlockAndUpdate(pos, t.setValue(FarmBlock.MOISTURE, 7));
        }
        if (changed) {
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BUCKET));
            wear(p, s);
        }
        return changed;
    }

    static void gather(ServerPlayer p, ItemStack s) {
        var n = active(s).orElseThrow();
        Predicate<ItemStack> accept = switch (n) {
            case RETRIEVAL_PICK -> t -> true;
            case FRUIT_GATHERER -> t -> t.is(Items.APPLE);
            case SEED_COLLECTOR -> t -> t.is(ItemTags.SAPLINGS);
            case SEED_SAVER ->
                t -> t.is(Items.WHEAT_SEEDS) || t.is(Items.BEETROOT_SEEDS) || t.is(Items.POTATO) || t.is(Items.CARROT);
            case PRODUCE_GATHERER ->
                t -> t.is(Items.WHEAT) || t.is(Items.BEETROOT) || t.is(Items.POTATO) || t.is(Items.CARROT);
            default -> t -> false;
        };
        if (n != RETRIEVAL_PICK
                && n != FRUIT_GATHERER
                && n != SEED_COLLECTOR
                && n != SEED_SAVER
                && n != PRODUCE_GATHERER) return;
        for (var drop : nearby(
                p,
                ItemEntity.class,
                p.getBoundingBox().inflate(n == RETRIEVAL_PICK ? 5 : 6),
                d -> accept.test(d.getItem()) && !d.hasPickUpDelay())) {
            if (!pay(s, 1)) break;
            drop.playerTouch(p);
        }
    }
}
