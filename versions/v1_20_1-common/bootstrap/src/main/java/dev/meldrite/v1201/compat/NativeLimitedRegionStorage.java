package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;

/** One short publication boundary shared by generation, saving and FULL handoff. */
public final class NativeLimitedRegionStorage {
    public static final Object LOCK = new Object();
    private static final ThreadLocal<Handoff> CURRENT_HANDOFF = new ThreadLocal<>();

    private NativeLimitedRegionStorage() { }

    public static NativeLimitedRegionChunkAccess access(ProtoChunk chunk) {
        if (chunk instanceof ImposterProtoChunk) {
            throw new UnsupportedOperationException("GENERATION_ENTITY_IMPOSTER_STORAGE " + chunk.getPos());
        }
        if (!(chunk instanceof NativeLimitedRegionChunkAccess access)) {
            throw new IllegalStateException("GENERATION_ENTITY_STORAGE_MIXIN_MISSING");
        }
        return access;
    }

    public static List<CompoundTag> copy(List<CompoundTag> source) {
        List<CompoundTag> result = new ArrayList<>(source.size());
        for (CompoundTag tag : source) result.add(tag.copy());
        return result;
    }

    public static Handoff handoff(ProtoChunk chunk, ServerLevel level, LevelChunk.PostLoadProcessor original) {
        return new Handoff(chunk, level, original);
    }

    public static List<CompoundTag> handoffEntities(ProtoChunk chunk, ServerLevel level,
            Supplier<List<CompoundTag>> original) {
        Handoff current = CURRENT_HANDOFF.get();
        if (current == null || current.chunk != chunk || current.level != level) {
            throw new IllegalStateException("GENERATION_ENTITY_HANDOFF_SCOPE_MISSING");
        }
        current.requireHealthy();
        synchronized (LOCK) {
            current.requireSource();
            if (current.tagsRead || !original.get().equals(current.tags)) {
                throw current.reject("GENERATION_ENTITY_HANDOFF_NBT_CHANGED_OR_REENTRANT");
            }
            current.tagsRead = true;
            return copy(current.tags);
        }
    }

    public static Stream<Entity> prepareEntities(List<? extends Tag> tags, Level level,
            Supplier<Stream<Entity>> original) {
        Handoff current = CURRENT_HANDOFF.get();
        if (current == null) return original.get();
        if (current.level != level || !current.tagsRead || !tags.equals(current.tags)) {
            throw current.reject("GENERATION_ENTITY_HANDOFF_DECODE_SOURCE_CHANGED");
        }
        return current.prepareEntities(tags, original);
    }

    public static void requireSerializable(ChunkAccess chunk) {
        ChunkAccess candidate = chunk instanceof ImposterProtoChunk imposter ? imposter.getWrapped() : chunk;
        if (candidate instanceof LevelChunk) {
            if (!(candidate instanceof NativeLimitedRegionFullChunkAccess access)) {
                throw new IllegalStateException("GENERATION_ENTITY_FULL_STORAGE_MIXIN_MISSING");
            }
            access.meldrite$requireEntityHandoffComplete();
        } else if (candidate instanceof ProtoChunk proto) {
            synchronized (LOCK) {
                if (access(proto).meldrite$entitiesDelivered()) {
                    throw new IllegalStateException("GENERATION_ENTITY_RETIRED_PROTO_SAVE " + proto.getPos());
                }
            }
        }
    }

    public static List<CompoundTag> snapshot(Supplier<List<CompoundTag>> original) {
        synchronized (LOCK) {
            return copy(original.get());
        }
    }

    /** Kept by the native post-load processor until its entire batch has returned successfully. */
    public static final class Handoff implements LevelChunk.PostLoadProcessor {
        private enum State { NEW, PREPARING, READY, DELIVERING, RETRYABLE, DELIVERED, FAILED }

        private final ProtoChunk chunk;
        private final ServerLevel level;
        private final LevelChunk.PostLoadProcessor original;
        private volatile State state = State.NEW;
        private volatile Throwable failure;
        private ChunkStatus status;
        private List<CompoundTag> tags;
        private List<NativeLimitedRegionEntityNbt.HandoffNode> nodes;
        private LevelChunk target;
        private boolean tagsRead;
        private boolean streamIssued;
        private boolean advancing;
        private long epoch;
        private int attempted;
        private int returned;

        private Handoff(ProtoChunk chunk, ServerLevel level, LevelChunk.PostLoadProcessor original) {
            this.chunk = chunk;
            this.level = level;
            this.original = java.util.Objects.requireNonNull(original, "postLoad");
        }

