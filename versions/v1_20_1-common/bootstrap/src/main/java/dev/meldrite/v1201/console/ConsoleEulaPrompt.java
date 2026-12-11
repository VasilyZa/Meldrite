package dev.meldrite.v1201.console;

import dev.meldrite.bootstrap.InteractiveEula;
import java.io.Console;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Terminal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Bridges {@link InteractiveEula} to Meldrite's JLine or plain system console before server startup. */
public final class ConsoleEulaPrompt {
    private static final Logger LOGGER = LoggerFactory.getLogger("Meldrite");

    private ConsoleEulaPrompt() { }

    /**
     * Prompts on an interactive console for EULA acceptance; returns {@code false} immediately in
     * headless/piped runs so vanilla exit handling remains intact.
     */
    public static boolean promptIfInteractive(Path eulaFile) {
        if (!ConsoleOptions.enabled()) {
            return false;
        }
        Terminal terminal = ConsoleLogging.initializeTerminal();
        InteractiveEula.LineInput lineInput;
        if (terminal != null) {
            LineReader reader = ConsoleReaderFactory.create(terminal, null, null, null);
            reader.setVariable(LineReader.HISTORY_SIZE, 0);
            reader.setVariable(LineReader.HISTORY_FILE_SIZE, 0);
            lineInput = prompt -> readJLineLine(reader, prompt);
        } else {
            Console console = System.console();
            if (console == null) {
                return false;
            }
            lineInput = prompt -> {
                ConsoleLogging.flushPending();
                return console.readLine("%s", prompt);
            };
        }
        var output = new InteractiveEula.Output() {
            @Override public void info(String message) { LOGGER.info(message); }

            @Override public void warn(String message) { LOGGER.warn(message); }

            @Override public void error(String message, Throwable cause) { LOGGER.error(message, cause); }

            @Override public void flush() { ConsoleLogging.flushPending(); }
        };
        return InteractiveEula.prompt(eulaFile, lineInput, output, Locale.getDefault(Locale.Category.DISPLAY));
    }

    private static String readJLineLine(LineReader reader, String prompt)
            throws InteractiveEula.CancelledException, IOException {
        ConsoleLogging.flushPending();
        ConsoleLogging.setReader(reader);
        try {
            return reader.readLine(prompt);
        } catch (UserInterruptException interrupted) {
            throw new InteractiveEula.CancelledException("EULA prompt interrupted", interrupted);
        } catch (EndOfFileException eof) {
            return null;
        } catch (RuntimeException failure) {
            if (failure.getCause() instanceof IOException io) {
                throw io;
            }
            throw new IOException("Unable to read interactive console input", failure);
        } finally {
            ConsoleLogging.setReader(null);
        }
    }
}
