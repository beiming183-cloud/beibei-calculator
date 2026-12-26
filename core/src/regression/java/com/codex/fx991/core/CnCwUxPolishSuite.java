package com.codex.fx991.core;

import com.codex.fx991.core.cw.*;
import com.codex.fx991.core.mode.ApplicationMode;
import com.codex.fx991.core.mode.CnCwModel;

import java.util.ArrayList;
import java.util.List;

/** Regression checks for UX polish, complex routing, format toggle, live preview, history, and persistence. */
public final class CnCwUxPolishSuite {
    private int checks;
    private final List<String> failures = new ArrayList<>();

    public static void main(String[] args) {
        new CnCwUxPolishSuite().run();
    }

    private void run() {
        test("complex routing does not hijack real expressions or poison Ans", this::complexRoutingBugFix);
        test("display format Fix/Sci/Norm1 and FORMAT fractions stay faithful", this::displayFormatFix);
        test("live preview is responsive and side-effect free", this::livePreviewSafety);
        test("one-tap exact/decimal and rectangular/polar format toggle", this::oneTapFormatToggle);
        test("history survives HOME/app switches and supports overlay recall/clear", this::historyRetentionAndOverlay);
        test("state persistence codec round-trips and fails closed on corruption", this::statePersistenceCodec);
        test("direct touch menu/landing APIs and high-frequency shortcuts", this::directMenuAndShortcuts);
        test("natural expression AST emits RADICAL and NTH_ROOT nodes", this::naturalRadicalAst);
        if (!failures.isEmpty()) throw new AssertionError(String.join("\n", failures));
        System.out.println("PASS " + checks + " UX polish checks");
    }

    private void test(String name, Runnable body) {
        try {
            body.run();
        } catch (AssertionError | RuntimeException error) {
            failures.add(name + ": " + error.getMessage());
            System.out.println("FAIL " + name + ": " + error.getMessage());
        }
    }

    private void complexRoutingBugFix() {
        CnCwMachine m = calculate();
        eval(m, "2^3-3!");
        check("2".equals(m.state().result()), "2^3-3! must equal 2, got: " + m.state().result());
        check(m.state().calculationState().complexValue() == null, "real 2^3-3! must not produce complex state");

        eval(m, "10^(-2)+asin(0.5)");
        near(30.01, m.state().ans(), "10^(-2)+asin(0.5) in DEG");
        check(m.state().calculationState().complexValue() == null, "real negative exponent + asin must stay real");

        eval(m, "2^(-1)");
        check("1/2".equals(m.state().result()), "2^(-1) in MATH_MATH must preserve exact 1/2, got: " + m.state().result());

        // Real answer from complex input (i^2 = -1) must not poison subsequent real Ans usage.
        eval(m, "i^2");
        near(-1.0, m.state().ans(), "i^2 = -1");
        eval(m, "Ans+asin(0.5)");
        near(29.0, m.state().ans(), "Ans+asin(0.5) after i^2 must evaluate cleanly");

        // Genuine complex-domain expressions still evaluate via complex fallback.
        eval(m, "sqrt(-1)");
        check("i".equals(m.state().result()), "sqrt(-1) -> i, got: " + m.state().result());
        check(m.state().calculationState().complexValue() != null, "sqrt(-1) must mark complex calculation state");

        eval(m, "sqrt(2-5)");
        check(m.state().resultShown() && m.state().result().contains("i"),
                "sqrt(2-5) must produce imaginary result, got: " + m.state().result());

        eval(m, "(-1)^(1/2)");
        check("i".equals(m.state().result()), "(-1)^(1/2) -> i, got: " + m.state().result());

        eval(m, "root(4,-1)");
        check(m.state().resultShown() && m.state().result().contains("i"),
                "root(4,-1) must produce complex result, got: " + m.state().result());

        eval(m, "sqrt(-1)+log(100)");
        check("2+i".equals(m.state().result()), "sqrt(-1)+log(100) -> 2+i, got: " + m.state().result());

        eval(m, "0.000000000000001i");
        check(m.state().calculationState().complexValue() != null && m.state().result().contains("i"),
                "tiny imaginary value must remain complex, got: " + m.state().result());

        // Real math errors must remain Math ERROR, never swallowed into complex results.
        for (String errExpr : new String[]{"1/0", "tan(90)", "0^0", "ln(-1)"}) {
            eval(m, errExpr);
            check(m.state().calculationState().isError(),
                    errExpr + " must remain Math ERROR, got: " + m.state().result());
        }
    }

