package dev.meldrite.v1201.hook;

import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagType;
import org.spongepowered.asm.mixin.Mixin;

/** Base NBT aliases inherited by compound/list/string values. */
@Mixin(Tag.class)
public interface LegacyNbtElementAliasesMixin {
    default int a() { return ((Tag) (Object) this).sizeInBytes(); }
    default byte b() { return ((Tag) (Object) this).getId(); }
    default TagType<?> c() { return ((Tag) (Object) this).getType(); }
    default Tag d() { return ((Tag) (Object) this).copy(); }
    default String m_() { return ((Tag) (Object) this).getAsString(); }
}
