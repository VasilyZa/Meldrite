package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraftforge.common.util.BlockSnapshot;
import org.bukkit.block.BlockState;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockState;

/** Projects Forge's captured placement into the shared Bukkit event decision. */
public final class ForgeBlockPlaceEvents {
    private ForgeBlockPlaceEvents() { }

    public static boolean cancelled(UseOnContext context, List<BlockSnapshot> snapshots, boolean cancelled) {
        if (!(context.getPlayer() instanceof ServerPlayer player)) return cancelled;
        var replaced = new ArrayList<BlockState>(snapshots.size());
        for (var snapshot : snapshots) {
            if (!(snapshot.getLevel() instanceof ServerLevel world) || world != player.serverLevel()) {
                throw new IllegalStateException("Captured block placement belongs to a different server world");
            }
            replaced.add(CraftBlockState.createCaptured(world, snapshot.getPos(),
                    snapshot.getReplacedBlock(), snapshot.getBlockEntity()));
        }
        return NativeBlockPlaceEvents.cancelled(player, context.getHand(), context.getClickedPos(), replaced, cancelled);
    }
}
