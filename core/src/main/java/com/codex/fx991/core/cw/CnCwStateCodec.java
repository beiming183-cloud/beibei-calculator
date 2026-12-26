package com.codex.fx991.core.cw;

import com.codex.fx991.core.AngleUnit;
import com.codex.fx991.core.math.ComplexValue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dependency-free, versioned text codec for persisting calculator settings,
 * user variables, Ans, custom functions, and recent calculation history.
 *
 * <p>Malformed or truncated entries fail closed (ignored individually) so a
 * corrupt preference blob can never prevent the calculator from starting.</p>
 */
public final class CnCwStateCodec {
    private static final String HEADER = "BEIBEI_STATE_V1";
    private static final int MAX_PERSISTED_HISTORY = 50;

    private CnCwStateCodec() { }

    public record PersistedHistory(String source, String result, String processDisplay) { }

    public record Snapshot(
            CnCwSettings settings,
            Map<String, Double> variables,
            double ans,
            boolean hasAns,
            String ansProcessDisplay,
            ComplexValue complexAns,
            boolean hasComplexAns,
            String functionFSource,
            String functionGSource,
            List<PersistedHistory> history) { }

    public static String encode(Snapshot snapshot) {
        if (snapshot == null) return "";
        StringBuilder out = new StringBuilder(1024);
        out.append(HEADER).append('\n');
        CnCwSettings s = snapshot.settings() == null ? CnCwSettings.defaults() : snapshot.settings();
        line(out, "s.io", s.inputOutput().name());
        line(out, "s.angle", s.angleUnit().name());
        line(out, "s.display", s.displayMode().name());
        line(out, "s.digits", Integer.toString(s.displayDigits()));
        line(out, "s.eng", Boolean.toString(s.engineeringSymbols()));
        line(out, "s.frac", s.fractionMode().name());
        line(out, "s.complex", s.complexMode().name());
        line(out, "s.dec", s.decimalMark().name());
        line(out, "s.sep", Boolean.toString(s.digitSeparator()));
        line(out, "s.font", s.multiLineFont().name());

        if (snapshot.variables() != null) {
            for (Map.Entry<String, Double> entry : snapshot.variables().entrySet()) {
                Double value = entry.getValue();
                if (value != null && Double.isFinite(value) && value != 0.0) {
                    line(out, "v." + entry.getKey(), Double.toString(value));
                }
            }
        }
        line(out, "ans.has", Boolean.toString(snapshot.hasAns()));
        if (snapshot.hasAns() && Double.isFinite(snapshot.ans())) {
            line(out, "ans.val", Double.toString(snapshot.ans()));
            line(out, "ans.proc", safe(snapshot.ansProcessDisplay()));
        }
        line(out, "cans.has", Boolean.toString(snapshot.hasComplexAns()));
        if (snapshot.hasComplexAns() && snapshot.complexAns() != null
                && Double.isFinite(snapshot.complexAns().real())
                && Double.isFinite(snapshot.complexAns().imaginary())) {
            line(out, "cans.re", Double.toString(snapshot.complexAns().real()));
            line(out, "cans.im", Double.toString(snapshot.complexAns().imaginary()));
        }
        if (snapshot.functionFSource() != null && !snapshot.functionFSource().isEmpty()) {
            line(out, "fn.f", snapshot.functionFSource());
        }
        if (snapshot.functionGSource() != null && !snapshot.functionGSource().isEmpty()) {
            line(out, "fn.g", snapshot.functionGSource());
        }
        if (snapshot.history() != null && !snapshot.history().isEmpty()) {
            int start = Math.max(0, snapshot.history().size() - MAX_PERSISTED_HISTORY);
            for (int index = start; index < snapshot.history().size(); index++) {
                PersistedHistory item = snapshot.history().get(index);
                if (item == null || item.source() == null || item.source().isEmpty()) continue;
                String payload = escape(item.source()) + "|" + escape(safe(item.result()))
                        + "|" + escape(safe(item.processDisplay()));
                out.append("h=").append(payload).append('\n');
            }
        }
        return out.toString();
    }

