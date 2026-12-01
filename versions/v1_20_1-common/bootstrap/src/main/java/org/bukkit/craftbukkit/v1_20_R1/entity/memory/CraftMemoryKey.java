package org.bukkit.craftbukkit.v1_20_R1.entity.memory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey;
import org.bukkit.entity.memory.MemoryKey;
public final class CraftMemoryKey {
    private CraftMemoryKey() {}
    @SuppressWarnings("unchecked") public static <T, U> MemoryModuleType<U> fromMemoryKey(MemoryKey<T> key) { return (MemoryModuleType<U>) BuiltInRegistries.MEMORY_MODULE_TYPE.get(CraftNamespacedKey.toMinecraft(java.util.Objects.requireNonNull(key, "key").getKey())); }
    public static <T, U> MemoryKey<U> toMemoryKey(MemoryModuleType<T> type) { return MemoryKey.getByKey(CraftNamespacedKey.fromMinecraft(BuiltInRegistries.MEMORY_MODULE_TYPE.getKey(type))); }
}
