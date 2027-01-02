package dev.meldrite.scheduler;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
public final class AsyncScheduler implements AutoCloseable {
    public record Worker(TaskHandle task,Thread thread){}
    public record Shutdown(boolean terminated,int queued,List<Worker> running){public Shutdown{running=List.copyOf(running);}}
    public record Statistics(int threads,int poolSize,int active,int queued,int queueCapacity,long completed,long rejected){}
    private final int parallelism;
    private final int maximumThreads;
    private final int capacity;
    private final LongAdder rejected = new LongAdder();
    private final LongAdder completed = new LongAdder();
    private final ForkJoinPool executor;
    private final ConcurrentMap<Long,Worker> workers=new ConcurrentHashMap<>();private final AtomicLong sequence=new AtomicLong();private final Duration shutdownTimeout;
    private final ConcurrentMap<TaskHandle, SubmissionGroup> submissions = new ConcurrentHashMap<>();
    private final Object dispatchLock = new Object();
    // Keep cancellable plugin callbacks here. Only bounded drain callbacks are
    // submitted to the pool, so repeated cancellation cannot grow its queues.
    private final ArrayDeque<Submission> queue = new ArrayDeque<>();
    // All dispatch and shutdown state is guarded by dispatchLock.
    private int dispatchers;
    private boolean closed;
    private boolean stopping;

    public AsyncScheduler(int threads, int capacity, Duration shutdownTimeout) {
        if (threads < 1 || capacity < 1 || shutdownTimeout.isNegative()) {
            throw new IllegalArgumentException("Invalid async limits");
        }
        this.parallelism = threads;
        this.maximumThreads = Math.addExact(threads, Math.min(threads, 64));
        this.capacity = capacity;
        this.shutdownTimeout = shutdownTimeout;
        var ids = new AtomicLong();
        // CompletableFuture.join uses managed blocking on these workers. Keep
        // replacement workers bounded and let the pool report exhausted
        // compensation instead of allowing every worker to wait indefinitely.
        executor = new ForkJoinPool(threads, pool -> {
            var worker = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
            worker.setName("Meldrite async worker #" + ids.incrementAndGet());
            worker.setDaemon(true);
            worker.setContextClassLoader(AsyncScheduler.class.getClassLoader());
            return worker;
        }, null, true, threads, maximumThreads, threads, null, 30, TimeUnit.SECONDS);
    }
    public static AsyncScheduler configured(Duration timeout){var settings=WorkerSettings.system();return new AsyncScheduler(settings.asyncThreads(),settings.asyncQueueCapacity(),timeout);}
    private final class SubmissionGroup {
        private final TaskHandle handle;
        private final Runnable removal = this::cancel;
        // Accessed only inside submissions.compute operations.
        private int references;

        SubmissionGroup(TaskHandle handle) { this.handle = handle; }

        private void cancel() {
            synchronized (dispatchLock) {
                queue.removeIf(command -> command.group == this);
            }
            submissions.remove(handle, this);
        }

        private void release() {
            SubmissionGroup remaining = submissions.computeIfPresent(handle, (task, current) -> {
                if (current != this) return current;
                return --references == 0 ? null : this;
            });
            if (remaining != this) handle.removeCancellationListener(removal);
        }
    }

    private final class Submission implements Runnable {
        private final SubmissionGroup group;
        private final Runnable operation;

        Submission(SubmissionGroup group, Runnable operation) { this.group = group; this.operation = operation; }

        @Override public void run() {
            long id=sequence.incrementAndGet();
            TaskHandle handle = group.handle;
            try {
                if(handle.cancelled()||!handle.owner().active()){handle.cancel();return;}
                workers.put(id,new Worker(handle,Thread.currentThread()));
                operation.run();
            } finally { workers.remove(id); completed.increment(); group.release(); }
        }
    }
    void execute(TaskHandle handle, Runnable operation) {
        if (!tryExecute(handle, operation)) {
            rejected.increment();
            throw new RejectedExecutionException("ASYNC_QUEUE_FULL");
        }
    }

