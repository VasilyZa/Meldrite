package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeStructureAccess;
import java.util.List;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataContainer;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataTypeRegistry;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StructureTemplate.class)
public abstract class StructureTemplatePaperMixin implements NativeStructureAccess {
    @Shadow @Final private List<StructureTemplate.Palette> palettes;
    @Shadow @Final private List<StructureTemplate.StructureEntityInfo> entityInfoList;
    public final CraftPersistentDataContainer persistentDataContainer = new CraftPersistentDataContainer(new CraftPersistentDataTypeRegistry());
    @Override public List<StructureTemplate.Palette> meldrite$palettes() { return palettes; }
    @Override public List<StructureTemplate.StructureEntityInfo> meldrite$entities() { return entityInfoList; }
    @Override public CraftPersistentDataContainer meldrite$persistentData() { return persistentDataContainer; }
    @Inject(method = "save", at = @At("RETURN"))
    private void meldrite$write(CompoundTag nbt, CallbackInfoReturnable<CompoundTag> cir) {
        if (!persistentDataContainer.isEmpty()) cir.getReturnValue().put("BukkitValues", persistentDataContainer.toTagCompound());
    }
    @Inject(method = "load", at = @At("TAIL"))
    private void meldrite$read(HolderGetter<Block> lookup, CompoundTag nbt, CallbackInfo ci) {
        persistentDataContainer.clear(); persistentDataContainer.putAll(nbt.getCompound("BukkitValues").copy());
    }
}
