package dev.meldrite.v1201.compat;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import org.bukkit.Bukkit;
import org.bukkit.Instrument;
import org.bukkit.Note;
import org.bukkit.event.block.NotePlayEvent;

/** Applies Bukkit note decisions to the native playback arguments after platform event processing. */
public final class NativeNoteBlockEvents {
    private record Target(ServerLevel world, BlockPos pos) { }
    private static final ThreadLocal<Set<Target>> ACTIVE = new ThreadLocal<>();
    private static final NoteBlockInstrument[] INSTRUMENTS = NoteBlockInstrument.values();

    private NativeNoteBlockEvents() { }

    public static boolean enabled(Level world) {
        return NativeNaturalBlockEvents.enabled(world)
                && NotePlayEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

    public static BlockState play(NativeNaturalBlockState.Watch watch, BlockState proposed) {
        if (!watch.unchanged()) return null;
        Set<Target> active = ACTIVE.get();
        if (active == null) {
            active = new HashSet<>();
            ACTIVE.set(active);
        }
        Target target = new Target(watch.world(), watch.target());
        if (!active.add(target)) return null;
        try {
            Instrument instrument = Instrument.getByType((byte) proposed.getValue(NoteBlock.INSTRUMENT).ordinal());
            if (instrument == null) throw new IllegalStateException("NOTE_INSTRUMENT_PROJECTION_MISSING");
            var event = new NotePlayEvent(watch.facade().getBlockAt(target.pos().getX(), target.pos().getY(),
                    target.pos().getZ()), instrument, new Note(proposed.getValue(NoteBlock.NOTE)));
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !watch.unchanged()) return null;
            int selected = Byte.toUnsignedInt(event.getInstrument().getType());
            if (selected >= INSTRUMENTS.length) throw new IllegalArgumentException("NOTE_INSTRUMENT_UNSUPPORTED " + selected);
            return proposed.setValue(NoteBlock.INSTRUMENT, INSTRUMENTS[selected])
                    .setValue(NoteBlock.NOTE, Byte.toUnsignedInt(event.getNote().getId()));
        } finally {
            active.remove(target);
            if (active.isEmpty()) ACTIVE.remove();
        }
    }
}
