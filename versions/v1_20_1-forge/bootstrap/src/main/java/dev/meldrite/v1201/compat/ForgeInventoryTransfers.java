package dev.meldrite.v1201.compat;

import java.util.function.BooleanSupplier;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import org.apache.commons.lang3.tuple.Pair;

/** Keeps capability validity and native hopper fallback within the same transfer attempt. */
public final class ForgeInventoryTransfers {
    private static final ThreadLocal<Insertion> INSERTION = new ThreadLocal<>();

    private ForgeInventoryTransfers() { }

    public static Binding binding(Pair<IItemHandler, Object> provider, Direction side) {
        return new Binding((BlockEntity) provider.getValue(), provider.getKey(), side);
    }

    public static Insertion insert(HopperBlockEntity source, BooleanSupplier original) {
        var previous = INSERTION.get();
        var attempt = new Insertion(source);
        INSERTION.set(attempt);
        try {
            attempt.moved = original.getAsBoolean();
            return attempt;
        } finally {
            if (previous == null) INSERTION.remove(); else INSERTION.set(previous);
        }
    }

    public static void rejectInsertion(HopperBlockEntity source) {
        var attempt = INSERTION.get();
        if (attempt != null && attempt.source == source) attempt.rejected = true;
        NativeInventoryTransfers.cooldown(source);
    }

    public record Binding(BlockEntity owner, IItemHandler handler, Direction side) {
        public Object identity() {
            return handler instanceof InvWrapper wrapper ? wrapper.getInv() : owner;
        }

        public boolean current() {
            var world = owner.getLevel();
            return world != null && !world.isClientSide && !owner.isRemoved()
                    && world.hasChunkAt(owner.getBlockPos()) && world.getBlockEntity(owner.getBlockPos()) == owner
                    && owner.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElse(null) == handler;
        }

        public IItemHandler requireHandler() {
            if (!org.bukkit.Bukkit.isPrimaryThread()) throw new IllegalStateException("INVENTORY_TRANSFER_REQUIRES_MAIN_THREAD");
            if (!current()) throw new IllegalStateException("FORGE_ITEM_HANDLER_NO_LONGER_CURRENT");
            return handler;
        }

        public boolean unchanged(int slot, ItemStack snapshot) {
            return current() && slot < handler.getSlots() && ItemStack.matches(handler.getStackInSlot(slot), snapshot);
        }
    }

    public static final class Insertion {
        private final HopperBlockEntity source;
        private boolean moved;
        private boolean rejected;

        private Insertion(HopperBlockEntity source) { this.source = source; }
        public boolean moved() { return moved; }
        public boolean rejected() { return rejected; }
    }
}