    // A full queue is temporary backpressure for already registered tick tasks.
    // The caller retains its existing schedule entry until dispatch can succeed.
    boolean tryExecute(TaskHandle handle, Runnable operation) {
        Objects.requireNonNull(handle);
        Objects.requireNonNull(operation);
        SubmissionGroup group = submissions.compute(handle, (task, current) -> {
            if (current == null) current = new SubmissionGroup(task);
            current.references++;
            return current;
        });
        try {
            handle.onCancel(group.removal);
            if (!enqueue(new Submission(group, operation))) {
                group.release();
                return false;
            }
        } catch (RejectedExecutionException failure) {
            group.release();
            rejected.increment();
            throw failure;
        } catch (RuntimeException | Error failure) {
            group.release();
            throw failure;
        }
        if (handle.cancelled()) group.cancel();
        return true;
    }
    // A closed pool must be attempted once so the registered task gets the real rejection.
    boolean canAttemptDispatch() {
        synchronized (dispatchLock) { return closed || dispatchers < parallelism || queue.size() < capacity; }
    }

    private boolean enqueue(Submission submission) {
        synchronized (dispatchLock) {
            if (closed) throw new RejectedExecutionException("ASYNC_SCHEDULER_CLOSED");
            if (dispatchers < parallelism) {
                dispatch(submission);
                return true;
            }
            if (queue.size() == capacity) return false;
            queue.addLast(submission);
            if (dispatchers < maximumThreads) {
                try {
                    dispatch(null);
                } catch (RuntimeException | Error failure) {
                    queue.removeLastOccurrence(submission);
                    throw failure;
                }
            }
            return true;
        }
    }

    private void dispatch(Submission initial) {
        dispatchers++;
        try {
            executor.execute(() -> drain(initial));
        } catch (RuntimeException | Error failure) {
            dispatchers--;
            throw failure;
        }
    }

    private void drain(Submission initial) {
        try {
            Submission submission = initial;
            if (submission == null) {
                synchronized (dispatchLock) {
                    submission = queue.pollFirst();
                }
            }
            if (submission != null) submission.run();
        } finally {
            synchronized (dispatchLock) {
                dispatchers--;
                if (!stopping && !queue.isEmpty()) dispatch(null);
                if (closed && dispatchers == 0) executor.shutdown();
            }
        }
    }

    public Statistics statistics() {
        synchronized (dispatchLock) {
            return new Statistics(maximumThreads, executor.getPoolSize(), workers.size(), queue.size(),
                    capacity, completed.sum(), rejected.sum());
        }
    }
    public List<Worker> workers(){return List.copyOf(workers.values());}
    public Shutdown shutdown(Duration timeout) throws InterruptedException {
        synchronized (dispatchLock) {
            closed = true;
            // Accepted callbacks keep dispatching from the bounded queue during
            // graceful shutdown, including after a managed wait is released.
            if (dispatchers == 0) executor.shutdown();
        }
        boolean terminated = executor.awaitTermination(timeout.toNanos(), TimeUnit.NANOSECONDS);
        synchronized (dispatchLock) {
            return new Shutdown(terminated, queue.size(), workers());
        }
    }
    @Override public void close(){
        try{
            Shutdown result=shutdown(shutdownTimeout);
            if(result.terminated())return;
            // Bukkit/Paper cancels plugin work during server shutdown.  A
            // callback that ignores cancellation must not hold the whole
            // server lifecycle open indefinitely, so interrupt only after
            // the normal cooperative grace period has elapsed.
            cancelDiscarded();
            boolean terminated=executor.awaitTermination(Math.min(2,Math.max(1,shutdownTimeout.toSeconds())),TimeUnit.SECONDS);
            if(!terminated)throw new IllegalStateException("ASYNC_SHUTDOWN_TIMEOUT: "+workers.size()+" running, "+statistics().queued()+" queued");
        }catch(InterruptedException failure){try{cancelDiscarded();}finally{Thread.currentThread().interrupt();}throw new IllegalStateException("Async shutdown interrupted",failure);}
    }
    private void cancelDiscarded() {
        List<TaskHandle> discarded;
        synchronized (dispatchLock) {
            closed = true;
            stopping = true;
            discarded = List.copyOf(submissions.keySet());
            queue.clear();
            executor.shutdownNow();
        }
        for (TaskHandle handle : discarded) handle.cancel();
    }
}
