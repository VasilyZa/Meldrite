package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeAttributeRegistration;
import java.util.Map;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(AttributeMap.class)
public abstract class AttributeContainerRegistrationMixin implements NativeAttributeRegistration {
    @Shadow @Final private Map<Attribute, AttributeInstance> attributes;
    @Shadow protected abstract void onAttributeModified(AttributeInstance instance);
    @Override public void registerAttribute(Attribute attribute) {
        attributes.computeIfAbsent(attribute, key -> {
            var instance = new AttributeInstance(key, this::onAttributeModified);
            onAttributeModified(instance); return instance;
        });
    }
}
