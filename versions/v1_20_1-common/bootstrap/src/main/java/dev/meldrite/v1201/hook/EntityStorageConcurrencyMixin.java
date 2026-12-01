package dev.meldrite.v1201.hook;

import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityStorage.class)
public abstract class EntityStorageConcurrencyMixin {
    @Shadow @Final @Mutable private LongSet emptyChunks;

    @Inject(method = "<init>", at = @At("RETURN"), require = 1, allow = 1)
    private void meldrite$synchronizeEmptyChunks(CallbackInfo callback) {
        // Entity deserialization updates this cache while the server thread reads and saves chunks.
        emptyChunks = LongSets.synchronize(emptyChunks);
    }
}
