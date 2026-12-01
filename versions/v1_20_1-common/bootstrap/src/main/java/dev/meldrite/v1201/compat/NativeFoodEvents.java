package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.entity.FoodLevelChangeEvent;

/** Coordinates food callbacks at the native nutrition and hunger writes. */
public final class NativeFoodEvents {
    private static final ThreadLocal<ItemEating> ITEM_EATING = new ThreadLocal<>();
    private static final ThreadLocal<CakeEating> CAKE_EATING = new ThreadLocal<>();
    private static final ThreadLocal<Consumption> CONSUMPTION = new ThreadLocal<>();

    private NativeFoodEvents() { }

    public static final class State {
        private long revision;
        private boolean ticking;
        private boolean saturating;

        public void changed() {
            ++revision;
        }
    }

    /** Carries a superseded food action back to completeUsingItem's replacement writes. */
    public static final class Consumption implements AutoCloseable {
        private final LivingEntity entity;
        private final long revision;
        private final ItemStack useItem;
        private final InteractionHand hand;
        private final Consumption parent;
        private boolean interrupted;

        private Consumption(LivingEntity entity, long revision) {
            this.entity = entity;
            this.revision = revision;
            this.useItem = entity.getUseItem();
            this.hand = entity.getUsedItemHand();
            this.parent = CONSUMPTION.get();
            CONSUMPTION.set(this);
        }

        @Override
        public void close() {
            if (parent == null) CONSUMPTION.remove(); else CONSUMPTION.set(parent);
        }
    }

    public static Consumption beginConsumption(LivingEntity entity, long revision) {
        return entity instanceof ServerPlayer && NativeEntityExtensions.eventsAvailable()
                ? new Consumption(entity, revision) : null;
    }

    public static boolean consumptionInterrupted(LivingEntity entity) {
        var consumption = consumption(entity);
        return consumption != null && consumption.interrupted;
    }

    public static boolean consumptionUseChanged(LivingEntity entity, long revision) {
        var consumption = consumption(entity);
        return consumption != null && consumption.interrupted
                && (consumption.revision != revision || !entity.isUsingItem()
                || entity.getUseItem() != consumption.useItem || entity.getUsedItemHand() != consumption.hand);
    }

    public static ItemStack withItemEating(Player entity, Level level, ItemStack item,
            Operation<ItemStack> original) {
        if (!(entity instanceof ServerPlayer player)) return original.call(level, item);
        if (NativeEntityExtensions.eventsAvailable()) NativeEntityExtensions.requireThread(player);
        if (itemEating(player, item) != null) return item;
        if (!listening()) return original.call(level, item);
        var previous = ITEM_EATING.get();
        var attempt = new ItemEating(player, player.getFoodData(), level, item, previous);
        ITEM_EATING.set(attempt);
        try {
            return original.call(level, item);
        } finally {
            if (previous == null) ITEM_EATING.remove(); else ITEM_EATING.set(previous);
        }
    }

    /** Both platform item overloads pass their already resolved nutrition here. */
    public static void applyItemNutrition(FoodData food, int nutrition, float saturation, ItemStack item,
            Operation<Void> original) {
        ItemEating attempt = ITEM_EATING.get();
        while (attempt != null && (attempt.food != food || attempt.item != item)) attempt = attempt.parent;
        if (attempt != null && attempt.dispatching) return;
        if (attempt == null || !listening()) {
            original.call(food, nutrition, saturation);
            return;
        }
        var current = attempt;
        var source = ItemSource.capture(current.player, food, current.level, item);
        current.source = source;
        current.wasUsing = source.using;
        current.dispatching = true;
        try {
            change(current.player, food, food.getFoodLevel() + nutrition, item, () -> {
                current.interrupted = !source.unchanged(current.player, food, item);
                return !current.interrupted;
            }, selected -> original.call(food, selected - source.foodLevel, saturation));
        } finally {
            current.dispatching = false;
        }
    }

    public static boolean itemInterrupted(Player player, ItemStack item) {
        var attempt = itemEating(player, item);
        if (attempt != null && attempt.source != null && !attempt.source.unchanged(attempt.player, attempt.food, item)) {
            attempt.interrupted = true;
        }
        if (attempt == null || !attempt.interrupted) return false;
        var consumption = consumption(player);
        if (consumption != null) consumption.interrupted = true;
        var connection = attempt.player.connection;
        if (connection != null) connection.player.inventoryMenu.sendAllDataToRemote();
        return true;
    }

    public static ItemStack interruptedItemResult(Player player, ItemStack item) {
        var attempt = itemEating(player, item);
        // completeUsingItem must observe its current use item after a callback supersedes the action.
        return attempt != null && attempt.wasUsing ? player.getUseItem() : item;
    }

