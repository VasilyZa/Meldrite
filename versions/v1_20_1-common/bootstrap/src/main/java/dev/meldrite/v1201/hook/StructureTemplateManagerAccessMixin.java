package dev.meldrite.v1201.hook;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(StructureTemplateManager.class)
public interface StructureTemplateManagerAccessMixin {
    @Accessor("structureRepository") Map<ResourceLocation, Optional<StructureTemplate>> meldrite$templates();
    @Invoker("tryLoad") Optional<StructureTemplate> meldrite$load(ResourceLocation id);
    @Invoker("readStructure") StructureTemplate meldrite$read(InputStream input) throws IOException;
}
