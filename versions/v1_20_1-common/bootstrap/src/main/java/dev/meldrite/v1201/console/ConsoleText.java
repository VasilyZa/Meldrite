package dev.meldrite.v1201.console;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.regex.Pattern;

/** Converts Minecraft text formatting for terminals, renders structured console log styles, and strips colors for plain output. */
public final class ConsoleText {
    private static final Pattern ANSI = Pattern.compile("\u001b(?:\\[[0-?]*[ -/]*[@-~]|\\][^\u0007\u001b]*(?:\u0007|\u001b\\\\))");
    private static final int[] COLORS = {30, 34, 32, 36, 31, 35, 33, 37, 90, 94, 92, 96, 91, 95, 93, 97};
    private static final String RESET = "\u001b[0m";

    private static final String TC_DIM = "\u001b[38;2;100;106;130m";
    private static final String TC_THREAD = "\u001b[38;2;138;145;173m";
    private static final String TC_INFO = "\u001b[38;2;56;189;248m";
    private static final String TC_WARN = "\u001b[1;38;2;251;191;36m";
    private static final String TC_ERROR = "\u001b[1;38;2;251;113;133m";
    private static final String TC_ERROR_MSG = "\u001b[38;2;253;164;175m";
    private static final String TC_SRC_MELDRITE = "\u001b[1;38;2;167;139;250m";
    private static final String TC_SRC_CORE = "\u001b[38;2;125;211;252m";
    private static final String TC_SRC_MOD = "\u001b[38;2;134;239;172m";
    private static final String TC_SRC_PLUGIN = "\u001b[38;2;94;234;212m";
    private static final String TC_STACK_NOISE = "\u001b[38;2;92;98;120m";

    private static final String A16_DIM = "\u001b[90m";
    private static final String A16_THREAD = "\u001b[90m";
    private static final String A16_INFO = "\u001b[36m";
    private static final String A16_WARN = "\u001b[1;33m";
    private static final String A16_ERROR = "\u001b[1;91m";
    private static final String A16_ERROR_MSG = "\u001b[91m";
    private static final String A16_SRC_MELDRITE = "\u001b[1;95m";
    private static final String A16_SRC_CORE = "\u001b[36m";
    private static final String A16_SRC_MOD = "\u001b[32m";
    private static final String A16_SRC_PLUGIN = "\u001b[96m";
    private static final String A16_STACK_NOISE = "\u001b[90m";

    private static final int SOURCE_MELDRITE = 0;
    private static final int SOURCE_CORE = 1;
    private static final int SOURCE_MOD = 2;
    private static final int SOURCE_PLUGIN = 3;

    private static final String[] NOISE_FRAME_PREFIXES = {
            "java.", "javax.", "jdk.", "sun.", "com.sun.",
            "io.netty.", "org.apache.logging.", "org.slf4j.",
            "com.mojang.brigadier.", "net.minecraft."
    };

    private static volatile String[] extraCoreSources = new String[0];
    private static volatile String[] extraNoiseFramePrefixes = new String[0];

    private ConsoleText() {}

    /** Registers loader-specific core logger names and stacktrace noise prefixes outside shared common sources. */
    public static synchronized void registerLoaderPrefixes(String[] coreSources, String[] noiseFramePrefixes) {
        if (coreSources != null && coreSources.length > 0) {
            extraCoreSources = mergeUnique(extraCoreSources, coreSources);
        }
        if (noiseFramePrefixes != null && noiseFramePrefixes.length > 0) {
            extraNoiseFramePrefixes = mergeUnique(extraNoiseFramePrefixes, noiseFramePrefixes);
        }
    }