    public static InteractionResult withCakeEating(LevelAccessor world, BlockPos pos, BlockState block,
            Player entity, Operation<InteractionResult> original) {
        if (!(entity instanceof ServerPlayer player)) return original.call(world, pos, block, entity);
        if (NativeEntityExtensions.eventsAvailable()) NativeEntityExtensions.requireThread(player);
        var previous = CAKE_EATING.get();
        for (var current = previous; current != null; current = current.parent) {
            if (current.world == world && current.pos.equals(pos)) return InteractionResult.FAIL;
        }
        if (!listening()) return original.call(world, pos, block, entity);
        // Candle cake supplies a plain cake state to CakeBlock.eat.
        var attempt = new CakeEating(player, player.getFoodData(), world, pos.immutable(),
                world.getBlockState(pos), player.level(), previous);
        CAKE_EATING.set(attempt);
        try {
            return original.call(world, pos, block, entity);
        } finally {
            if (previous == null) CAKE_EATING.remove(); else CAKE_EATING.set(previous);
        }
    }

    public static void applyCakeNutrition(FoodData food, int nutrition, float saturation,
            LevelAccessor world, BlockPos pos, Player player, Operation<Void> original) {
        var attempt = cakeEating(world, pos, player);
        if (attempt == null || !listening()) {
            original.call(food, nutrition, saturation);
            return;
        }
        int before = food.getFoodLevel();
        change(attempt.player, food, before + nutrition, null, () -> {
            attempt.interrupted = !samePlayer(attempt.player, attempt.food, attempt.playerWorld)
                    || world.getBlockState(pos) != attempt.block;
            return !attempt.interrupted;
        }, selected -> original.call(food, selected - before, saturation));
    }

    public static boolean cakeInterrupted(LevelAccessor world, BlockPos pos, Player player) {
        var attempt = cakeEating(world, pos, player);
        return attempt != null && (attempt.interrupted || !samePlayer(attempt.player, attempt.food, attempt.playerWorld)
                || world.getBlockState(pos) != attempt.block);
    }

    public static void applySaturation(FoodData food, int nutrition, float saturation, LivingEntity entity,
            Operation<Void> original) {
        if (!(entity instanceof ServerPlayer player)) {
            original.call(food, nutrition, saturation);
            return;
        }
        if (NativeEntityExtensions.eventsAvailable()) NativeEntityExtensions.requireThread(player);
        var state = state(food);
        if (state.saturating) return;
        if (!listening()) {
            original.call(food, nutrition, saturation);
            return;
        }
        state.saturating = true;
        int before = food.getFoodLevel();
        try {
            change(player, food, before + nutrition, null, () -> true,
                    selected -> original.call(food, selected - before, saturation));
        } finally {
            state.saturating = false;
        }
    }

    public static void tick(FoodData food, Player player, Operation<Void> original) {
        if (player instanceof ServerPlayer && NativeEntityExtensions.eventsAvailable()) NativeEntityExtensions.requireThread(player);
        var state = state(food);
        if (state.ticking) return;
        state.ticking = true;
        state.changed();
        try {
            original.call(player);
        } finally {
            state.ticking = false;
        }
    }

    public static void consumeHunger(FoodData food, int proposed, Player entity, Operation<Void> original) {
        if (!(entity instanceof ServerPlayer player) || !listening()) {
            original.call(food, proposed);
            return;
        }
        change(player, food, proposed, null, () -> true, selected -> {
            original.call(food, selected);
            state(food).changed();
        });
    }

    private static void change(ServerPlayer player, FoodData food, int proposed, ItemStack item,
            BooleanSupplier sourceUnchanged, IntConsumer apply) {
        NativeEntityExtensions.requireThread(player);
        var before = FoodSnapshot.capture(player, food);
        try {
            boolean validSource = sourceUnchanged.getAsBoolean();
            if (validSource && samePlayer(player, food, before.world)) {
                var event = new FoodLevelChangeEvent((HumanEntity) NativeEntityExtensions.bukkit(player), proposed,
                        item == null ? null : CraftItemStack.asBukkitCopy(item));
                Bukkit.getPluginManager().callEvent(event);
                validSource = sourceUnchanged.getAsBoolean();
                if (validSource && before.unchanged(player, food) && !event.isCancelled()) {
                    apply.accept(event.getFoodLevel());
                }
            }
        } catch (RuntimeException | Error failure) {
            try {
                synchronize(player);
            } catch (RuntimeException | Error syncFailure) {
                failure.addSuppressed(syncFailure);
            }
            throw failure;
        }
        synchronize(player);
    }

