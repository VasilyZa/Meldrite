package dev.meldrite.v1201.hook;

import java.util.Map;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AttributeSupplier.class)
public interface DefaultAttributeContainerAccessor {
    @Accessor("instances") Map<Attribute, AttributeInstance> meldrite$getInstances();
}
