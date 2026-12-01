package dev.meldrite.v1201.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;

/** Real 1.20.1 NBT decoding used by newer Mojang-mapped plugin branches. */
public final class NativeNbtIo {
    private NativeNbtIo() {}

    public static CompoundTag readCompressed(Path path, NbtAccounter tracker) throws IOException {
        try (InputStream source = Files.newInputStream(path);
             DataInputStream input = new DataInputStream(new GZIPInputStream(source))) {
            return NbtIo.read(input, tracker);
        }
    }

    public static NbtAccounter unlimitedHeap() {
        return new NbtAccounter(Long.MAX_VALUE);
    }

    /** Preserves the legacy remove return value while using the native mutator. */
    public static Tag remove(CompoundTag compound, String key) {
        Tag removed = compound.get(key);
        compound.remove(key);
        return removed;
    }
}
