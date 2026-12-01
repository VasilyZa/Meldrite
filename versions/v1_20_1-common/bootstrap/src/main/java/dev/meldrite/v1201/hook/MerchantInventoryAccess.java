package dev.meldrite.v1201.hook;

import net.minecraft.world.inventory.MerchantContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MerchantContainer.class)
public interface MerchantInventoryAccess {
    @Accessor("selectionHint") int meldrite$getOfferIndex();
}
