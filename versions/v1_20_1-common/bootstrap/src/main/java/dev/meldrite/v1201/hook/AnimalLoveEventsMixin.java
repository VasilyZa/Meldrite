package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.AnimalBreedingAccess;
import dev.meldrite.v1201.compat.NativeAnimalBreeding;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Animal.class)
public abstract class AnimalLoveEventsMixin implements AnimalBreedingAccess {
    @Unique private ItemStack meldrite$breedItem = ItemStack.EMPTY;
    @Unique private long meldrite$loveRevision;

    @Override public ItemStack meldrite$breedItem() { return meldrite$breedItem; }
    @Override public void meldrite$breedItem(ItemStack item) { meldrite$breedItem = item; }
    @Override public long meldrite$loveRevision() { return meldrite$loveRevision; }

    @WrapMethod(method = "setInLove", require = 1)
    private void meldrite$enterLove(Player player, Operation<Void> original) {
        NativeAnimalBreeding.enterLove((Animal) (Object) this, player, () -> original.call(player));
    }

    @ModifyConstant(method = "setInLove", constant = @Constant(intValue = 600), require = 1)
    private int meldrite$loveDuration(int ticks) {
        return NativeAnimalBreeding.loveTicks((Animal) (Object) this, ticks);
    }

    @Inject(method = "setInLove", at = @At("RETURN"), require = 1)
    private void meldrite$enteredLove(Player player, CallbackInfo ci) {
        meldrite$loveRevision++;
    }

    @Inject(method = "setInLoveTime", at = @At("RETURN"), require = 1)
    private void meldrite$loveTimeChanged(int ticks, CallbackInfo ci) {
        meldrite$loveRevision++;
        if (ticks <= 0) meldrite$breedItem = ItemStack.EMPTY;
    }

    @Inject(method = "resetLove", at = @At("RETURN"), require = 1)
    private void meldrite$loveReset(CallbackInfo ci) {
        meldrite$loveRevision++;
        meldrite$breedItem = ItemStack.EMPTY;
    }
}
