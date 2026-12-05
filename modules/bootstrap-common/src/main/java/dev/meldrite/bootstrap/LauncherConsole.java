package dev.meldrite.bootstrap;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

/** Formats early launcher output and Log4j2 console patterns before the full runtime logger installs. */
public final class LauncherConsole {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final String RESET = "\u001b[0m";

    private static final String TC_DIM = "\u001b[38;2;100;106;130m";
    private static final String TC_THREAD = "\u001b[38;2;138;145;173m";
    private static final String TC_INFO = "\u001b[38;2;56;189;248m";
    private static final String TC_WARN = "\u001b[1;38;2;251;191;36m";
    private static final String TC_ERROR = "\u001b[1;38;2;251;113;133m";
    private static final String TC_ERROR_MSG = "\u001b[38;2;253;164;175m";
    private static final String TC_SRC_MELDRITE = "\u001b[1;38;2;167;139;250m";
    private static final String TC_SRC_OTHER = "\u001b[38;2;125;211;252m";

    private static final String A16_DIM = "\u001b[90m";
    private static final String A16_THREAD = "\u001b[90m";
    private static final String A16_INFO = "\u001b[36m";
    private static final String A16_WARN = "\u001b[1;33m";
    private static final String A16_ERROR = "\u001b[1;91m";
    private static final String A16_ERROR_MSG = "\u001b[91m";
    private static final String A16_SRC_MELDRITE = "\u001b[1;95m";
    private static final String A16_SRC_OTHER = "\u001b[36m";

