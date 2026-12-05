package dev.meldrite.v1201.console;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import org.jline.reader.impl.LineReaderImpl;
import org.jline.terminal.Terminal;
import org.jline.utils.Display;

/** Shares JLine's display lock with editing, asynchronous logs, and screen clearing. */
public final class ConsoleLineReader extends LineReaderImpl {
    private final Condition readFinished = lock.newCondition();
    private boolean clearedBetweenReads;

    ConsoleLineReader(Terminal terminal) {
        super(terminal, "Meldrite", null);
    }

    public boolean clearScreenAndScrollback(String sequence) throws InterruptedException {
        long remaining = TimeUnit.MILLISECONDS.toNanos(250);
        if (!lock.tryLock(remaining, TimeUnit.NANOSECONDS)) return false;
        try {
            // The accept-line widget can finish before readLine restores the terminal.
            while (reading && state != State.NORMAL) {
                if (remaining <= 0) return false;
                remaining = readFinished.awaitNanos(remaining);
            }
            var writer = terminal.writer();
            writer.print(sequence);
            if (reading) {
                // Display.reset() keeps its old cursor position, which no longer matches the terminal.
                var cleared = new Display(terminal, false);
                cleared.resize(size.getRows(), size.getColumns());
                cleared.setDelayLineWrap(display.delayLineWrap());
                display = cleared;
                skipRedisplay = false;
                redisplay(false);
            } else if (isSet(Option.AUTO_FRESH_LINE)) {
                clearedBetweenReads = true;
            }
            return !writer.checkError();
        } finally {
            lock.unlock();
        }
    }

    @Override protected boolean freshLine() {
        if (!clearedBetweenReads) return super.freshLine();
        clearedBetweenReads = false;
        return true;
    }

    @Override protected void cleanup() {
        try { super.cleanup(); }
        finally { readFinished.signalAll(); }
    }

    @Override protected void handleSignal(Terminal.Signal signal) {
        lock.lock();
        try {
            if (reading) super.handleSignal(signal);
        } finally {
            lock.unlock();
        }
    }
}
