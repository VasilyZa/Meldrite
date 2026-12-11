package dev.meldrite.v1201.console;

import java.beans.PropertyChangeListener;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.ConsoleHandler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.*;
import org.apache.logging.log4j.core.appender.*;
import org.apache.logging.log4j.core.config.*;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.status.StatusData;
import org.apache.logging.log4j.status.StatusListener;
import org.apache.logging.log4j.status.StatusLogger;
import org.bukkit.craftbukkit.util.ForwardLogHandler;
import org.jline.reader.LineReader;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.terminal.impl.AbstractWindowsTerminal;
import org.jline.terminal.impl.exec.ExecTerminalProvider;
import org.jline.terminal.spi.SystemStream;
import org.jline.terminal.spi.TerminalExt;
import org.jline.utils.Curses;
import org.jline.utils.InfoCmp.Capability;
import org.jline.utils.OSUtils;

/** Adapts the existing logging configuration and leaves file/GUI appenders in place. */
public final class ConsoleLogging {
    // Borrow the descriptor: vanilla may already have wrapped System.out in its own logger.
    private static final PrintStream OUTPUT = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
    private static final String APPENDER = "MeldriteTerminal", ASYNC = "MeldriteAsyncConsole";
    public static final String CHAT_MARKER = "MELDRITE_CHAT";
    private static final String CLEAR_SCROLLBACK = "\u001b[3J";
    private static final String CLEAR_SCREEN = "\u001b[H\u001b[2J";
    private static final ReentrantLock OUTPUT_LOCK = new ReentrantLock();
    private static final org.slf4j.Marker CHAT = org.slf4j.MarkerFactory.getMarker(CHAT_MARKER);
    private static volatile Terminal terminal;
    private static LineReader reader;
    private static LoggerContext context;
    private static Configuration configured;
    private static volatile AsyncAppender async;
    private static TerminalAppender destination;
    private static final Map<LoggerConfig, ConsoleRoute> consoleRoutes = new LinkedHashMap<>();
    private static ForwardLogHandler jul;
    private static PrintStream previousOut, previousErr;
    private static PropertyChangeListener reconfigure;
    private static StatusListener status;
    private static Thread shutdownHook;
    private ConsoleLogging() {}

    public static org.slf4j.Marker chatMarker() { return CHAT; }