    private void displayFormatFix() {
        CnCwMachine m = calculate();
        m.applySettings(CnCwSettings.defaults()
                .withInputOutput(CnCwSettings.InputOutput.MATH_DECIMAL)
                .withDisplay(CnCwSettings.DisplayMode.FIX, 2));
        eval(m, "3");
        check("3.00".equals(m.state().result()), "Fix 2 must keep trailing zeros on 3, got: " + m.state().result());
        eval(m, "1/3");
        check("0.33".equals(m.state().result()), "Fix 2 on 1/3 -> 0.33, got: " + m.state().result());

        m.applySettings(CnCwSettings.defaults()
                .withInputOutput(CnCwSettings.InputOutput.MATH_DECIMAL)
                .withDisplay(CnCwSettings.DisplayMode.SCI, 3));
        eval(m, "1234");
        check("1.23E+03".equals(m.state().result()), "Sci 3 on 1234 -> 1.23E+03, got: " + m.state().result());

        m.applySettings(CnCwSettings.defaults()
                .withInputOutput(CnCwSettings.InputOutput.MATH_DECIMAL)
                .withDisplay(CnCwSettings.DisplayMode.NORM_1, 9));
        eval(m, "10^12");
        check(!m.state().result().contains(".E"),
                "Norm1 10^12 must not emit trailing decimal dot before E, got: " + m.state().result());
        check(m.state().result().contains("E+12"), "Norm1 10^12 -> 1E+12, got: " + m.state().result());

        // Digit separator and comma decimal mark.
        m.applySettings(CnCwSettings.defaults()
                .withInputOutput(CnCwSettings.InputOutput.MATH_DECIMAL)
                .withDigitSeparator(true)
                .withDecimalMark(CnCwSettings.DecimalMark.COMMA));
        eval(m, "12345.5");
        check(m.state().result().contains("12") && m.state().result().contains(",5"),
                "digit separator & comma mark preserved, got: " + m.state().result());
    }

    private void livePreviewSafety() {
        CnCwMachine m = calculate();
        m.applySettings(CnCwSettings.defaults().withInputOutput(CnCwSettings.InputOutput.MATH_DECIMAL));
        m.pasteExpression("125*8+45");
        check("1045".equals(m.state().livePreview()),
                "live preview for 125*8+45 -> 1045, got: " + m.state().livePreview());
        check(!m.state().hasAns() && m.state().historySize() == 0,
                "live preview must not mutate Ans or history");

        // Auto-closed open parens still preview.
        key(m, CnCwKey.AC);
        key(m, CnCwKey.SIN, CnCwKey.DIGIT_3, CnCwKey.DIGIT_0);
        check("0.5".equals(m.state().livePreview()),
                "live preview for unclosed sin(30 -> 0.5, got: " + m.state().livePreview());

        // Plain numeric literal should not show redundant preview.
        key(m, CnCwKey.AC);
        m.pasteExpression("12345");
        check(m.state().livePreview().isEmpty(),
                "plain numeric literal must not show live preview, got: " + m.state().livePreview());

        // Heavy/impure functions must skip live preview.
        key(m, CnCwKey.AC);
        m.pasteExpression("ran()");
        check(m.state().livePreview().isEmpty(), "ran() must skip live preview");
        key(m, CnCwKey.AC);
        m.pasteExpression("integral(x,0,1)");
        check(m.state().livePreview().isEmpty(), "integral must skip live preview");

        // After EXE, live preview clears.
        eval(m, "2+3");
        check(m.state().resultShown() && m.state().livePreview().isEmpty(),
                "live preview must clear when final result is shown");
    }

