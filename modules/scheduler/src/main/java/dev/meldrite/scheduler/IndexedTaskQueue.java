package dev.meldrite.scheduler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Objects;

/** Owner-lock-confined heap with O(log n) cancellation and no retained cancelled tasks. */
public final class IndexedTaskQueue<T extends IndexedTaskQueue.Task> {
    public interface Task {
        int heapIndex();
        void heapIndex(int index);
    }

    private final ArrayList<T> entries = new ArrayList<>();
    private final Comparator<? super T> order;

    public IndexedTaskQueue(Comparator<? super T> order) { this.order = Objects.requireNonNull(order); }
    public int size() { return entries.size(); }
    public boolean isEmpty() { return entries.isEmpty(); }
    public T peek() { return isEmpty() ? null : entries.get(0); }
    public T poll() { return isEmpty() ? null : removeAt(0); }
    public void clear() {
        for (T entry : entries) entry.heapIndex(-1);
        entries.clear();
    }

    public void add(T entry) {
        if (entry.heapIndex() != -1) throw new IllegalStateException("TASK_ALREADY_QUEUED");
        int index = entries.size();
        entries.add(entry);
        siftUp(index, entry);
    }

    public boolean remove(T entry) {
        int index = entry.heapIndex();
        if (index < 0 || index >= entries.size() || entries.get(index) != entry) return false;
        removeAt(index);
        return true;
    }

    private T removeAt(int index) {
        T removed = entries.get(index);
        int end = entries.size() - 1;
        T last = entries.remove(end);
        removed.heapIndex(-1);
        if (index != end) {
            if (index > 0 && order.compare(last, entries.get((index - 1) >>> 1)) < 0) siftUp(index, last);
            else siftDown(index, last);
        }
        return removed;
    }

    private void siftUp(int index, T entry) {
        while (index > 0) {
            int parent = (index - 1) >>> 1;
            T previous = entries.get(parent);
            if (order.compare(entry, previous) >= 0) break;
            put(index, previous);
            index = parent;
        }
        put(index, entry);
    }

    private void siftDown(int index, T entry) {
        int half = entries.size() >>> 1;
        while (index < half) {
            int child = (index << 1) + 1;
            T next = entries.get(child);
            int right = child + 1;
            if (right < entries.size() && order.compare(entries.get(right), next) < 0) next = entries.get(child = right);
            if (order.compare(entry, next) <= 0) break;
            put(index, next);
            index = child;
        }
        put(index, entry);
    }

    private void put(int index, T entry) {
        entries.set(index, entry);
        entry.heapIndex(index);
    }
}