    public static synchronized void install() {
        if (context != null) return;
        initializeTerminal();
        // Knot's caller loader can create a separate context from Minecraft's shared logging backend.
        context = (LoggerContext) LogManager.getContext(LogManager.class.getClassLoader(), false);
        reconfigure = event -> {
            if ("config".equals(event.getPropertyName()) && event.getNewValue() instanceof Configuration configuration)
                route(configuration);
        };
        context.addPropertyChangeListener(reconfigure);
        route(context.getConfiguration());
        status = new FileStatusListener(context);
        StatusLogger.getLogger().registerListener(status);
        if (jul == null) {
            var root = java.util.logging.Logger.getLogger("");
            for (var handler : root.getHandlers()) if (handler instanceof ConsoleHandler) root.removeHandler(handler);
            // Log4j owns the final level/filter policy; JUL must not discard FINE first.
            root.setLevel(java.util.logging.Level.ALL);
            jul = new ForwardLogHandler(); root.addHandler(jul);
        }
        previousOut = System.out; previousErr = System.err;
        System.setOut(new PrintStream(new LogOutput(false), true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(new LogOutput(true), true, StandardCharsets.UTF_8));
        if (shutdownHook == null) {
            Thread hook = new Thread(() -> {
                try {
                    close();
                } catch (Throwable ignored) { }
            }, "meldrite-console-shutdown");
            try {
                Runtime.getRuntime().addShutdownHook(hook);
                shutdownHook = hook;
            } catch (IllegalStateException ignored) { }
        }
    }

    private static synchronized void route(Configuration configuration) {
        if (configuration == configured || context == null) return;
        configured = configuration; // updateLoggers also emits a config event.
        consoleRoutes.clear();
        destination = new TerminalAppender(configuration);
        destination.start(); configuration.addAppender(destination);
        async = AsyncAppender.newBuilder().setName(ASYNC).setConfiguration(configuration)
                .setAppenderRefs(new AppenderRef[]{AppenderRef.createAppenderRef(APPENDER, null, null)})
                .setBufferSize(4096).setBlocking(false).setShutdownTimeout(2000).build();
        async.start(); configuration.addAppender(async);
        var loggers = new ArrayList<>(configuration.getLoggers().values());
        if (!loggers.contains(configuration.getRootLogger())) loggers.add(configuration.getRootLogger());
        for (var logger : loggers) {
            for (var appender : List.copyOf(logger.getAppenders().values())) {
                if (!isConsoleAppender(appender)) continue;
                var reference = logger.getAppenderRefs().stream().filter(ref -> ref.getRef().equals(appender.getName())).findFirst();
                logger.removeAppender(appender.getName());
                Filter referenceFilter = reference.map(AppenderRef::getFilter).orElse(null);
                Filter appenderFilter = appender instanceof AbstractAppender filtered ? filtered.getFilter() : null;
                Filter filter = referenceFilter == null ? appenderFilter : appenderFilter == null ? referenceFilter
                        : new ConsoleRouteFilter(referenceFilter, appenderFilter);
                var route = new ConsoleRoute(reference.map(AppenderRef::getLevel).orElse(null), filter);
                consoleRoutes.put(logger, route);
                logger.addAppender(async, route.level, route.filter);
            }
        }
        context.updateLoggers();
    }

    private static boolean isConsoleAppender(Appender appender) {
        return appender instanceof ConsoleAppender
                || appender.getClass().getName().equals("net.minecrell.terminalconsole.TerminalConsoleAppender");
    }

    public static synchronized Terminal initializeTerminal() {
        if (terminal != null || !ConsoleOptions.interactive()) return terminal;
        Thread current = Thread.currentThread();
        ClassLoader previous = current.getContextClassLoader();
        try {
            // JLine discovers providers through the context loader, which can be a separate Mod layer.
            current.setContextClassLoader(TerminalBuilder.class.getClassLoader());
            var opened = TerminalBuilder.builder().name("Meldrite").system(true)
                    .systemOutput(TerminalBuilder.SystemOutput.SysOut).dumb(false).build();
            if (opened.getType().startsWith("dumb")) opened.close();
            else terminal = opened;
        } catch (IOException | IllegalStateException unavailable) { }
        finally { current.setContextClassLoader(previous); }
        return terminal;
    }
    public static synchronized void disableTerminal() {
        OUTPUT_LOCK.lock();
        try {
            if (reader == null) closeTerminal();
        } finally {
            OUTPUT_LOCK.unlock();
        }
    }

    public static void setReader(LineReader value) {
        OUTPUT_LOCK.lock();
        try { reader = value; }
        finally { OUTPUT_LOCK.unlock(); }
    }

    static void flushPending() {
        var queue = async;
        if (queue != null) {
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(250);
            while (queue.getQueueSize() > 0 && System.nanoTime() < deadline) {
                try {
                    Thread.sleep(5);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        try {
            if (OUTPUT_LOCK.tryLock(250, TimeUnit.MILLISECONDS)) {
                OUTPUT_LOCK.unlock();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    public static boolean clearScreen() {
        if (!ConsoleOptions.enabled() || !ConsoleOptions.controlSequencesEnabled()) return false;
        try {
            if (!OUTPUT_LOCK.tryLock(250, TimeUnit.MILLISECONDS)) return false;
            try {
                var current = terminal;
                if (current != null) {
                    if (!(current instanceof TerminalExt system) || system.getSystemStream() != SystemStream.Output
                            || system.getProvider() == null
                            || !system.getProvider().isSystemStream(SystemStream.Output)
                            || (current instanceof AbstractWindowsTerminal<?> && !WindowsConsoleMode.hasVirtualTerminalOutput())) {
                        return false;
                    }
                    String type = current.getType();
                    String screen = current.getStringCapability(Capability.clear_screen);
                    if (screen == null || (type != null && type.toLowerCase(java.util.Locale.ROOT).startsWith("dumb"))) {
                        return false;
                    }
                    String clearSequence = Curses.tputs(screen);
                    String sequence = supportsScrollbackClear(type) ? clearSequence + CLEAR_SCROLLBACK : clearSequence;
                    if (reader instanceof ConsoleLineReader interactive) return interactive.clearScreenAndScrollback(sequence);
                    if (reader != null) return false;
                    var writer = current.writer();
                    writer.print(sequence);
                    writer.flush();
                    return !writer.checkError();
                }
                String sequence = plainClearSequence();
                if (sequence == null) return false;
                OUTPUT.print(sequence);
                OUTPUT.flush();
                return !OUTPUT.checkError();
            } finally {
                OUTPUT_LOCK.unlock();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        } catch (RuntimeException | IOError | LinkageError unavailable) {
            return false;
        }
    }

    private static String plainClearSequence() {
        String type = System.getProperty(TerminalBuilder.PROP_TYPE, System.getenv("TERM"));
        if (type != null && type.toLowerCase(java.util.Locale.ROOT).startsWith("dumb")) return null;
        if (OSUtils.IS_WINDOWS) {
            return WindowsConsoleMode.hasVirtualTerminalOutput() ? CLEAR_SCREEN + CLEAR_SCROLLBACK : null;
        }
        var provider = new ExecTerminalProvider();
        if (!provider.isSystemStream(SystemStream.Input) || !provider.isSystemStream(SystemStream.Output)) return null;
        if (supportsScrollbackClear(type)) return CLEAR_SCREEN + CLEAR_SCROLLBACK;
        return supportsVisibleClearOnly(type) ? CLEAR_SCREEN : null;
    }

    private static boolean supportsScrollbackClear(String type) {
        if (type == null) return false;
        // JLine's bundled terminfo only exposes the visible-screen capability. These families also implement CSI 3 J.
        String family = type.split("[-.]", 2)[0].toLowerCase(java.util.Locale.ROOT);
        return switch (family) {
            case "xterm", "linux", "tmux", "rxvt", "alacritty", "foot", "kitty", "wezterm", "windows",
                    "konsole", "vte", "gnome", "st", "putty", "ghostty", "rio", "contour",
                    "mintty", "cygwin", "msys", "mlterm" -> true;
            case "screen" -> {
                String tmux = System.getenv("TMUX");
                yield tmux != null && !tmux.isEmpty();
            }
            default -> false;
        };
    }

    private static boolean supportsVisibleClearOnly(String type) {
        if (type == null) return false;
        String family = type.split("[-.]", 2)[0].toLowerCase(java.util.Locale.ROOT);
        return switch (family) {
            case "screen", "ansi", "vt100", "vt102", "vt220" -> true;
            default -> false;
        };
    }

    // Loaded only on Windows. The provider can emulate ANSI on a legacy console, but cannot erase its scrollback.
    private static final class WindowsConsoleMode {
        static boolean hasVirtualTerminalOutput() {
            var kernel = com.sun.jna.platform.win32.Kernel32.INSTANCE;
            var inputMode = new com.sun.jna.ptr.IntByReference();
            var outputMode = new com.sun.jna.ptr.IntByReference();
            return kernel.GetConsoleMode(kernel.GetStdHandle(com.sun.jna.platform.win32.Wincon.STD_INPUT_HANDLE), inputMode)
                    && kernel.GetConsoleMode(kernel.GetStdHandle(com.sun.jna.platform.win32.Wincon.STD_OUTPUT_HANDLE), outputMode)
                    && (outputMode.getValue() & com.sun.jna.platform.win32.Wincon.ENABLE_VIRTUAL_TERMINAL_PROCESSING) != 0;
        }
    }

    private static void closeTerminal() {
        var current = terminal;
        terminal = null;
        if (current != null) try { current.close(); } catch (IOException ignored) { }
    }

    public static synchronized void close() {
        if (context == null) return;
        Thread hook = shutdownHook;
        shutdownHook = null;
        if (hook != null && Thread.currentThread() != hook) {
            try {
                Runtime.getRuntime().removeShutdownHook(hook);
            } catch (IllegalStateException ignored) { }
        }
        context.removePropertyChangeListener(reconfigure);
        setReader(null);
        System.out.close(); System.err.close();
        // Keep late shutdown output functional while flushing/stopping the async worker.
        for (var entry : consoleRoutes.entrySet()) {
            var logger = entry.getKey(); var route = entry.getValue();
            logger.removeAppender(ASYNC);
            logger.addAppender(destination, route.level, route.filter);
        }
        context.updateLoggers();
        if (async != null) async.stop(2, TimeUnit.SECONDS);
        OUTPUT_LOCK.lock();
        try { closeTerminal(); }
        finally { OUTPUT_LOCK.unlock(); }
        System.setOut(previousOut); System.setErr(previousErr);
        StatusLogger.getLogger().removeListener(status);
        status = null;
        async = null;
        destination = null;
        // JUL routing outlives stdin/TTY: plugin shutdown hooks can still log here.
        context = null;
        configured = null;
        consoleRoutes.clear();
    }

    private record ConsoleRoute(org.apache.logging.log4j.Level level, Filter filter) {}

    /** StatusLogger keeps its own console stream and otherwise bypasses the server file appenders. */
    private static final class FileStatusListener implements StatusListener {
        private final LoggerContext context;
        private final ThreadLocal<Boolean> forwarding = ThreadLocal.withInitial(() -> false);
        FileStatusListener(LoggerContext context) { this.context = context; }
        @Override public org.apache.logging.log4j.Level getStatusLevel() { return org.apache.logging.log4j.Level.WARN; }
        @Override public void log(StatusData data) {
            // Appender failures report through StatusLogger too; its original console listener handles those.
            if (forwarding.get() || !data.getLevel().isMoreSpecificThan(getStatusLevel())) return;
            forwarding.set(true);
            try {
                var root = context.getConfiguration().getRootLogger();
                var event = Log4jLogEvent.newBuilder().setLoggerName("Log4jStatus")
                        .setLoggerFqcn(StatusLogger.class.getName()).setLevel(data.getLevel())
                        .setMessage(data.getMessage()).setThrown(data.getThrowable())
                        .setTimeMillis(data.getTimestamp()).setThreadName(data.getThreadName())
                        .setSource(data.getStackTraceElement()).build();
                if (!data.getLevel().isMoreSpecificThan(root.getLevel()) || root.isFiltered(event)) return;
                for (var appender : root.getAppenders().values()) {
                    // Keep StatusLogger's existing terminal output without printing the event twice.
                    if (isConsoleAppender(appender) || APPENDER.equals(appender.getName()) || ASYNC.equals(appender.getName())) continue;
                    var reference = root.getAppenderRefs().stream().filter(ref -> ref.getRef().equals(appender.getName())).findFirst();
                    new AppenderControl(appender, reference.map(AppenderRef::getLevel).orElse(null),
                            reference.map(AppenderRef::getFilter).orElse(null)).callAppender(event);
                }
            } finally { forwarding.remove(); }
        }
        @Override public void close() { }
    }

    /** Ref ACCEPT never bypasses the separate appender-level DENY in Log4j. */
    private static final class ConsoleRouteFilter extends AbstractFilter {
        private final Filter reference, appender;
        ConsoleRouteFilter(Filter reference, Filter appender) { this.reference = reference; this.appender = appender; }
        @Override public Result filter(LogEvent event) {
            return reference.filter(event) == Result.DENY || appender.filter(event) == Result.DENY ? Result.DENY : Result.NEUTRAL;
        }
    }

    private static final class TerminalAppender extends AbstractAppender {
        private final PatternLayout timestamp;
        private final PatternLayout message;
        private final PatternLayout throwable;

        TerminalAppender(Configuration configuration) {
            super(APPENDER, null, PatternLayout.newBuilder().withConfiguration(configuration)
                    .withPattern("%msg%n%xEx").build(), true, Property.EMPTY_ARRAY);
            timestamp = PatternLayout.newBuilder().withConfiguration(configuration).withPattern("%d{HH:mm:ss}")
                    .withAlwaysWriteExceptions(false).build();
            message = PatternLayout.newBuilder().withConfiguration(configuration).withPattern("%msg")
                    .withAlwaysWriteExceptions(false).build();
            throwable = PatternLayout.newBuilder().withConfiguration(configuration).withPattern("%xEx")
                    .withAlwaysWriteExceptions(true).build();
        }
        @Override public void append(LogEvent event) {
            String time = timestamp.toSerializable(event);
            String msg = message.toSerializable(event);
            String thrown = (event.getThrown() != null || event.getThrownProxy() != null)
                    ? throwable.toSerializable(event) : null;
            boolean chat = event.getMarker() != null && event.getMarker().getName().equals(CHAT_MARKER);
            OUTPUT_LOCK.lock();
            try {
                var currentTerminal = terminal;
                String colorMode = System.getProperty("meldrite.console.color");
                boolean ansi = ConsoleText.isAnsiEnabled(
                        currentTerminal != null, System.getProperty("terminal.ansi"), colorMode, System.getenv("NO_COLOR"));
                boolean trueColor = ansi && ConsoleText.detectTrueColor(colorMode, System.getenv("COLORTERM"),
                        System.getenv("TERM"), System.getenv("TERM_PROGRAM"), System.getenv("WT_SESSION"));
                boolean utf8 = StandardCharsets.UTF_8.equals(currentTerminal != null
                        ? currentTerminal.encoding() : java.nio.charset.Charset.defaultCharset());
                String text = ConsoleText.formatEvent(time, event.getLevel().name(), event.getThreadName(),
                        event.getLoggerName(), msg, thrown, ansi, trueColor, utf8, chat);
                if (reader != null) reader.printAbove(text);
                else if (currentTerminal != null) { currentTerminal.writer().print(text); currentTerminal.flush(); }
                else OUTPUT.print(text);
            } finally {
                OUTPUT_LOCK.unlock();
            }
        }
    }

    private static final class LogOutput extends OutputStream {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final boolean error;
        LogOutput(boolean error) { this.error = error; }
        @Override public synchronized void write(int value) {
            if (value == '\n') emit(); else { bytes.write(value); if (bytes.size() >= 8192) emit(); }
        }
        @Override public synchronized void write(byte[] values, int offset, int length) {
            for (int i = offset; i < offset + length; i++) write(values[i] & 255);
        }
        private void emit() {
            if (bytes.size() == 0) return;
            String line = bytes.toString(StandardCharsets.UTF_8); bytes.reset();
            if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
            var logger = LogManager.getContext(LogManager.class.getClassLoader(), false).getLogger(error ? "STDERR" : "STDOUT");
            if (error) logger.warn(line); else logger.info(line);
        }
        @Override public synchronized void flush() { emit(); }
        @Override public synchronized void close() { emit(); }
    }
}
