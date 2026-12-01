package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Official 1.20.1 NBT entry points used by legacy plugin reflection. */
@Mixin(CompoundTag.class)
public abstract class LegacyNbtCompoundAliasesMixin {
    public String m_() { return ((CompoundTag) (Object) this).getAsString(); }
    public byte b() { return ((CompoundTag) (Object) this).getId(); }
    public Tag d() { return ((CompoundTag) (Object) this).copy(); }
    public Set<String> e() { return ((CompoundTag) (Object) this).getAllKeys(); }
    public int f() { return ((CompoundTag) (Object) this).size(); }
    public boolean g() { return ((CompoundTag) (Object) this).isEmpty(); }
    public CompoundTag h() { return ((CompoundTag) (Object) this).copy(); }

    public UUID a(String key) { return ((CompoundTag) (Object) this).getUUID(key); }
    public boolean b(String key) { return ((CompoundTag) (Object) this).hasUUID(key); }
    public boolean b(String key, int type) { return ((CompoundTag) (Object) this).contains(key, type); }
    public Tag c(String key) { return ((CompoundTag) (Object) this).get(key); }
    public ListTag c(String key, int elementType) { return ((CompoundTag) (Object) this).getList(key, elementType); }
    public byte d(String key) { return ((CompoundTag) (Object) this).getTagType(key); }
    public boolean e(String key) { return ((CompoundTag) (Object) this).contains(key); }
    public boolean hasKey(String key) { return ((CompoundTag) (Object) this).contains(key); }
    public byte f(String key) { return ((CompoundTag) (Object) this).getByte(key); }
    public short g(String key) { return ((CompoundTag) (Object) this).getShort(key); }
    public int h(String key) { return ((CompoundTag) (Object) this).getInt(key); }
    public long i(String key) { return ((CompoundTag) (Object) this).getLong(key); }
    public float j(String key) { return ((CompoundTag) (Object) this).getFloat(key); }
    public double k(String key) { return ((CompoundTag) (Object) this).getDouble(key); }
    public String l(String key) { return ((CompoundTag) (Object) this).getString(key); }
    public byte[] m(String key) { return ((CompoundTag) (Object) this).getByteArray(key); }
    public int[] n(String key) { return ((CompoundTag) (Object) this).getIntArray(key); }
    public long[] o(String key) { return ((CompoundTag) (Object) this).getLongArray(key); }
    public CompoundTag p(String key) { return ((CompoundTag) (Object) this).getCompound(key); }
    public boolean q(String key) { return ((CompoundTag) (Object) this).getBoolean(key); }

    /**
     * Legacy optional getter used by recent Paper and plugin NBT code.  NBT
     * booleans are byte tags; a present tag of another type must use the
     * supplied fallback just like a missing tag.
     */
    public boolean getBooleanOr(String key, boolean fallback) {
        CompoundTag compound = (CompoundTag) (Object) this;
        return compound.contains(key, Tag.TAG_BYTE) ? compound.getBoolean(key) : fallback;
    }

    /** Returns the stored compound, or a fresh empty compound for non-compound values. */
    public CompoundTag getCompoundOrEmpty(String key) {
        Tag value = ((CompoundTag) (Object) this).get(key);
        return value instanceof CompoundTag compound ? compound : new CompoundTag();
    }

    /** Returns the stored list without element filtering, or a fresh empty list. */
    public ListTag getListOrEmpty(String key) {
        Tag value = ((CompoundTag) (Object) this).get(key);
        return value instanceof ListTag list ? list : new ListTag();
    }

    public void r(String key) { ((CompoundTag) (Object) this).remove(key); }

    /** Legacy Mojang signature that returns the tag removed by the native mutator. */
    public Tag remove(String key) {
        return dev.meldrite.v1201.compat.NativeNbtIo.remove((CompoundTag) (Object) this, key);
    }

    public int getIntOr(String key, int fallback) {
        return ((CompoundTag) (Object) this).contains(key) ? ((CompoundTag) (Object) this).getInt(key) : fallback;
    }
    public long getLongOr(String key, long fallback) {
        return ((CompoundTag) (Object) this).contains(key) ? ((CompoundTag) (Object) this).getLong(key) : fallback;
    }
    public void setByte(String key, byte value) { ((CompoundTag) (Object) this).putByte(key, value); }
    public void setInt(String key, int value) { ((CompoundTag) (Object) this).putInt(key, value); }

    public Tag a(String key, Tag value) { return ((CompoundTag) (Object) this).put(key, value); }
    public Tag set(String key, Tag value) { return ((CompoundTag) (Object) this).put(key, value); }
    public void a(String key, boolean value) { ((CompoundTag) (Object) this).putBoolean(key, value); }
    public void a(String key, byte value) { ((CompoundTag) (Object) this).putByte(key, value); }
    public void a(String key, short value) { ((CompoundTag) (Object) this).putShort(key, value); }
    public void a(String key, int value) { ((CompoundTag) (Object) this).putInt(key, value); }
    public void a(String key, long value) { ((CompoundTag) (Object) this).putLong(key, value); }
    public void a(String key, float value) { ((CompoundTag) (Object) this).putFloat(key, value); }
    public void a(String key, double value) { ((CompoundTag) (Object) this).putDouble(key, value); }
    public void a(String key, String value) { ((CompoundTag) (Object) this).putString(key, value); }
    public void a(String key, UUID value) { ((CompoundTag) (Object) this).putUUID(key, value); }
    public void a(String key, byte[] value) { ((CompoundTag) (Object) this).putByteArray(key, value); }
    public void a(String key, int[] value) { ((CompoundTag) (Object) this).putIntArray(key, value); }
    public void a(String key, long[] value) { ((CompoundTag) (Object) this).putLongArray(key, value); }
    public void a(String key, List<Byte> value) { ((CompoundTag) (Object) this).putByteArray(key, value); }
    public void b(String key, List<Integer> value) { ((CompoundTag) (Object) this).putIntArray(key, value); }
    public void c(String key, List<Long> value) { ((CompoundTag) (Object) this).putLongArray(key, value); }
    public CompoundTag a(CompoundTag value) { return ((CompoundTag) (Object) this).merge(value); }
}
