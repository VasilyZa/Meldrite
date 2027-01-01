package dev.meldrite.scheduler;

import dev.meldrite.bridge.ExecutionPort;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/** Tick clock only: no wall-clock catchup or version conditionals. Callbacks execute outside the queue lock. */
public final class TickScheduler implements AutoCloseable {
    public record Failure(int taskId,String owner,Throwable cause){}
    // Deferred entries are still pending, but not in the heap until the end of this tick.
    private static final byte NOT_QUEUED = 0, IN_HEAP = 1, DEFERRED = 2;
    private final class Entry {
        final TaskHandle handle;final long order,period;long due;
        Optional<Consumer<TaskHandle>> action;Optional<GuardedFuture<?>> future;final Optional<AsyncScheduler> async;int inFlight;boolean awaitingWorker,dispatchFailed;
        byte queueState = NOT_QUEUED;
        Entry(TaskOwner owner,long delay,long period,Consumer<TaskHandle> action,Optional<GuardedFuture<?>> future,Optional<AsyncScheduler> async){
            this.period=period;this.order=++sequence;this.due=Math.addExact(tick,delay);this.action=Optional.of(action);this.future=future;this.async=async;
            this.handle=new TaskHandle(owner,async.isEmpty(),()->remove(this));
        }
    }
    private final class GuardedFuture<T> extends CompletableFuture<T> {
        private volatile Optional<TaskHandle> handle=Optional.empty();
        void bind(TaskHandle task){handle=Optional.of(task);if(isCancelled())task.cancel();}
        @Override public boolean cancel(boolean mayInterrupt){boolean result=super.cancel(false);if(result)handle.ifPresent(TaskHandle::cancel);return result;}
        private void guard(){if(!isDone()&&execution.isPrimaryThread())throw new IllegalStateException("PRIMARY_THREAD_WAIT_REJECTED");}
        @Override public T get()throws InterruptedException,ExecutionException{guard();return super.get();}
        @Override public T get(long timeout,TimeUnit unit)throws InterruptedException,ExecutionException,TimeoutException{guard();return super.get(timeout,unit);}
        @Override public T join(){guard();return super.join();}
    }
    private final ExecutionPort execution;private final Consumer<Failure> failures;
    private final PriorityQueue<Entry> queue=new PriorityQueue<>(Comparator.comparingLong((Entry entry)->entry.due).thenComparingLong(entry->entry.order));
    private final Map<Integer,Entry> tasks=new LinkedHashMap<>();private final Map<Integer,Integer> running=new LinkedHashMap<>();
    private long tick,sequence,lastDrain=Long.MIN_VALUE;private boolean closed,draining;
    public TickScheduler(ExecutionPort execution,long initialTick,Consumer<Failure> failures){this.execution=Objects.requireNonNull(execution);this.tick=initialTick;this.failures=Objects.requireNonNull(failures);}
    public TaskHandle schedule(TaskOwner owner,long delay,long period,Runnable task){Objects.requireNonNull(task);return schedule(owner,delay,period,handle->task.run());}
    public TaskHandle schedule(TaskOwner owner,long delay,long period,Consumer<TaskHandle> task){return enqueue(owner,delay,period,Objects.requireNonNull(task),Optional.empty(),Optional.empty());}
    public TaskHandle scheduleAsync(TaskOwner owner,long delay,long period,Consumer<TaskHandle> task,AsyncScheduler async){return enqueue(owner,delay,period,Objects.requireNonNull(task),Optional.empty(),Optional.of(Objects.requireNonNull(async)));}
    private synchronized TaskHandle enqueue(TaskOwner owner,long delay,long period,Consumer<TaskHandle> task,Optional<GuardedFuture<?>> future,Optional<AsyncScheduler> async){
        Objects.requireNonNull(owner);owner.check();if(closed)throw new IllegalStateException("SCHEDULER_CLOSED");
        if(delay<0||(period!=-1&&period<1))throw new IllegalArgumentException("Invalid normalized tick schedule");
        Entry entry=new Entry(owner,delay,period,task,future,async);owner.attach(entry.handle);tasks.put(entry.handle.id(),entry);addToQueue(entry);return entry.handle;
    }
    public <T> Future<T> callSync(TaskOwner owner,Callable<T> task){
        Objects.requireNonNull(task);var future=new GuardedFuture<T>();
        TaskHandle handle=enqueue(owner,0,-1,taskHandle->{try{future.complete(task.call());}catch(Throwable failure){future.completeExceptionally(failure);throw new CompletionException(failure);}},Optional.of(future),Optional.empty());future.bind(handle);return future;
    }
    public void cancel(int id) {
        Entry entry;
        synchronized (this) { entry = tasks.get(id); }
        if (entry != null) entry.handle.cancel();
    }
    private void addToQueue(Entry entry) {
        queue.add(entry);
        entry.queueState = IN_HEAP;
    }
    private void unschedule(Entry entry) {
        if (entry.queueState == IN_HEAP) queue.remove(entry);
        entry.queueState = NOT_QUEUED;
    }
    private synchronized void remove(Entry entry){
        tasks.remove(entry.handle.id());unschedule(entry);entry.action=Optional.empty();entry.future.ifPresent(future->future.cancel(false));entry.future=Optional.empty();
    }
    public void tick(long nextTick){
        if(!execution.isPrimaryThread())throw new IllegalStateException("ASYNC_TICK_DRAIN");
        synchronized(this){if(closed)throw new IllegalStateException("SCHEDULER_CLOSED");if(draining)throw new IllegalStateException("REENTRANT_TICK_DRAIN");if(nextTick<=lastDrain||nextTick<tick)throw new IllegalArgumentException("Non-monotonic heartbeat");tick=nextTick;lastDrain=nextTick;draining=true;}
        // Reuse the registered entries on saturation. Reinserting after this
        // heartbeat avoids spinning and retains their original due order.
        List<Entry> deferred = null;
        try {
            while (true) {
                Entry entry;
                Consumer<TaskHandle> action;
                long due;
                synchronized (this) {
                    entry = queue.peek();
                    if (entry == null || entry.due > nextTick) break;
                    queue.remove();
                    entry.queueState = NOT_QUEUED;
                    if (entry.handle.cancelled() || !entry.handle.owner().active()) {
                        entry.handle.cancel();
                        continue;
                    }
                    due = entry.due;
                    action = entry.action.orElseThrow();
                    entry.inFlight++;
                    if (entry.period > 0) {
                        try {
                            entry.due = Math.addExact(nextTick, entry.period);
                            addToQueue(entry);
                        } catch (ArithmeticException failure) {
                            entry.dispatchFailed = true;
                            finish(entry, false, failure);
                            failures.accept(new Failure(entry.handle.id(), entry.handle.owner().identity(), failure));
                            continue;
                        }
                    }
                    if (entry.async.isPresent()) {
                        // Running invocations may overlap when workers are free.
                        // A waiting invocation already represents missed periods.
                        if (entry.awaitingWorker) {
                            entry.inFlight--;
                            continue;
                        }
                        entry.awaitingWorker = true;
                    }
                }
                if (entry.async.isPresent()) {
                    try {
                        if (!entry.async.get().tryExecute(entry.handle, () -> run(entry, action))) {
                            synchronized (this) {
                                entry.awaitingWorker = false;
                                entry.inFlight--;
                                unschedule(entry);
                                if (entry.handle.cancelled() || !entry.handle.owner().active()) {
                                    entry.handle.cancel();
                                } else {
                                    entry.due = due;
                                    entry.queueState = DEFERRED;
                                    if (deferred == null) deferred = new ArrayList<>();
                                    deferred.add(entry);
                                    updateState(entry.handle, running.containsKey(entry.handle.id())
                                            ? TaskHandle.State.RUNNING : TaskHandle.State.PENDING);
                                }
                            }
                        }
                    } catch (RejectedExecutionException failure) {
                        synchronized (this) {
                            entry.awaitingWorker = false;
                            entry.dispatchFailed = true;
                            unschedule(entry);
                            finish(entry, false, failure);
                        }
                        failures.accept(new Failure(entry.handle.id(), entry.handle.owner().identity(), failure));
                    }
                } else {
                    run(entry, action);
                }
            }
        } finally {
            synchronized (this) {
                if (deferred != null) {
                    for (Entry entry : deferred) {
                        if (entry.queueState == DEFERRED && !entry.handle.cancelled()) addToQueue(entry);
                    }
                }
                draining = false;
            }
        }
    }
    private void run(Entry entry,Consumer<TaskHandle> action){
        synchronized(this){entry.awaitingWorker=false;if(entry.handle.cancelled()||!entry.handle.owner().active()){finish(entry,false,null);return;}if(updateState(entry.handle,TaskHandle.State.RUNNING)==TaskHandle.State.CANCELLED){finish(entry,false,null);return;}running.merge(entry.handle.id(),1,Integer::sum);}
        Throwable failure=null;
        try{action.accept(entry.handle);}catch(Throwable caught){failure=caught instanceof CompletionException completion&&completion.getCause()!=null?completion.getCause():caught;if(failure instanceof InterruptedException)Thread.currentThread().interrupt();}
        finally{finish(entry,true,failure);}
        if(failure!=null)failures.accept(new Failure(entry.handle.id(),entry.handle.owner().identity(),failure));
    }
    private synchronized void finish(Entry entry,boolean started,Throwable failure){
        if(started){int count=running.getOrDefault(entry.handle.id(),0);if(count<=1)running.remove(entry.handle.id());else running.put(entry.handle.id(),count-1);}
        entry.inFlight--;
        if(entry.handle.cancelled()||!entry.handle.owner().active()){entry.handle.cancel();}
        else if(entry.queueState==NOT_QUEUED&&entry.inFlight==0){updateState(entry.handle,failure==null&&!entry.dispatchFailed?TaskHandle.State.COMPLETED:TaskHandle.State.FAILED);remove(entry);entry.handle.owner().detach(entry.handle);}
        else updateState(entry.handle,running.containsKey(entry.handle.id())?TaskHandle.State.RUNNING:TaskHandle.State.PENDING);
    }
    private static TaskHandle.State updateState(TaskHandle handle,TaskHandle.State next){return handle.state.updateAndGet(current->current==TaskHandle.State.CANCELLED?current:next);}
    public synchronized int pending(){return queue.size();}
    public synchronized boolean queued(int id){Entry entry=tasks.get(id);return entry!=null&&(entry.queueState!=NOT_QUEUED||entry.awaitingWorker)&&!entry.handle.cancelled();}
    public synchronized boolean running(int id){return running.containsKey(id);}
    public synchronized List<TaskHandle> tasks(){return tasks.values().stream().map(entry->entry.handle).toList();}
    @Override public void close(){
        if(!execution.isPrimaryThread())throw new IllegalStateException("ASYNC_SCHEDULER_CLOSE");List<TaskHandle> remaining;
        synchronized(this){if(closed)return;closed=true;remaining=tasks.values().stream().map(entry->entry.handle).toList();}
        for(TaskHandle task:remaining)task.cancel();
    }
}
