package dev.meldrite.v1201.compat;

import java.util.List;
import net.minecraft.world.item.ItemStack;

/** Death decisions belong to the native player until its replacement has been published. */
public interface NativePlayerDeathAccess {
    NativePlayerDeathEvents.Result meldrite$playerDeathResult();

    void meldrite$playerDeathResult(NativePlayerDeathEvents.Result result);

    List<ItemStack> meldrite$playerDeathRecovery();

    void meldrite$playerDeathRecovery(List<ItemStack> items);
}