    private void oneTapFormatToggle() {
        CnCwMachine m = calculate();
        m.applySettings(CnCwSettings.defaults().withInputOutput(CnCwSettings.InputOutput.MATH_DECIMAL));

        eval(m, "1/3");
        check(m.state().result().startsWith("0.333333"), "1/3 decimal default, got: " + m.state().result());
        check(m.state().canToggleResultFormat(), "1/3 should be toggleable");
        check("分数".equals(m.state().resultFormatToggleHint()),
                "hint for decimal 1/3 should be 分数, got: " + m.state().resultFormatToggleHint());

        m.toggleResultFormat();
        check("1/3".equals(m.state().result()), "first toggle -> 1/3, got: " + m.state().result());
        check("小数".equals(m.state().resultFormatToggleHint()),
                "hint for fraction 1/3 should be 小数, got: " + m.state().resultFormatToggleHint());

        m.toggleResultFormat();
        check(m.state().result().startsWith("0.333333"), "second toggle -> decimal, got: " + m.state().result());

        // Radical exact toggle: sin(60) <-> √3/2
        eval(m, "sin(60)");
        check(m.state().canToggleResultFormat(), "sin(60) should be toggleable");
        m.toggleResultFormat();
        check("√3/2".equals(m.state().result()), "sin(60) toggle -> √3/2, got: " + m.state().result());
        m.toggleResultFormat();
        check(m.state().result().startsWith("0.866025"), "sin(60) toggle back -> decimal, got: " + m.state().result());

        // Negative fraction toggle
        eval(m, "-1/3");
        check(m.state().canToggleResultFormat(), "-1/3 should be toggleable");
        m.toggleResultFormat();
        check(m.state().result().contains("1/3"), "-1/3 toggle -> fraction, got: " + m.state().result());

        // Plain integer is not toggleable
        eval(m, "5");
        check(!m.state().canToggleResultFormat() && m.state().resultFormatToggleHint().isEmpty(),
                "integer 5 must not advertise format toggle");

        // Complex rectangular <-> polar toggle
        eval(m, "1+i");
        check(m.state().canToggleResultFormat(), "1+i should be toggleable to polar");
        check("r∠θ".equals(m.state().resultFormatToggleHint()),
                "hint for 1+i should be r∠θ, got: " + m.state().resultFormatToggleHint());
        m.toggleResultFormat();
        check(m.state().result().contains("∠"), "1+i polar toggle should contain ∠, got: " + m.state().result());
        check("a+bi".equals(m.state().resultFormatToggleHint()),
                "hint for polar should be a+bi, got: " + m.state().resultFormatToggleHint());
        m.toggleResultFormat();
        check("1+i".equals(m.state().result()), "toggle back -> 1+i, got: " + m.state().result());
    }

