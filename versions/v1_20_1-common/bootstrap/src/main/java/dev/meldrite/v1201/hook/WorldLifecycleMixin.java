package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeWorldData;
import dev.meldrite.v1201.compat.NativeWorldLifecycle;
import dev.meldrite.v1201.compat.NativeWorldTasks;
import dev.meldrite.v1201.compat.WorldLifecycleAccess;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProgressListener;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.level.storage.WorldData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Binds independent world data at native construction, save and close boundaries. */
@Mixin(ServerLevel.class)
public abstract class WorldLifecycleMixin implements WorldLifecycleAccess {
    @Shadow private ServerLevelData serverLevelData;
    @Unique private NativeWorldData meldrite$worldData;
    @Unique private int meldrite$worldTickDepth;
    @Unique private volatile boolean meldrite$worldClosed;
    @Unique private boolean meldrite$worldSaving;
    @Unique private boolean meldrite$worldUnloading;
    @Unique private final NativeWorldTasks meldrite$worldTasks = new NativeWorldTasks();

    @Override public NativeWorldData meldrite$worldData() { return meldrite$worldData; }
    @Override public void meldrite$worldData(NativeWorldData data) {
        if (meldrite$worldData != null) throw new IllegalStateException("WORLD_STORAGE_ALREADY_BOUND");
        meldrite$worldData = java.util.Objects.requireNonNull(data);
    }
    @Override public boolean meldrite$worldTicking() { return meldrite$worldTickDepth > 0; }
    @Override public void meldrite$beginWorldTick() { meldrite$worldTickDepth++; }
    @Override public void meldrite$endWorldTick() { meldrite$worldTickDepth--; }
    @Override public boolean meldrite$worldClosed() { return meldrite$worldClosed; }
    @Override public boolean meldrite$worldSaving() { return meldrite$worldSaving; }
    @Override public boolean meldrite$worldUnloading() { return meldrite$worldUnloading; }
    @Override public void meldrite$worldUnloading(boolean unloading) { meldrite$worldUnloading = unloading; }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;execute(Ljava/lang/Runnable;)V"), require = 3, allow = 3)
    private void meldrite$queueWorldTask(MinecraftServer server, Runnable action, Operation<Void> original) {
        NativeWorldTasks.Task task = meldrite$worldTasks.register(action);
        if (task == null) return;
        try { original.call(server, task); }
        catch (Throwable failure) {
            task.cancel();
            throw failure;
        }
    }

    @WrapMethod(method = "tick")
    private void meldrite$tick(BooleanSupplier hasTimeLeft, Operation<Void> original) {
        // A loader may still hold this level in the current tick's world snapshot.
        if (meldrite$worldClosed) return;
        meldrite$beginWorldTick();
        try { original.call(hasTimeLeft); }
        finally { meldrite$endWorldTick(); }
    }

    @Redirect(method = {"<init>", "saveLevelData", "findNearestMapStructure", "isFlat", "getSeed", "enabledFeatures"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;getWorldData()Lnet/minecraft/world/level/storage/WorldData;"), require = 1)
    private WorldData meldrite$independentData(MinecraftServer server) {
        return serverLevelData instanceof WorldData data ? data : server.getWorldData();
    }

    @WrapMethod(method = "save")
    private void meldrite$save(ProgressListener progress, boolean flush, boolean skip, Operation<Void> original) {
        // A save-all snapshot can contain a level unloaded by an earlier save callback.
        if (meldrite$worldClosed) return;
        if (meldrite$worldSaving) throw new IllegalStateException("WORLD_SAVE_REENTRY");
        ServerLevel world = (ServerLevel) (Object) this;
        meldrite$worldSaving = true;
        try {
            if (!skip && org.bukkit.Bukkit.getServer() != null && !org.bukkit.Bukkit.getServer().isStopping()) {
                org.bukkit.Bukkit.getPluginManager().callEvent(new org.bukkit.event.world.WorldSaveEvent(
                        dev.meldrite.v1201.compat.NativeEntityExtensions.world(world)));
            }
            if (!skip) meldrite$worldTasks.drain();
            original.call(progress, flush, skip);
            if (!skip && meldrite$worldData != null) meldrite$worldData.save(world);
        } finally {
            meldrite$worldSaving = false;
        }
    }

    @WrapMethod(method = "close")
    private void meldrite$close(Operation<Void> original) throws Throwable {
        meldrite$worldClosed = true;
        Throwable failure = null;
        try { meldrite$worldTasks.close(NativeWorldLifecycle.discarding()); }
        catch (Throwable tasks) { failure = tasks; }
        try { original.call(); }
        catch (Throwable closed) {
            if (failure == null) failure = closed;
            else if (failure != closed) failure.addSuppressed(closed);
        }
        if (meldrite$worldData != null) {
            try { meldrite$worldData.close(); }
            catch (Throwable cleanup) {
                if (failure == null) failure = cleanup;
                else if (failure != cleanup) failure.addSuppressed(cleanup);
            }
        }
        if (failure != null) throw failure;
    }
}
