package dev.meldrite.v1201.hook;
import dev.meldrite.v1201.compat.NativePiglinItems;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Piglin.class)
public abstract class PiglinEntityItemsMixin implements NativePiglinItems {
    @Unique private final Set<Item> meldrite$barter = new HashSet<>();
    @Unique private final Set<Item> meldrite$interest = new HashSet<>();
    @Override public Set<Item> meldrite$barterItems() { return meldrite$barter; }
    @Override public Set<Item> meldrite$interestItems() { return meldrite$interest; }
    @WrapOperation(method = "canReplaceCurrentItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/piglin/PiglinAi;isLovedItem(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean meldrite$interestEquipment(net.minecraft.world.item.ItemStack stack, Operation<Boolean> original) { return original.call(stack) || meldrite$interest.contains(stack.getItem()) || meldrite$barter.contains(stack.getItem()); }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$write(CompoundTag nbt, CallbackInfo ci) { if (!meldrite$barter.isEmpty()) nbt.put("Bukkit.BarterList", meldrite$encode(meldrite$barter)); if (!meldrite$interest.isEmpty()) nbt.put("Bukkit.InterestList", meldrite$encode(meldrite$interest)); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$read(CompoundTag nbt, CallbackInfo ci) { meldrite$decode(nbt.getList("Bukkit.BarterList", 8), meldrite$barter); meldrite$decode(nbt.getList("Bukkit.InterestList", 8), meldrite$interest); }
    @Unique private static ListTag meldrite$encode(Set<Item> items) { var list = new ListTag(); items.forEach(item -> list.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(item).toString()))); return list; }
    @Unique private static void meldrite$decode(ListTag list, Set<Item> items) { items.clear(); list.forEach(element -> { var id = ResourceLocation.tryParse(element.getAsString()); if (id != null && BuiltInRegistries.ITEM.containsKey(id)) items.add(BuiltInRegistries.ITEM.get(id)); }); }
}