    private void historyRetentionAndOverlay() {
        CnCwMachine m = calculate();
        eval(m, "2+3");
        eval(m, "4*5");
        check(m.state().historySize() == 2, "expected 2 history entries");

        // Returning to HOME and re-entering Calculate must retain history!
        key(m, CnCwKey.HOME, CnCwKey.OK);
        check(m.state().historySize() == 2, "HOME round-trip must retain history, got: " + m.state().historySize());

        // Open HISTORY overlay: newest first, last item is 清空历史.
        CnCwUiState hist = m.openHistory();
        check(hist.screen() == CnCwScreen.HISTORY, "openHistory opens HISTORY screen");
        check(hist.menuItems().size() == 3, "2 entries + clear item = 3, got: " + hist.menuItems().size());
        check(hist.menuItems().get(0).label().contains("4"), "newest entry first: " + hist.menuItems().get(0).label());
        check(hist.menuItems().get(1).label().contains("2"), "older entry second: " + hist.menuItems().get(1).label());
        check("clear-history".equals(hist.menuItems().get(2).id()), "last item is clear-history");

        // Activate older entry (index 1) -> recalls into editor.
        CnCwUiState recalled = m.activateMenuItem(1);
        check(recalled.screen() == CnCwScreen.CALCULATE, "activating history item closes overlay");
        check("2+3".equals(recalled.expression()), "recalled expression is 2+3, got: " + recalled.expression());

        // Switching to Complex keeps its own isolated history.
        key(m, CnCwKey.HOME);
        int complexIndex = homeItemIndex(m, "COMPLEX");
        int calcIndex = homeItemIndex(m, "CALCULATE");
        check(complexIndex >= 0 && calcIndex >= 0, "HOME contains CALCULATE and COMPLEX");
        m.activateHomeItem(complexIndex);
        check(m.state().application() == ApplicationMode.COMPLEX, "switched to Complex");
        check(m.state().historySize() == 0, "Complex starts with empty isolated history");
        eval(m, "1+2i");
        check(m.state().historySize() == 1, "Complex recorded its own entry");

        // Switch back to Calculate -> original 2 entries still intact!
        key(m, CnCwKey.HOME);
        m.activateHomeItem(calcIndex);
        check(m.state().application() == ApplicationMode.CALCULATE, "returned to Calculate");
        check(m.state().historySize() == 2, "Calculate history survived Complex detour");

        // Clear history via overlay.
        m.openHistory();
        m.activateMenuItem(2);
        check(m.state().historySize() == 0, "clear-history empties current app history");
    }

    private void statePersistenceCodec() {
        CnCwMachine source = calculate();
        source.applySettings(CnCwSettings.defaults()
                .withInputOutput(CnCwSettings.InputOutput.MATH_DECIMAL)
                .withAngleUnit(AngleUnit.RAD)
                .withDisplay(CnCwSettings.DisplayMode.FIX, 3)
                .withDigitSeparator(true));
        // Store A = 42 via Casio assignment statement and evaluate 1/4.
        eval(source, "42->A");
        eval(source, "1/4");

        String encoded = source.exportPersistentState();
        check(encoded.startsWith("BEIBEI_STATE_V1\n"), "encoded payload header");

        CnCwMachine restored = calculate();
        boolean ok = restored.importPersistentState(encoded);
        check(ok, "importPersistentState succeeded");
        check(restored.state().settings().angleUnit() == AngleUnit.RAD, "RAD restored");
        check(restored.state().settings().displayMode() == CnCwSettings.DisplayMode.FIX
                && restored.state().settings().displayDigits() == 3, "FIX 3 restored");
        check(restored.state().settings().inputOutput() == CnCwSettings.InputOutput.MATH_DECIMAL, "MATH_DECIMAL restored");
        check(restored.state().settings().digitSeparator(), "digitSeparator restored");
        near(0.25, restored.state().ans(), "Ans restored");
        check(restored.state().historySize() == 2, "history count restored: " + restored.state().historySize());
        eval(restored, "A+1");
        near(43.0, restored.state().ans(), "variable A restored");

        // Complex Ans persistence round-trip.
        eval(source, "3+4i");
        CnCwMachine restoredComplex = calculate();
        check(restoredComplex.importPersistentState(source.exportPersistentState()), "complex payload import");
        eval(restoredComplex, "Ans+1");
        check(restoredComplex.state().calculationState().complexValue() != null
                        && restoredComplex.state().result().contains("4")
                        && restoredComplex.state().result().contains("i"),
                "complex Ans usable after restore, got: " + restoredComplex.state().result());

        // Corrupt payloads fail closed without throwing or breaking defaults.
        CnCwMachine safe = calculate();
        check(!safe.importPersistentState(null), "null payload rejected");
        check(!safe.importPersistentState("GARBAGE\nfoo=bar\n"), "bad header rejected");
        safe.importPersistentState("BEIBEI_STATE_V1\ns.angle=INVALID_UNIT\nv.A=NaN\nh=broken\n");
        check(safe.state().settings().angleUnit() == AngleUnit.DEG, "defaults intact after malformed lines");
        eval(safe, "A");
        near(0.0, safe.state().ans(), "NaN variable ignored");
    }