    public static String format(String input, boolean ansi) {
        if (input == null) return "";
        String text = ansi ? input : ANSI.matcher(input).replaceAll("");
        var result = new StringBuilder(text.length());
        boolean styled = false;
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (current != '§' || i + 1 == text.length()) { result.append(current); continue; }
            char code = Character.toLowerCase(text.charAt(i + 1));
            if (code == 'x' && i + 13 < text.length()) {
                int rgb = 0; boolean valid = true;
                for (int digit = 0; digit < 6; digit++) {
                    int position = i + 2 + digit * 2;
                    int value = Character.digit(text.charAt(position + 1), 16);
                    if (text.charAt(position) != '§' || value < 0) { valid = false; break; }
                    rgb = rgb * 16 + value;
                }
                if (valid) {
                    if (ansi) result.append("\u001b[0;38;2;").append(rgb >> 16).append(';').append((rgb >> 8) & 255).append(';').append(rgb & 255).append('m');
                    styled |= ansi; i += 13; continue;
                }
            }
            int color = Character.digit(code, 16);
            String style = switch (code) {
                case 'k' -> ""; case 'l' -> "1"; case 'm' -> "9"; case 'n' -> "4"; case 'o' -> "3"; case 'r' -> "0";
                default -> null;
            };
            if (color >= 0 || style != null) {
                if (ansi && (color >= 0 || !style.isEmpty())) {
                    result.append("\u001b[").append(color >= 0 ? "0;" + COLORS[color] : style).append('m');
                    styled = true;
                }
                i++; continue;
            }
            result.append(current);
        }
        if (ansi && (styled || text.indexOf('\u001b') >= 0)) {
            int end = result.length();
            while (end > 0 && (result.charAt(end - 1) == '\n' || result.charAt(end - 1) == '\r')) end--;
            result.insert(end, RESET);
        }
        return result.toString();
    }

    public static boolean isAnsiEnabled(boolean hasTerminal, String ansiProperty, String colorMode, String noColorEnv) {
        String mode = normalize(colorMode);
        if (mode.equals("plain") || mode.equals("false")) return false;
        String property = normalize(ansiProperty);
        if (property.equals("false")) return false;
        if (property.equals("true") || mode.equals("truecolor") || mode.equals("ansi16")) return true;
        if (noColorEnv != null && !noColorEnv.isEmpty()) return false;
        return hasTerminal;
    }

    public static boolean detectTrueColor(String colorMode, String colorTerm, String term, String termProgram, String wtSession) {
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

    public static String shortenLoggerName(String loggerName) {
        if (loggerName == null || loggerName.isEmpty()) return "";
        int firstDot = loggerName.indexOf('.');
        if (firstDot <= 0 || firstDot == loggerName.length() - 1) return loggerName;
        String[] parts = loggerName.split("\\.", -1);
        if (parts.length < 2) return loggerName;
        boolean changed = false;
        var out = new StringBuilder(loggerName.length());
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) out.append('.');
            String part = parts[i];
            if (i < parts.length - 1 && isLowerPackageSegment(part)) {
                out.append(part.charAt(0));
                if (part.length() > 1) changed = true;
            } else {
                out.append(part);
            }
        }
        return changed ? out.toString() : loggerName;
    }

    public static String formatEvent(String time, String level, String thread, String loggerName,
                                     String message, String throwable, boolean ansi, boolean trueColor, boolean utf8) {
        return formatEvent(time, level, thread, loggerName, message, throwable, ansi, trueColor, utf8, false);
    }

    public static String formatEvent(String time, String level, String thread, String loggerName,
                                     String message, String throwable, boolean ansi, boolean trueColor, boolean utf8, boolean chat) {
        String safeTime = time == null ? "" : time;
        String rawLevel = (level == null || level.isBlank()) ? "INFO" : level.trim().toUpperCase(Locale.ROOT);
        String paddedLevel = chat && !utf8 ? rawLevel : padLevel(rawLevel);
        String safeThread = chat || thread == null ? "" : thread.trim();
        String rawSource = chat || loggerName == null ? "" : loggerName.trim();
        if (rawSource.equals("ROOT")) rawSource = "";
        boolean hasThread = !safeThread.isEmpty();
        boolean hasSource = !rawSource.isEmpty();
        String shortSource = hasSource ? shortenLoggerName(rawSource) : "";
        boolean errorLevel = isErrorLevel(rawLevel);

        String dim = trueColor ? TC_DIM : A16_DIM;
        String threadColor = trueColor ? TC_THREAD : A16_THREAD;
        String levelColor = levelColor(rawLevel, trueColor);
        boolean levelBold = isBoldLevel(rawLevel);
        int sourceKind = hasSource ? classifySource(rawSource) : SOURCE_PLUGIN;
        String sourceColor = sourceColor(sourceKind, trueColor);
        boolean sourceBold = hasSource && sourceKind == SOURCE_MELDRITE;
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
                out.append(shortSource);
                if (ansi && sourceBold) out.append(RESET);
            }
            if (ansi) out.append(dim);
            out.append(']');
        } else if (ansi) {
            out.append(dim);
        }
        out.append(sep);
        if (ansi) out.append(RESET);

        String formattedMessage = format(message == null ? "" : message, ansi);
        int msgEnd = trimTrailingNewlines(formattedMessage);
        if (ansi && errorLevel) out.append(trueColor ? TC_ERROR_MSG : A16_ERROR_MSG);
        out.append(formattedMessage, 0, msgEnd);
        if (ansi && errorLevel && !endsWithReset(formattedMessage, msgEnd)) out.append(RESET);
        out.append(System.lineSeparator());

        if (throwable != null && !throwable.isEmpty()) {
            out.append(formatThrowable(throwable, ansi, trueColor));
        }
        return out.toString();
    }

    public static String formatThrowable(String throwable, boolean ansi, boolean trueColor) {
        if (throwable == null || throwable.isEmpty()) return "";
        String cleaned = ansi ? throwable : format(throwable, false);
        int totalEnd = trimTrailingNewlines(cleaned);
        if (totalEnd == 0) return "";

        String headerColor = trueColor ? TC_ERROR : A16_ERROR;
        String noiseColor = trueColor ? TC_STACK_NOISE : A16_STACK_NOISE;
        String lineSep = System.lineSeparator();
        var out = new StringBuilder(totalEnd + 64);
        boolean nextFrameIsFirst = true;
        int start = 0;

        while (start <= totalEnd) {
            int nl = cleaned.indexOf('\n', start);
            int lineEnd = (nl < 0 || nl > totalEnd) ? totalEnd : nl;
            int contentEnd = lineEnd;
            if (contentEnd > start && cleaned.charAt(contentEnd - 1) == '\r') contentEnd--;
            String rawLine = cleaned.substring(start, contentEnd);
            String trimmed = rawLine.stripLeading();

            if (!ansi) {
                out.append(rawLine).append(lineSep);
            } else if (trimmed.startsWith("Caused by:") || trimmed.startsWith("Suppressed:")) {
                String line = format(rawLine, true);
                out.append(headerColor).append(line);
                if (!endsWithReset(line, line.length())) out.append(RESET);
                out.append(lineSep);
                nextFrameIsFirst = true;
            } else if (trimmed.startsWith("at ")) {
                boolean isFirst = nextFrameIsFirst;
                nextFrameIsFirst = false;
                boolean noise = !isFirst && isNoiseFrame(extractFrameTarget(trimmed));
                if (noise) out.append(noiseColor);
                out.append(rawLine);
                if (noise) out.append(RESET);
                out.append(lineSep);
            } else if (trimmed.startsWith("... ") && trimmed.contains(" more")) {
                out.append(noiseColor).append(rawLine).append(RESET).append(lineSep);
            } else if (!trimmed.isEmpty() && nextFrameIsFirst) {
                String line = format(rawLine, true);
                out.append(headerColor).append(line);
                if (!endsWithReset(line, line.length())) out.append(RESET);
                out.append(lineSep);
            } else {
                String line = format(rawLine, true);
                out.append(line);
                if (line.indexOf('\u001b') >= 0 && !endsWithReset(line, line.length())) out.append(RESET);
                out.append(lineSep);
            }

            if (nl < 0 || nl >= totalEnd) break;
            start = nl + 1;
        }
        return out.toString();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isLowerPackageSegment(String part) {
        if (part.isEmpty()) return false;
        char first = part.charAt(0);
        if (first < 'a' || first > 'z') return false;
        for (int i = 1; i < part.length(); i++) {
            char c = part.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '$')) return false;
        }
        return true;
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

    private static int classifySource(String loggerName) {
        if (loggerName.equals("Meldrite") || loggerName.startsWith("Meldrite.")
                || loggerName.equals("dev.meldrite") || loggerName.startsWith("dev.meldrite.")
                || loggerName.startsWith("org.bukkit.craftbukkit")) {
            return SOURCE_MELDRITE;
        }
        if (loggerName.equals("Minecraft") || loggerName.equals("STDOUT") || loggerName.equals("STDERR")
                || loggerName.equals("Log4jStatus") || loggerName.equals("mixin")
                || loggerName.startsWith("mixin.") || loggerName.startsWith("mixin/")
                || loggerName.equals("MixinExtras") || loggerName.startsWith("MixinExtras|")
                || loggerName.startsWith("MixinExtras.")
                || loggerName.equals("net.minecraft") || loggerName.startsWith("net.minecraft.")
                || loggerName.equals("com.mojang") || loggerName.startsWith("com.mojang.")
                || matchesExtraCoreSource(loggerName, extraCoreSources)) {
            return SOURCE_CORE;
        }
        if (hasLowerPackagePrefix(loggerName)) {
            return SOURCE_MOD;
        }
        return SOURCE_PLUGIN;
    }

    private static boolean hasLowerPackagePrefix(String loggerName) {
        int dot = loggerName.indexOf('.');
        if (dot <= 0) return false;
        String[] parts = loggerName.split("\\.", -1);
        for (int i = 0; i < parts.length - 1; i++) {
            if (isLowerPackageSegment(parts[i])) return true;
        }
        return false;
    }

    private static String sourceColor(int sourceKind, boolean trueColor) {
        return switch (sourceKind) {
            case SOURCE_MELDRITE -> trueColor ? TC_SRC_MELDRITE : A16_SRC_MELDRITE;
            case SOURCE_CORE -> trueColor ? TC_SRC_CORE : A16_SRC_CORE;
            case SOURCE_MOD -> trueColor ? TC_SRC_MOD : A16_SRC_MOD;
            default -> trueColor ? TC_SRC_PLUGIN : A16_SRC_PLUGIN;
        };
    }

    private static String extractFrameTarget(String trimmedAtLine) {
        int index = 2;
        while (index < trimmedAtLine.length() && Character.isWhitespace(trimmedAtLine.charAt(index))) index++;
        int limit = index;
        while (limit < trimmedAtLine.length()) {
            char c = trimmedAtLine.charAt(limit);
            if (c == '(' || Character.isWhitespace(c)) break;
            limit++;
        }
        int slash = trimmedAtLine.lastIndexOf('/', limit - 1);
        if (slash >= index) index = slash + 1;
        return trimmedAtLine.substring(index, limit);
    }

    private static boolean matchesExtraCoreSource(String loggerName, String[] entries) {
        for (String entry : entries) {
            if (entry.endsWith(".")) {
                if (loggerName.startsWith(entry)
                        || (loggerName.length() == entry.length() - 1 && entry.startsWith(loggerName))) {
                    return true;
                }
            } else if (entry.endsWith("/") || entry.endsWith("|")) {
                if (loggerName.startsWith(entry)) return true;
            } else if (loggerName.equals(entry)) {
                return true;
            }
        }
        return false;
    }

    private static String[] mergeUnique(String[] existing, String[] additions) {
        var merged = new LinkedHashSet<String>();
        Collections.addAll(merged, existing);
        for (String value : additions) {
            if (value != null && !value.isBlank()) merged.add(value);
        }
        return merged.size() == existing.length ? existing : merged.toArray(String[]::new);
    }

    private static boolean isNoiseFrame(String target) {
        for (String prefix : NOISE_FRAME_PREFIXES) {
            if (target.startsWith(prefix)) return true;
        }
        for (String prefix : extraNoiseFramePrefixes) {
            if (target.startsWith(prefix)) return true;
        }
        return false;
    }

    private static int trimTrailingNewlines(String text) {
        int end = text.length();
        while (end > 0 && (text.charAt(end - 1) == '\n' || text.charAt(end - 1) == '\r')) end--;
        return end;
    }

    private static boolean endsWithReset(String text, int end) {
        return end >= RESET.length() && text.regionMatches(end - RESET.length(), RESET, 0, RESET.length());
    }
}
