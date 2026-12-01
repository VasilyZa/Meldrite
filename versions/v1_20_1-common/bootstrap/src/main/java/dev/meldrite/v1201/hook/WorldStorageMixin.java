package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.WorldStorageAccess;
import java.nio.file.Path;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelStorageSource.LevelStorageAccess.class)
public abstract class WorldStorageMixin implements WorldStorageAccess {
    @Unique private Path meldrite$root;

    @Override public void meldrite$worldRoot(Path root) {
        if (meldrite$root != null) throw new IllegalStateException("WORLD_STORAGE_ROOT_ALREADY_BOUND");
        meldrite$root = java.util.Objects.requireNonNull(root);
    }

    @Inject(method = "getDimensionPath", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$independentDirectory(ResourceKey<Level> key, CallbackInfoReturnable<Path> callback) {
        if (meldrite$root != null) callback.setReturnValue(meldrite$root);
    }
}