    private void directMenuAndShortcuts() {
        CnCwMachine m = calculate();
        // Cycle angle unit via status pill API.
        check(m.state().settings().angleUnit() == AngleUnit.DEG, "initial DEG");
        check(m.cycleAngleUnit().settings().angleUnit() == AngleUnit.RAD, "DEG -> RAD");
        check(m.cycleAngleUnit().settings().angleUnit() == AngleUnit.GRAD, "RAD -> GRAD");
        check(m.cycleAngleUnit().settings().angleUnit() == AngleUnit.DEG, "GRAD -> DEG");

        // Direct open display format settings.
        CnCwUiState fmt = m.openDisplayFormatSettings();
        check(fmt.screen() == CnCwScreen.SETTINGS_FORMAT, "openDisplayFormatSettings opens SETTINGS_FORMAT");
        key(m, CnCwKey.BACK, CnCwKey.BACK);

        // SHIFT + VAR_X inserts %.
        key(m, CnCwKey.DIGIT_5, CnCwKey.DIGIT_0, CnCwKey.SHIFT, CnCwKey.VAR_X, CnCwKey.EXE);
        near(0.5, m.state().ans(), "50% via SHIFT+VAR_X -> 0.5");

        // SHIFT + BACK undoes edit and triggerUndo toggles back (Casio undo/redo swap).
        key(m, CnCwKey.AC, CnCwKey.DIGIT_1, CnCwKey.ADD, CnCwKey.DIGIT_2);
        check(m.state().canUndo(), "canUndo true while editing");
        key(m, CnCwKey.SHIFT, CnCwKey.BACK);
        check("1+".equals(m.state().expression()), "SHIFT+BACK undid last digit, got: " + m.state().expression());
        m.triggerUndo();
        check("1+2".equals(m.state().expression()), "second undo restores 1+2, got: " + m.state().expression());
        m.triggerUndo();
        check("1+".equals(m.state().expression()), "triggerUndo undid 2 again, got: " + m.state().expression());

        // TOOLS keeps 0=undo, 1=simplify, 2=verify and appends shortcuts after index 2.
        key(m, CnCwKey.TOOLS);
        List<CnCwCommand> tools = m.state().menuItems();
        check(tools.size() >= 7, "TOOLS has appended shortcuts: " + tools.size());
        check("undo".equals(tools.get(0).id()), "TOOLS[0] = undo");
        check("simplify".equals(tools.get(1).id()), "TOOLS[1] = simplify");
        check("verify".equals(tools.get(2).id()), "TOOLS[2] = verify");
        m.scrollMenu(3);
        check(m.state().selectedIndex() == 3, "scrollMenu moved selection to 3");
        int factIndex = -1;
        for (int i = 0; i < tools.size(); i++) {
            if ("factorial".equals(tools.get(i).id())) factIndex = i;
        }
        check(factIndex >= 3, "factorial appended in TOOLS");
        m.activateMenuItem(factIndex);
        check(m.state().expression().endsWith("!"), "activating TOOLS factorial inserted !");

        // Application landing scroll & direct activation (Equation mode).
        key(m, CnCwKey.HOME);
        int eqIndex = -1;
        for (int i = 0; i < m.state().homeItems().size(); i++) {
            if ("EQUATION".equals(m.state().homeItems().get(i).id())) eqIndex = i;
        }
        check(eqIndex >= 0, "Equation exists on HOME");
        m.activateHomeItem(eqIndex);
        check(m.state().applicationLanding(), "Equation opens landing list");
        m.scrollModeLanding(1);
        check(m.state().selectedIndex() == 1, "scrollModeLanding moved selection");
        m.activateModeCommand(1);
        check(!m.state().applicationLanding(), "activateModeCommand enters workflow");
    }

