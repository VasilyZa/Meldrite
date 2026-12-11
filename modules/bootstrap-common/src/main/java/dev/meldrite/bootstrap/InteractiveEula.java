package dev.meldrite.bootstrap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

/** Handles interactive Minecraft EULA confirmation on terminals without changing headless behavior. */
public final class InteractiveEula {
    public static final String EULA_URL = "https://aka.ms/MinecraftEULA";
    public static final String PROMPT = "> ";

    private InteractiveEula() { }

    /** Supplies one trimmed or raw console input line, returning {@code null} on EOF. */
    @FunctionalInterface
    public interface LineInput {
        String readLine(String prompt) throws CancelledException, IOException;
    }

    /** Routes prompt notices and errors to the active logger or stream while allowing prompt-aligned flushes. */
    public interface Output {
        void info(String message);

        void warn(String message);

        void error(String message, Throwable cause);

        default void flush() { }
    }

    /** Signals user cancellation (such as Ctrl+C) while awaiting EULA confirmation. */
    public static final class CancelledException extends Exception {
        public CancelledException(String message, Throwable cause) {
            super(message, cause);
        }

        public CancelledException(String message) {
            super(message);
        }
    }

    /** Accepts only {@code true}, ignoring case and surrounding whitespace. */
    public static boolean isAcceptedInput(String line) {
        return line != null && line.trim().equalsIgnoreCase("true");
    }

    /** Atomically writes a standard Minecraft {@code eula.txt} file with {@code eula=true}. */
    public static void writeAccepted(Path eulaFile) throws IOException {
        Objects.requireNonNull(eulaFile, "eulaFile");
        Path target = eulaFile.toAbsolutePath().normalize();
        Path parent = target.getParent();
        if (parent == null) {
            throw new IOException("No parent directory for " + target);
        }
        Files.createDirectories(parent);
        String content = "#By changing the setting below to TRUE you are indicating your agreement to our EULA ("
                + EULA_URL + ").\n#"
                + ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME) + "\n"
                + "eula=true\n";
        Path temporary = Files.createTempFile(parent, "eula-", ".tmp");
        try {
            Files.writeString(temporary, content, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** Prompts with the JVM display locale until the user types {@code true}, cancels, or hits EOF. */
    public static boolean prompt(Path eulaFile, LineInput input, Output output) {
        return prompt(eulaFile, input, output, Locale.getDefault(Locale.Category.DISPLAY));
    }

    /**
     * Prompts interactively for EULA acceptance and writes {@code eulaFile} upon confirmation.
     *
     * @return {@code true} only when accepted and persisted; {@code false} falls back to vanilla exit behavior.
     */
    public static boolean prompt(Path eulaFile, LineInput input, Output output, Locale locale) {
        Objects.requireNonNull(eulaFile, "eulaFile");
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(output, "output");
        boolean chinese = locale != null && "zh".equals(locale.getLanguage());
        Path fileName = eulaFile.getFileName();
        String displayName = fileName != null && !fileName.toString().isBlank() ? fileName.toString() : "eula.txt";

        output.warn(chinese
                ? "您需要同意 Minecraft EULA（" + EULA_URL + "）才能继续启动服务器。"
                : "You need to accept the Minecraft EULA (" + EULA_URL + ") to continue starting the server.");
        output.warn(chinese
                ? "输入 \"true\" 表示同意并继续启动，或按 Ctrl+C 取消："
                : "Type \"true\" to accept and continue, or press Ctrl+C to cancel:");
        output.flush();

        while (true) {
            String line;
            try {
                line = input.readLine(PROMPT);
            } catch (CancelledException cancelled) {
                output.warn(chinese
                        ? "已取消 EULA 同意，服务器将退出。"
                        : "EULA acceptance cancelled; exiting.");
                output.flush();
                return false;
            } catch (IOException failure) {
                output.error(chinese
                        ? "读取 EULA 控制台输入失败"
                        : "Failed to read EULA console input", failure);
                output.flush();
                return false;
            }
            if (line == null) {
                return false;
            }
            if (isAcceptedInput(line)) {
                try {
                    writeAccepted(eulaFile);
                } catch (IOException failure) {
                    output.error(chinese
                            ? "写入 " + displayName + " 失败，无法继续启动服务器"
                            : "Failed to write " + displayName + "; cannot continue server startup", failure);
                    output.flush();
                    return false;
                }
                output.info(chinese
                        ? "已同意 Minecraft EULA，已写入 " + displayName + "（eula=true），正在继续启动服务器..."
                        : "Minecraft EULA accepted; wrote " + displayName + " (eula=true), continuing server startup...");
                output.flush();
                return true;
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                output.warn(chinese
                        ? "请输入 \"true\" 以同意 EULA 并继续启动："
                        : "Please type \"true\" to accept the EULA and continue:");
            } else {
                output.warn(chinese
                        ? "未识别输入 \"" + trimmed + "\"。请输入 \"true\" 以同意 EULA 并继续启动："
                        : "Unrecognized input \"" + trimmed + "\". Please type \"true\" to accept the EULA and continue:");
            }
            output.flush();
        }
    }
}