    private static final String FABRIC_DEFAULT_LOG4J2_XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Configuration status="WARN">
                <Appenders>
                    <Console name="SysOut" target="SYSTEM_OUT">
                        <PatternLayout pattern="[%d{HH:mm:ss}] [%t/%level]: %msg{nolookups}%n" />
                    </Console>
                    <Queue name="ServerGuiConsole">
                        <PatternLayout pattern="[%d{HH:mm:ss} %level]: %msg{nolookups}%n" />
                    </Queue>
                    <RollingRandomAccessFile name="File" fileName="logs/latest.log" filePattern="logs/%d{yyyy-MM-dd}-%i.log.gz">
                        <PatternLayout pattern="[%d{HH:mm:ss}] [%t/%level]: %msg{nolookups}%n" />
                        <Policies>
                            <TimeBasedTriggeringPolicy />
                            <OnStartupTriggeringPolicy />
                        </Policies>
                    </RollingRandomAccessFile>
                </Appenders>
                <Loggers>
                    <Root level="info">
                        <filters>
                            <MarkerFilter marker="NETWORK_PACKETS" onMatch="DENY" onMismatch="NEUTRAL" />
                        </filters>
                        <AppenderRef ref="SysOut"/>
                        <AppenderRef ref="File"/>
                        <AppenderRef ref="ServerGuiConsole"/>
                    </Root>
                </Loggers>
            </Configuration>
            """;

    private LauncherConsole() { }

    public static void configureOptions(String[] arguments) {
        if (arguments == null) return;
        for (String argument : arguments) {
            if ("--nojline".equals(argument) || "-nojline".equals(argument)) {
                System.setProperty("meldrite.console.jline", "false");
            } else if ("--noconsole".equals(argument) || "-noconsole".equals(argument)) {
                System.setProperty("meldrite.console.enabled", "false");
                System.setProperty("meldrite.console.jline", "false");
            }
        }
    }

    public static boolean isInteractive() {
        return Boolean.parseBoolean(System.getProperty("meldrite.console.enabled", "true"))
                && Boolean.parseBoolean(System.getProperty("meldrite.console.jline", "true"));
    }

    public static boolean isAnsiEnabled(boolean interactive, boolean hasConsole, boolean isWindows,
                                        String ansiProperty, String colorMode, String noColorEnv,
                                        String colorTerm, String term, String termProgram, String wtSession) {
        String mode = normalize(colorMode);
        if (mode.equals("plain") || mode.equals("false")) return false;
        String property = normalize(ansiProperty);
        if (property.equals("false")) return false;
        if (property.equals("true") || mode.equals("truecolor") || mode.equals("ansi16")) return true;
        if (noColorEnv != null && !noColorEnv.isEmpty()) return false;
        if (!interactive || !hasConsole || normalize(term).startsWith("dumb")) return false;
        if (isWindows && isBlank(wtSession) && isBlank(term) && isBlank(termProgram) && isBlank(colorTerm)) {
            return false;
        }
        return true;
    }

    public static boolean detectTrueColor(String colorMode, String colorTerm, String term,
                                          String termProgram, String wtSession) {
        String mode = normalize(colorMode);
        if (mode.equals("ansi16") || mode.equals("plain") || mode.equals("false")) return false;
        if (mode.equals("truecolor")) return true;
        String ct = normalize(colorTerm);
        if (ct.contains("truecolor") || ct.contains("24bit")) return true;
        if (wtSession != null && !wtSession.isEmpty()) return true;
        String tp = normalize(termProgram);
        if (tp.equals("iterm.app") || tp.equals("wezterm") || tp.equals("vscode")
                || tp.equals("hyper") || tp.equals("alacritty") || tp.equals("ghostty")) return true;
        String t = normalize(term);
        return t.contains("direct") || t.contains("kitty") || t.contains("alacritty") || t.contains("wezterm");
    }

    public static boolean isAnsiEnabled() {
        return isAnsiEnabled(
                isInteractive(),
                System.console() != null,
                isWindows(),
                System.getProperty("terminal.ansi"),
                System.getProperty("meldrite.console.color"),
                System.getenv("NO_COLOR"),
                System.getenv("COLORTERM"),
                System.getenv("TERM"),
                System.getenv("TERM_PROGRAM"),
                System.getenv("WT_SESSION"));
    }

    public static boolean isTrueColor() {
        return isAnsiEnabled() && detectTrueColor(
                System.getProperty("meldrite.console.color"),
                System.getenv("COLORTERM"),
                System.getenv("TERM"),
                System.getenv("TERM_PROGRAM"),
                System.getenv("WT_SESSION"));
    }

    public static boolean isUtf8() {
        var console = System.console();
        Charset charset = console != null ? console.charset() : Charset.defaultCharset();
        return StandardCharsets.UTF_8.equals(charset);
    }

    public static String formatLine(String time, String level, String thread, String source,
                                    String message, boolean ansi, boolean trueColor, boolean utf8) {
        String safeTime = time == null ? "" : time;
        String rawLevel = (level == null || level.isBlank()) ? "INFO" : level.trim().toUpperCase(Locale.ROOT);
        String paddedLevel = padLevel(rawLevel);
        String safeThread = thread == null ? "" : thread.trim();
        String safeSource = source == null ? "" : source.trim();
        if (safeSource.equals("ROOT")) safeSource = "";
        boolean hasThread = !safeThread.isEmpty();
        boolean hasSource = !safeSource.isEmpty();
        boolean errorLevel = isErrorLevel(rawLevel);

        String dim = trueColor ? TC_DIM : A16_DIM;
        String threadColor = trueColor ? TC_THREAD : A16_THREAD;
        String levelColor = levelColor(rawLevel, trueColor);
        boolean levelBold = isBoldLevel(rawLevel);
        boolean meldriteSource = hasSource && isMeldriteSource(safeSource);
        String sourceColor = meldriteSource
                ? (trueColor ? TC_SRC_MELDRITE : A16_SRC_MELDRITE)
                : (trueColor ? TC_SRC_OTHER : A16_SRC_OTHER);
        String sep = utf8 ? " \u203A " : ": ";

        var out = new StringBuilder(128);
        if (!safeTime.isEmpty()) {
            if (ansi) out.append(dim);
            out.append(safeTime).append(' ');
        }
        if (ansi) out.append(levelColor);
        out.append(paddedLevel);
        if (ansi && levelBold) out.append(RESET);

        if (hasThread || hasSource) {
            out.append(' ');
            if (ansi) out.append(dim);
            out.append('[');
            if (hasThread) {
                if (ansi) out.append(threadColor);
                out.append(safeThread);
            }
            if (hasThread && hasSource) {
                if (ansi) out.append(dim);
                out.append('/');
            }
            if (hasSource) {
                if (ansi) out.append(sourceColor);
                out.append(safeSource);
                if (ansi && meldriteSource) out.append(RESET);
            }
            if (ansi) out.append(dim);
            out.append(']');
        } else if (ansi) {
            out.append(dim);
        }
        out.append(sep);
        if (ansi) out.append(RESET);

        String safeMessage = message == null ? "" : message;
        int end = safeMessage.length();
        while (end > 0 && (safeMessage.charAt(end - 1) == '\n' || safeMessage.charAt(end - 1) == '\r')) end--;
        if (ansi && errorLevel) out.append(trueColor ? TC_ERROR_MSG : A16_ERROR_MSG);
        out.append(safeMessage, 0, end);
        if (ansi && errorLevel) out.append(RESET);
        out.append(System.lineSeparator());
        return out.toString();
    }

    public static void info(String source, String message) {
        boolean ansi = isAnsiEnabled();
        boolean trueColor = ansi && isTrueColor();
        boolean utf8 = isUtf8();
        System.out.print(formatLine(LocalTime.now().format(TIME), "INFO",
                Thread.currentThread().getName(), source, message, ansi, trueColor, utf8));
    }

    public static String earlyLog4jConsolePattern(boolean ansi, boolean utf8) {
        String sep = utf8 ? " \u203A " : ": ";
        if (!ansi) {
            return "%d{HH:mm:ss} %-5level [%t/%c{1.}]" + sep + "%msg{nolookups}%n%xEx";
        }
        return "%style{%d{HH:mm:ss}}{BRIGHT_BLACK} "
                + "%highlight{%-5level}{FATAL=BOLD BRIGHT_RED, ERROR=BOLD BRIGHT_RED, WARN=BOLD YELLOW, INFO=CYAN, DEBUG=BRIGHT_BLACK, TRACE=BRIGHT_BLACK} "
                + "%style{[%t/}{BRIGHT_BLACK}%style{%c{1.}}{CYAN}%style{]" + sep + "}{BRIGHT_BLACK}"
                + "%msg{nolookups}%n%xEx";
    }

    public static String applyEarlyLog4jConsolePattern(String xml, boolean ansi, boolean utf8) throws IOException {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setExpandEntityReferences(false);
            var document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
            var consoles = document.getElementsByTagName("Console");
            String pattern = earlyLog4jConsolePattern(ansi, utf8);
            String disabled = ansi ? "false" : "true";
            for (int i = 0; i < consoles.getLength(); i++) {
                Node consoleNode = consoles.item(i);
                var children = consoleNode.getChildNodes();
                for (int j = 0; j < children.getLength(); j++) {
                    Node child = children.item(j);
                    if (child.getNodeType() == Node.ELEMENT_NODE && "PatternLayout".equals(child.getNodeName())) {
                        Element layout = (Element) child;
                        layout.setAttribute("pattern", pattern);
                        layout.setAttribute("disableAnsi", disabled);
                        layout.setAttribute("noConsoleNoAnsi", disabled);
                    }
                }
            }
            var transformerFactory = TransformerFactory.newInstance();
            transformerFactory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            var transformer = transformerFactory.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            var writer = new StringWriter();
            transformer.transform(new DOMSource(document), new StreamResult(writer));
            return writer.toString();
        } catch (Exception failure) {
            throw new IOException("Failed to prepare early Log4j2 console configuration", failure);
        }
    }

    public static Path installFabricLog4jConfig(Path directory) throws IOException {
        String existing = System.getProperty("log4j.configurationFile");
        if (existing != null && !existing.isBlank()) return null;
        String rendered = applyEarlyLog4jConsolePattern(FABRIC_DEFAULT_LOG4J2_XML, isAnsiEnabled(), isUtf8());
        Path destination = directory.toAbsolutePath().normalize().resolve("libraries/meldrite/fabric-log4j2.xml");
        if (!Files.isRegularFile(destination) || !rendered.equals(Files.readString(destination, StandardCharsets.UTF_8))) {
            Files.createDirectories(destination.getParent());
            Path temporary = Files.createTempFile(destination.getParent(), "fabric-log4j2-", ".tmp");
            try {
                Files.writeString(temporary, rendered, StandardCharsets.UTF_8);
                try {
                    Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        System.setProperty("log4j.configurationFile", destination.toUri().toString());
        return destination;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String padLevel(String level) {
        return switch (level.length()) {
            case 4 -> level + " ";
            case 3 -> level + "  ";
            case 2 -> level + "   ";
            case 1 -> level + "    ";
            default -> level;
        };
    }

    private static boolean isErrorLevel(String level) {
        return level.equals("ERROR") || level.equals("FATAL");
    }

    private static boolean isBoldLevel(String level) {
        return level.equals("WARN") || isErrorLevel(level);
    }

    private static String levelColor(String level, boolean trueColor) {
        if (isErrorLevel(level)) return trueColor ? TC_ERROR : A16_ERROR;
        if (level.equals("WARN")) return trueColor ? TC_WARN : A16_WARN;
        if (level.equals("INFO")) return trueColor ? TC_INFO : A16_INFO;
        return trueColor ? TC_DIM : A16_DIM;
    }

    private static boolean isMeldriteSource(String source) {
        return source.equals("Meldrite") || source.startsWith("Meldrite.")
                || source.equals("dev.meldrite") || source.startsWith("dev.meldrite.");
    }
}