    private void naturalRadicalAst() {
        CnCwMachine m = calculate();
        key(m, CnCwKey.SQRT, CnCwKey.DIGIT_2, CnCwKey.ADD, CnCwKey.DIGIT_3);
        CnCwExpressionNode root = m.state().naturalExpression();
        CnCwExpressionNode radical = findKind(root, CnCwExpressionNode.Kind.RADICAL);
        check(radical != null, "sqrt( emits RADICAL AST node");
        check(radical.children().size() == 1 && radical.containsCursor(),
                "RADICAL has 1 content child containing cursor");

        key(m, CnCwKey.AC, CnCwKey.SHIFT, CnCwKey.SQRT, CnCwKey.DIGIT_8);
        CnCwExpressionNode cubeRoot = findKind(m.state().naturalExpression(), CnCwExpressionNode.Kind.NTH_ROOT);
        check(cubeRoot != null && cubeRoot.children().size() == 2,
                "SHIFT+SQRT (³√) emits NTH_ROOT with degree and content");
        check(cubeRoot.children().get(1).containsCursor(), "cursor inside cube root content");

        key(m, CnCwKey.AC, CnCwKey.ROOT, CnCwKey.DIGIT_4, CnCwKey.COMMA, CnCwKey.DIGIT_1, CnCwKey.DIGIT_6);
        CnCwExpressionNode nth = findKind(m.state().naturalExpression(), CnCwExpressionNode.Kind.NTH_ROOT);
        check(nth != null && nth.children().size() == 2, "root(4,16 emits NTH_ROOT");
        check(nth.children().get(1).containsCursor(), "cursor inside nth-root radicand");
        key(m, CnCwKey.LEFT, CnCwKey.LEFT, CnCwKey.LEFT);
        CnCwExpressionNode nthIndex = findKind(m.state().naturalExpression(), CnCwExpressionNode.Kind.NTH_ROOT);
        check(nthIndex != null && nthIndex.children().get(0).containsCursor(),
                "cursor moves into nth-root degree slot");
    }

    private static int homeItemIndex(CnCwMachine m, String id) {
        List<CnCwCommand> items = m.state().homeItems();
        for (int i = 0; i < items.size(); i++) {
            if (id.equals(items.get(i).id())) return i;
        }
        return -1;
    }

    private static CnCwExpressionNode findKind(CnCwExpressionNode node, CnCwExpressionNode.Kind kind) {
        if (node == null) return null;
        if (node.kind() == kind) return node;
        for (CnCwExpressionNode child : node.children()) {
            CnCwExpressionNode found = findKind(child, kind);
            if (found != null) return found;
        }
        return null;
    }

    private static CnCwMachine calculate() {
        CnCwMachine m = new CnCwMachine(CnCwModel.FX_991_CN_CW);
        m.dispatch(CnCwKey.OK);
        return m;
    }

    private static void eval(CnCwMachine m, String expr) {
        m.dispatch(CnCwKey.AC);
        m.pasteExpression(expr);
        m.dispatch(CnCwKey.EXE);
    }

    private static void key(CnCwMachine m, CnCwKey... keys) {
        for (CnCwKey k : keys) m.dispatch(k);
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private void near(double expected, double actual, String message) {
        checks++;
        if (Double.isNaN(actual) || Math.abs(expected - actual) > 1e-6) {
            throw new AssertionError(message + ": expected " + expected + ", got " + actual);
        }
    }
}