    public static Snapshot decode(String encoded) {
        if (encoded == null || encoded.isEmpty()) return null;
        String[] lines = encoded.split("\n");
        if (lines.length == 0 || !HEADER.equals(lines[0].trim())) return null;

        CnCwSettings.InputOutput io = CnCwSettings.InputOutput.MATH_DECIMAL;
        AngleUnit angle = AngleUnit.DEG;
        CnCwSettings.DisplayMode display = CnCwSettings.DisplayMode.NORM_1;
        int digits = 9;
        boolean eng = false;
        CnCwSettings.FractionMode frac = CnCwSettings.FractionMode.IMPROPER;
        CnCwSettings.ComplexMode complexMode = CnCwSettings.ComplexMode.RECTANGULAR;
        CnCwSettings.DecimalMark dec = CnCwSettings.DecimalMark.POINT;
        boolean sep = false;
        CnCwSettings.MultiLineFont font = CnCwSettings.MultiLineFont.NORMAL;

        Map<String, Double> variables = new LinkedHashMap<>();
        double ans = 0.0;
        boolean hasAns = false;
        String ansProcess = "";
        double complexRe = 0.0;
        double complexIm = 0.0;
        boolean hasComplexAns = false;
        String fnF = "";
        String fnG = "";
        List<PersistedHistory> history = new ArrayList<>();

        for (int i = 1; i < lines.length; i++) {
            String raw = lines[i];
            int eq = raw.indexOf('=');
            if (eq <= 0) continue;
            String key = raw.substring(0, eq);
            String value = raw.substring(eq + 1);
            try {
                if (key.equals("h")) {
                    List<String> parts = splitEscaped(value, '|');
                    if (parts.size() >= 2 && !parts.get(0).isEmpty()) {
                        String proc = parts.size() >= 3 ? parts.get(2) : "";
                        history.add(new PersistedHistory(parts.get(0), parts.get(1), proc));
                    }
                    continue;
                }
                String decoded = unescape(value);
                if (key.startsWith("v.")) {
                    String name = key.substring(2);
                    double parsed = Double.parseDouble(decoded);
                    if (Double.isFinite(parsed)) variables.put(name, parsed);
                    continue;
                }
                switch (key) {
                    case "s.io" -> io = CnCwSettings.InputOutput.valueOf(decoded);
                    case "s.angle" -> angle = AngleUnit.valueOf(decoded);
                    case "s.display" -> display = CnCwSettings.DisplayMode.valueOf(decoded);
                    case "s.digits" -> digits = Integer.parseInt(decoded);
                    case "s.eng" -> eng = Boolean.parseBoolean(decoded);
                    case "s.frac" -> frac = CnCwSettings.FractionMode.valueOf(decoded);
                    case "s.complex" -> complexMode = CnCwSettings.ComplexMode.valueOf(decoded);
                    case "s.dec" -> dec = CnCwSettings.DecimalMark.valueOf(decoded);
                    case "s.sep" -> sep = Boolean.parseBoolean(decoded);
                    case "s.font" -> font = CnCwSettings.MultiLineFont.valueOf(decoded);
                    case "ans.has" -> hasAns = Boolean.parseBoolean(decoded);
                    case "ans.val" -> {
                        double parsed = Double.parseDouble(decoded);
                        if (Double.isFinite(parsed)) ans = parsed;
                    }
                    case "ans.proc" -> ansProcess = decoded;
                    case "cans.has" -> hasComplexAns = Boolean.parseBoolean(decoded);
                    case "cans.re" -> {
                        double parsed = Double.parseDouble(decoded);
                        if (Double.isFinite(parsed)) complexRe = parsed;
                    }
                    case "cans.im" -> {
                        double parsed = Double.parseDouble(decoded);
                        if (Double.isFinite(parsed)) complexIm = parsed;
                    }
                    case "fn.f" -> fnF = decoded;
                    case "fn.g" -> fnG = decoded;
                    default -> { }
                }
            } catch (RuntimeException ignored) {
                // Ignore individual malformed lines while retaining valid entries.
            }
        }

        int safeDigits = switch (display) {
            case FIX -> Math.max(0, Math.min(9, digits));
            case SCI -> Math.max(1, Math.min(10, digits));
            case NORM_1, NORM_2 -> Math.max(0, digits);
        };
        CnCwSettings settings = CnCwSettings.defaults()
                .withInputOutput(io)
                .withAngleUnit(angle)
                .withDisplay(display, safeDigits)
                .withEngineeringSymbols(eng)
                .withFractionMode(frac)
                .withComplexMode(complexMode)
                .withDecimalMark(dec)
                .withDigitSeparator(sep)
                .withMultiLineFont(font);
        ComplexValue complexAns = hasComplexAns
                ? new ComplexValue(complexRe, complexIm) : ComplexValue.ZERO;
        return new Snapshot(settings, variables, ans, hasAns, ansProcess,
                complexAns, hasComplexAns, fnF, fnG, history);
    }

    private static void line(StringBuilder out, String key, String value) {
        out.append(key).append('=').append(escape(safe(value))).append('\n');
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static String escape(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '|' -> out.append("\\p");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static String unescape(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                switch (next) {
                    case '\\' -> out.append('\\');
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 'p' -> out.append('|');
                    default -> out.append(next);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static List<String> splitEscaped(String value, char delimiter) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                switch (next) {
                    case '\\' -> current.append('\\');
                    case 'n' -> current.append('\n');
                    case 'r' -> current.append('\r');
                    case 'p' -> current.append('|');
                    default -> current.append(next);
                }
            } else if (c == delimiter) {
                parts.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        parts.add(current.toString());
        return parts;
    }
}
