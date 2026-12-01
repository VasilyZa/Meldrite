package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.monster.warden.AngerManagement;
import net.minecraft.world.entity.monster.warden.Warden;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Warden.class)
public interface WardenEntityPaperAccessMixin {
    @Accessor("angerManagement") AngerManagement meldrite$angerManager();
}
