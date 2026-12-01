package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Villager.class)
public interface VillagerEntityPaperAccessMixin {
    @Accessor("numberOfRestocksToday") int meldrite$getRestocksToday();
    @Accessor("numberOfRestocksToday") void meldrite$setRestocksToday(int restocks);
    @Invoker("increaseMerchantCareer") void meldrite$levelUp();
    @Invoker("setUnhappy") void meldrite$shakeHead();
    @Invoker("releaseAllPois") void meldrite$releaseAllTickets();
}
