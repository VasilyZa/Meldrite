package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Harvest decisions retain native drops and release effects after the block commit. */
public final class NativeBlockHarvestEvents {
    private record Target(ServerLevel world, BlockPos pos) { }
    private static final ThreadLocal<Set<Target>> ACTIVE = new ThreadLocal<>();

    private NativeBlockHarvestEvents() { }

    public static final class Harvest {
        private final NativeNaturalBlockState.Watch watch;
        private final Entity actor;
        private final Vec3 position;
        private final BlockState state;
        private final List<ItemStack> items;
        private final Consumer<ItemStack> drop;
        private boolean allowed;
        private Runnable sound;

        private Harvest(NativeNaturalBlockState.Watch watch, Entity actor, BlockState state,
                List<ItemStack> items, Consumer<ItemStack> drop) {
            this.watch = watch;
            this.actor = actor;
            this.position = actor == null ? null : actor.position();
            this.state = state;
            this.items = items;
            this.drop = drop;
        }

        private boolean actorCurrent() {
            return actor == null || !actor.isRemoved() && actor.level() == watch.world()
                    && actor.position().equals(position);
        }

        public boolean unchanged() {
            return allowed && watch != null && actorCurrent() && watch.unchanged();
        }

        private boolean applied() {
            return allowed && watch != null && actorCurrent() && watch.applied(state);
        }

        public void sound(Runnable effect) {
            sound = effect;
        }

        /** Native item-spawn callbacks run once, after the approved harvest has consumed the fruit. */
        public boolean commit(Level world, BlockPos pos, BlockState proposed, int flags,
                Operation<Boolean> original) {
            if (proposed != state || !unchanged()) return false;
            if (!original.call(world, pos, proposed, flags) || !applied()) return false;
            for (ItemStack item : items) drop.accept(item);
            if (!applied()) return false;
            if (sound != null) sound.run();
            return applied();
        }
    }

    public static Harvest prepare(Entity actor, Level level, BlockPos pos, BlockState before,
            BlockState proposed, InteractionHand hand, ItemStack item, Consumer<ItemStack> drop,
            boolean changeBlockEvent) {
        ServerLevel world = (ServerLevel) level;
        NativeEntityExtensions.requireThread(world);
        var watch = NativeNaturalBlockState.watch(world, pos, null);
        var items = new ArrayList<ItemStack>();
        var harvest = new Harvest(watch, actor, proposed, items, drop);
        if (watch == null || watch.before() != before || !harvest.actorCurrent()) return harvest;
        Target target = new Target(world, pos.immutable());
        Set<Target> active = ACTIVE.get();
        if (active == null) {
            active = new HashSet<>();
            ACTIVE.set(active);
        }
        if (!active.add(target)) return harvest;
        try {
            if (changeBlockEvent && actor != null
                    && !NativeEntityBlockEvents.change(actor, world, pos, before, proposed).unchanged()) {
                return harvest;
            }
            if (actor instanceof Player) {
                var drops = new ArrayList<org.bukkit.inventory.ItemStack>();
                drops.add(CraftItemStack.asCraftMirror(item.copy()));
                var event = new PlayerHarvestBlockEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(actor),
                        watch.facade().getBlockAt(pos.getX(), pos.getY(), pos.getZ()),
                        hand == InteractionHand.MAIN_HAND ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND, drops);
                Bukkit.getPluginManager().callEvent(event);
                if (event.isCancelled()) return harvest;
                for (var stack : event.getItemsHarvested()) {
                    if (stack == null) throw new IllegalArgumentException("Harvested items cannot contain null");
                    items.add(CraftItemStack.asNMSCopy(stack));
                }
            } else {
                items.add(item.copy());
            }
            harvest.allowed = true;
            return harvest;
        } finally {
            active.remove(target);
            if (active.isEmpty()) ACTIVE.remove();
        }
    }
}
