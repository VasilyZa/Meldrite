package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.animal.horse.Llama;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Llama.class)
public interface LlamaEntityPaperAccessMixin {
    @Invoker("setStrength") void meldrite$setStrength(int strength);
    @Accessor("caravanTail") Llama meldrite$getFollower();
}