    private static void synchronize(ServerPlayer player) {
        var connection = player.connection;
        if (connection == null) return;
        var current = connection.player;
        var food = current.getFoodData();
        connection.send(new ClientboundSetHealthPacket(current.getHealth(), food.getFoodLevel(), food.getSaturationLevel()));
    }

    private static boolean listening() {
        return NativeEntityExtensions.eventsAvailable()
                && FoodLevelChangeEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

    private static State state(FoodData food) {
        return ((FoodDataEventAccess) food).meldrite$foodEventState();
    }

    private static Consumption consumption(LivingEntity entity) {
        for (var current = CONSUMPTION.get(); current != null; current = current.parent) {
            if (current.entity == entity) return current;
        }
        return null;
    }

    private static boolean samePlayer(ServerPlayer player, FoodData food, Level world) {
        return !player.isRemoved() && player.isAlive() && player.level() == world && player.getFoodData() == food;
    }

    private static ItemEating itemEating(Player player, ItemStack item) {
        for (var current = ITEM_EATING.get(); current != null; current = current.parent) {
            if (current.player == player && current.item == item) return current;
        }
        return null;
    }

    private static CakeEating cakeEating(LevelAccessor world, BlockPos pos, Player player) {
        for (var current = CAKE_EATING.get(); current != null; current = current.parent) {
            if (current.world == world && current.pos.equals(pos) && current.player == player) return current;
        }
        return null;
    }

    private record FoodSnapshot(Level world, int level, float saturation, float exhaustion, long revision) {
        private static FoodSnapshot capture(ServerPlayer player, FoodData food) {
            return new FoodSnapshot(player.level(), food.getFoodLevel(), food.getSaturationLevel(),
                    food.getExhaustionLevel(), state(food).revision);
        }

        private boolean unchanged(ServerPlayer player, FoodData food) {
            return samePlayer(player, food, world) && state(food).revision == revision && food.getFoodLevel() == level
                    && Float.compare(food.getSaturationLevel(), saturation) == 0
                    && Float.compare(food.getExhaustionLevel(), exhaustion) == 0;
        }
    }

    private record ItemSource(Level world, int foodLevel, ItemStack snapshot, InteractionHand hand,
            ItemStack heldItem, ItemStack heldSnapshot,
            boolean using, ItemStack useItem, ItemStack useSnapshot, InteractionHand useHand, int remainingTicks) {
        private static ItemSource capture(ServerPlayer player, FoodData food, Level world, ItemStack item) {
            InteractionHand hand = null;
            if (player.getMainHandItem() == item) hand = InteractionHand.MAIN_HAND;
            else if (player.getOffhandItem() == item) hand = InteractionHand.OFF_HAND;
            boolean using = player.isUsingItem();
            if (hand == null && using) hand = player.getUsedItemHand();
            var heldItem = hand == null ? ItemStack.EMPTY : player.getItemInHand(hand);
            var useItem = player.getUseItem();
            return new ItemSource(world, food.getFoodLevel(), item.copy(), hand, heldItem, heldItem.copy(), using,
                    useItem, useItem.copy(), using ? player.getUsedItemHand() : null, player.getUseItemRemainingTicks());
        }

        private boolean unchanged(ServerPlayer player, FoodData food, ItemStack item) {
            return samePlayer(player, food, world) && ItemStack.matches(item, snapshot)
                    && (hand == null || (player.getItemInHand(hand) == heldItem && ItemStack.matches(heldItem, heldSnapshot)))
                    && player.isUsingItem() == using && player.getUseItem() == useItem
                    && ItemStack.matches(useItem, useSnapshot) && player.getUseItemRemainingTicks() == remainingTicks
                    && (!using || player.getUsedItemHand() == useHand);
        }
    }

    private static final class ItemEating {
        private final ServerPlayer player;
        private final FoodData food;
        private final Level level;
        private final ItemStack item;
        private final ItemEating parent;
        private ItemSource source;
        private boolean dispatching;
        private boolean interrupted;
        private boolean wasUsing;

        private ItemEating(ServerPlayer player, FoodData food, Level level, ItemStack item, ItemEating parent) {
            this.player = player;
            this.food = food;
            this.level = level;
            this.item = item;
            this.parent = parent;
        }
    }

    private static final class CakeEating {
        private final ServerPlayer player;
        private final FoodData food;
        private final LevelAccessor world;
        private final BlockPos pos;
        private final BlockState block;
        private final Level playerWorld;
        private final CakeEating parent;
        private boolean interrupted;

        private CakeEating(ServerPlayer player, FoodData food, LevelAccessor world, BlockPos pos,
                BlockState block, Level playerWorld, CakeEating parent) {
            this.player = player;
            this.food = food;
            this.world = world;
            this.pos = pos;
            this.block = block;
            this.playerWorld = playerWorld;
            this.parent = parent;
        }
    }
}