        @Override public void run(LevelChunk target) {
            requireThread();
            if (target.getLevel() != level || !target.getPos().equals(chunk.getPos())
                    || (this.target != null && this.target != target)) {
                throw reject("GENERATION_ENTITY_HANDOFF_TARGET_CHANGED");
            }
            this.target = target;
            if (state == State.DELIVERED) return;
            if (state == State.FAILED) throw failed();
            if (state != State.NEW && state != State.RETRYABLE) {
                throw reject("GENERATION_ENTITY_HANDOFF_REENTRANT");
            }
            boolean firstAttempt = state == State.NEW;
            Handoff previous = CURRENT_HANDOFF.get();
            state = State.PREPARING;
            failure = null;
            tagsRead = false;
            streamIssued = false;
            epoch++;
            CURRENT_HANDOFF.set(this);
            try {
                synchronized (LOCK) {
                    if (firstAttempt) {
                        var storage = access(chunk);
                        if (storage.meldrite$entitiesDelivered()) {
                            throw reject("GENERATION_ENTITY_STORAGE_ALREADY_DELIVERED");
                        }
                        // Seal the retired source even if snapshotting or later native decoding fails.
                        // Completion is recorded separately by this processor.
                        storage.meldrite$entitiesDelivered(true);
                        status = chunk.getStatus();
                        tags = copy(chunk.getEntities());
                        requireHealthy();
                    }
                    requireSource();
                }
                // The native processor still invokes ServerLevel's original bulk admission path.
                original.run(target);
                requireHealthy();
                synchronized (LOCK) {
                    requireSource();
                }
                if (!tagsRead || (!tags.isEmpty()
                        && (!streamIssued || nodes == null || returned != nodes.size()))) {
                    throw reject("GENERATION_ENTITY_HANDOFF_INCOMPLETE_CONSUMPTION");
                }
                state = State.DELIVERED;
            } catch (RuntimeException | Error problem) {
                recordFailure(problem);
                throw problem;
            } finally {
                if (previous == null) CURRENT_HANDOFF.remove(); else CURRENT_HANDOFF.set(previous);
            }
        }

        private void requireThread() {
            if (!level.getServer().isSameThread()) {
                throw new IllegalStateException("GENERATION_ENTITY_HANDOFF_WRONG_THREAD " + chunk.getPos());
            }
        }

        private void requireHealthy() {
            requireThread();
            if (state == State.FAILED) throw failed();
        }

        private void requireSource() {
            if (tags == null || !access(chunk).meldrite$entitiesDelivered() || chunk.getStatus() != status
                    || !chunk.getEntities().equals(tags)) {
                throw reject("GENERATION_ENTITY_HANDOFF_STORAGE_CONFLICT");
            }
        }

        private Stream<Entity> prepareEntities(List<? extends Tag> source, Supplier<Stream<Entity>> decoder) {
            requireHealthy();
            if (state != State.PREPARING || streamIssued) {
                throw reject("GENERATION_ENTITY_HANDOFF_REENTRANT_DECODE");
            }
            // Claim the single decode before invoking any native codec or Mod callback.
            streamIssued = true;
            if (nodes == null) {
                nodes = NativeLimitedRegionEntityNbt.prepareHandoff(source, level, decoder);
            }
            for (var node : nodes) node.requirePending(level);
            requireHealthy();
            synchronized (LOCK) {
                requireSource();
            }
            state = State.READY;
            long streamEpoch = epoch;
            // No SIZED characteristic. Every native consumer invocation must actually be observed.
            return StreamSupport.stream(new Spliterators.AbstractSpliterator<Entity>(nodes.size(),
                    Spliterator.ORDERED | Spliterator.NONNULL) {
                @Override public Spliterator<Entity> trySplit() { return null; }

                @Override public boolean tryAdvance(Consumer<? super Entity> consumer) {
                    requireHealthy();
                    if (CURRENT_HANDOFF.get() != Handoff.this || epoch != streamEpoch
                            || (state != State.READY && state != State.DELIVERING)) {
                        throw reject("GENERATION_ENTITY_HANDOFF_STALE_STREAM");
                    }
                    if (advancing || attempted != returned) {
                        throw reject("GENERATION_ENTITY_HANDOFF_REENTRANT_CONSUMPTION");
                    }
                    if (returned == nodes.size()) return false;
                    java.util.Objects.requireNonNull(consumer, "consumer");
                    synchronized (LOCK) {
                        requireSource();
                    }
                    var node = nodes.get(returned);
                    try {
                        node.requirePending(level);
                    } catch (RuntimeException | Error problem) {
                        if (failure == null) failure = problem;
                        state = State.FAILED;
                        throw problem;
                    }
                    state = State.DELIVERING;
                    attempted++;
                    // A throwing consumer may already have modified the native manager or run Mod callbacks.
                    advancing = true;
                    try {
                        consumer.accept(node.entity());
                        requireHealthy();
                        returned++;
                    } catch (RuntimeException | Error problem) {
                        // Persist the failure even when a Mod catches the consumer exception.
                        if (failure == null) failure = problem;
                        state = State.FAILED;
                        throw problem;
                    } finally {
                        advancing = false;
                    }
                    return true;
                }
            }, false);
        }

        private void recordFailure(Throwable problem) {
            if (failure == null) failure = problem;
            // Reuse the decoded graph only when no native consumer has been attempted.
            if (state != State.FAILED && nodes != null && attempted == 0) {
                try {
                    synchronized (LOCK) {
                        requireSource();
                    }
                    for (var node : nodes) node.requirePending(level);
                    state = State.RETRYABLE;
                    return;
                } catch (RuntimeException | Error changed) {
                    if (changed != problem) problem.addSuppressed(changed);
                }
            }
            state = State.FAILED;
        }

        private IllegalStateException reject(String code) {
            IllegalStateException problem = new IllegalStateException(code + " " + chunk.getPos());
            if (state != State.DELIVERED) {
                if (failure == null) failure = problem;
                state = State.FAILED;
            }
            return problem;
        }

        private IllegalStateException failed() {
            return new IllegalStateException("GENERATION_ENTITY_HANDOFF_FAILED " + chunk.getPos()
                    + " attempted=" + attempted + " returned=" + returned
                    + " total=" + (nodes == null ? "undecoded" : nodes.size()), failure);
        }

        public void requireDelivered() {
            if (state != State.DELIVERED) {
                throw new IllegalStateException("GENERATION_ENTITY_FULL_SAVE_BEFORE_HANDOFF " + chunk.getPos()
                        + " state=" + state + " attempted=" + attempted + " returned=" + returned, failure);
            }
        }
    }
}
