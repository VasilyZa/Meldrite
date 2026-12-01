package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeMobConversionEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public abstract class MobEntityConversionEventsMixin {
    @WrapMethod(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Z)Lnet/minecraft/world/entity/Mob;", require = 1)
    private <T extends Mob> T meldrite$conversion(EntityType<T> type, boolean equipment, Operation<T> original) {
        return NativeMobConversionEvents.withConversion((Mob) (Object) this, () -> original.call(type, equipment));
    }

    @WrapOperation(method = "convertTo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/EntityType;create(Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/entity/Entity;"), require = 1)
    private Entity meldrite$createConverted(EntityType<?> type, Level world, Operation<Entity> original) {
        Entity converted = original.call(type, world);
        NativeMobConversionEvents.setConverted((Mob) (Object) this, (Mob) converted);
        return converted;
    }

    @WrapOperation(method = "convertTo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;copyAndClear()Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private ItemStack meldrite$copyEquipment(ItemStack stack, Operation<ItemStack> original) {
        // Source stacks stay intact until the conversion gate and native insertion both accept the replacement.
        return NativeMobConversionEvents.copyEquipment((Mob) (Object) this, stack);
    }

    @WrapOperation(method = "convertTo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 1)
    private boolean meldrite$addConverted(Level world, Entity converted, Operation<Boolean> original) {
        return NativeMobConversionEvents.addConverted((Mob) (Object) this, (Mob) converted,
                () -> original.call(world, converted));
    }

    @Inject(method = "convertTo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z",
            shift = At.Shift.AFTER), cancellable = true, require = 1)
    private <T extends Mob> void meldrite$conversionAdded(EntityType<T> type, boolean equipment, CallbackInfoReturnable<T> cir) {
        if (!NativeMobConversionEvents.completeInsertion((Mob) (Object) this)) {
            cir.setReturnValue(null);
        }
    }
}
