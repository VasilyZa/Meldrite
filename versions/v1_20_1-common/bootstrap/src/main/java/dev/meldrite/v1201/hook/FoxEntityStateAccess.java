package dev.meldrite.v1201.hook;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.animal.Fox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Fox.class)
public interface FoxEntityStateAccess {
    @Accessor("DATA_TRUSTED_ID_0") static EntityDataAccessor<Optional<UUID>> meldrite$firstTrusted() { throw new AssertionError("Mixin not applied"); }
    @Accessor("DATA_TRUSTED_ID_1") static EntityDataAccessor<Optional<UUID>> meldrite$secondTrusted() { throw new AssertionError("Mixin not applied"); }
    @Invoker("setSleeping") void meldrite$sleeping(boolean value);
    @Invoker("isDefending") boolean meldrite$isDefending();
    @Invoker("setDefending") void meldrite$defending(boolean value);
    @Invoker("setFaceplanted") void meldrite$faceplanted(boolean value);
}
