package com.codex.fx991smooth;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.RectF;
import android.os.Handler;
import android.view.MotionEvent;
import com.codex.fx991.core.AngleUnit;
import com.codex.fx991.core.cw.CnCwKey;
import com.codex.fx991.core.cw.CnCwCursorPath;
import com.codex.fx991.core.cw.CnCwMachine;
import com.codex.fx991.core.cw.CnCwScreen;
import com.codex.fx991.core.cw.CnCwSettings;
import com.codex.fx991.core.cw.CnCwUiState;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/** Actual View input behavior on host API substitutes; no rendering/device claims. */
public final class CalculatorViewHostSuite {
    private static int failed;

    public static void main(String[] args) throws Exception {
        run("OK is evaluated off the main thread", () -> executionIsAsync(CnCwKey.OK));
        run("ENTER is evaluated off the main thread", () -> executionIsAsync(CnCwKey.ENTER));
        run("repeated execute shares the in-flight calculation", CalculatorViewHostSuite::repeatedExecute);
        run("completed worker awaiting display is not restarted", CalculatorViewHostSuite::postedExecute);
        run("switching application cancels old calculation", CalculatorViewHostSuite::switchCancelsCalculation);
        run("error OK dismisses inline before fast editing", CalculatorViewHostSuite::errorOkStaysInline);
        run("error text is not scientific notation", CalculatorViewHostSuite::errorIsNotScientific);
        run("structured result does not draw serialized input or cursor", CalculatorViewHostSuite::structuredResultDrawing);
        run("structured result touch does not edit hidden input", CalculatorViewHostSuite::structuredResultTouch);
        run("home card tap opens selected application", CalculatorViewHostSuite::homeCardTap);
        run("result copy and return preserve workflow cells", CalculatorViewHostSuite::resultCopyAndReturn);
        run("home swipe cancel gap and focus loss do not activate", CalculatorViewHostSuite::homeCanceledTaps);
        run("all visible home slots use current viewport", CalculatorViewHostSuite::homeViewportTaps);
        run("home six-card and four-card layouts stay balanced", CalculatorViewHostSuite::homeBalancedLayout);
        run("function table navigation survives read-only result screen", CalculatorViewHostSuite::tableResultNavigation);
        run("paste invalidates a queued result", CalculatorViewHostSuite::pasteInvalidates);
        run("paste rejects an already posted old result", CalculatorViewHostSuite::postedResultInvalidates);
        run("touch cursor invalidates a queued result", CalculatorViewHostSuite::cursorInvalidates);
        run("touch selection invalidates a queued result", CalculatorViewHostSuite::selectionInvalidates);
        run("workflow cell selection invalidates a queued result", CalculatorViewHostSuite::cellInvalidates);
        run("workflow OK advances synchronously before next input", CalculatorViewHostSuite::workflowOkStaysInline);
        run("crossed display/key release stops repeat", CalculatorViewHostSuite::crossedRelease);
        run("ordinary held key repeats only until release", CalculatorViewHostSuite::ordinaryRepeat);
        run("focus loss stops repeat", CalculatorViewHostSuite::focusStopsRepeat);
        run("focus loss cancels a queued calculation", CalculatorViewHostSuite::focusCancelsEvaluation);
        run("detach stops repeat", CalculatorViewHostSuite::detachStopsRepeat);
        run("reattached view can evaluate again", CalculatorViewHostSuite::reattachEvaluates);
        run("Casio MathI/MathO default, clean LCD without floating badge, and FORMAT menu/toggle", CalculatorViewHostSuite::casioDefaultAndFormatKey);
        run("live preview draws muted result while editing", CalculatorViewHostSuite::livePreviewDrawing);
        run("status bar pills cycle angle, undo, open history, back, and format", CalculatorViewHostSuite::statusBarPillTaps);
        run("popup menu and application landing support touch scroll and tap", CalculatorViewHostSuite::popupMenuTouchAndScroll);
        run("HOME supports horizontal swipe and page badge tap", CalculatorViewHostSuite::homeHorizontalSwipeAndPageTap);
        run("persisted state round-trips across CalculatorView restarts", CalculatorViewHostSuite::persistenceRoundTripAcrossViews);
        run("top display cutout inset shifts LCD safely downward", CalculatorViewHostSuite::displayCutoutSafeInset);
        run("cursor blink pauses on focus loss and natural radicals render cleanly", CalculatorViewHostSuite::cursorBlinkAndNaturalRadicals);
        run("narrow selection tap opens clipboard menu and inequality hides raw workflow tokens", CalculatorViewHostSuite::narrowSelectionTapAndWorkflowClipboard);
        if (failed > 0) throw new AssertionError(failed + " View regressions failed");
    }

    private static CalculatorView view() {
        Handler.reset();
        android.app.AlertDialog.items = null;
        CalculatorView view = new CalculatorView(new Context());
        view.layout(0, 0, 420, 933);
        return view;
    }

    private static void ratioResult(CalculatorView view) throws Exception {
        key(view, CnCwKey.HOME);
        for(int i=0;i<9;i++)key(view,CnCwKey.RIGHT);
        key(view,CnCwKey.OK); key(view,CnCwKey.OK);
        paste(view,"101"); key(view,CnCwKey.RIGHT);
        paste(view,"202"); key(view,CnCwKey.RIGHT);
        paste(view,"303"); key(view,CnCwKey.EXE); settle(view);
        check(state(view).hasStructuredApplicationResult(),"ratio result missing");
    }

    private static void structuredResultDrawing() throws Exception {
        CalculatorView view=view();
        try {
            ratioResult(view);
            android.graphics.Canvas canvas=new android.graphics.Canvas();
            Method draw=CalculatorView.class.getDeclaredMethod("drawApplicationScreen",android.graphics.Canvas.class,RectF.class);
            draw.setAccessible(true);
            draw.invoke(view,canvas,new PhysicalKeyLayout(1).displayBounds(420,933));
            check(!String.join("",canvas.texts).contains("101"),"serialized input is drawn: "+canvas.texts);
            check(canvas.lines==0,"editor cursor line leaked into key/value result");
            check(canvas.texts.stream().anyMatch(text -> text.contains("151.5")),"result value was hidden");
        } finally {view.onDetachedFromWindow();Handler.reset();}
    }

    private static void structuredResultTouch() throws Exception {
        CalculatorView view=view();
        try {
            ratioResult(view);
            String original=state(view).expression();
            touch(view,MotionEvent.ACTION_DOWN,80,70);
            touch(view,MotionEvent.ACTION_UP,80,70);
            check(state(view).resultShown(),"tap exited result and edited invisible input");
            touch(view,MotionEvent.ACTION_DOWN,80,70); Handler.advanceBy(360);
            check(!state(view).hasSelection(),"long press selected hidden source");
            check(android.app.AlertDialog.items != null
                    && java.util.Arrays.asList(android.app.AlertDialog.items).contains("复制计算结果"),"result copy menu missing");
            check(original.equals(state(view).expression()),"result gesture changed original inputs");
        } finally {view.onDetachedFromWindow();Handler.reset();}
    }

    private static void touch(CalculatorView view,int action,float x,float y) {
        view.onTouchEvent(event(action,0,new int[]{0},new float[]{x},new float[]{y}));
    }

    private static void homeCardTap() throws Exception {
        CalculatorView view=view();
        try {
            key(view,CnCwKey.HOME);
            touch(view,MotionEvent.ACTION_DOWN,210,85);
            touch(view,MotionEvent.ACTION_UP,210,85);
            check(state(view).application()==com.codex.fx991.core.mode.ApplicationMode.STATISTICS
                    && state(view).applicationLanding(),"statistics card tap did not open statistics");
        } finally {view.onDetachedFromWindow();Handler.reset();}
    }

    private static void resultCopyAndReturn() throws Exception {
        CalculatorView view=view();
        try {
            ratioResult(view);
            touch(view,MotionEvent.ACTION_DOWN,80,70);Handler.advanceBy(360);
            var actions=java.util.Arrays.asList(android.app.AlertDialog.items);
            check(!actions.contains("复制计算过程"),"serialized workflow process is exposed");
            android.app.AlertDialog.listener.onClick(null,actions.indexOf("复制计算结果"));
            ClipboardManager clipboard=(ClipboardManager)view.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            String copied=clipboard.getPrimaryClip().getItemAt(0).coerceToText(view.getContext()).toString();
            check(copied.contains("151.5")&&!copied.contains("101")&&!copied.contains("│"),"wrong result clipboard: "+copied);
            touch(view,MotionEvent.ACTION_UP,80,70);
            key(view,CnCwKey.BACK);
            check(!state(view).resultShown()&&state(view).hasWorkflowInput(),"BACK did not restore form");
            check(state(view).workflowInput().cells().containsAll(java.util.List.of("101","202","303")),"form cells lost");
        } finally {view.onDetachedFromWindow();Handler.reset();}
    }

    private static void tableResultNavigation() throws Exception {
        CalculatorView view=view();
        try {
            key(view,CnCwKey.HOME);key(view,CnCwKey.RIGHT);key(view,CnCwKey.RIGHT);
            key(view,CnCwKey.OK);key(view,CnCwKey.DOWN);key(view,CnCwKey.OK);
            paste(view,"x");key(view,CnCwKey.OK);
            paste(view,"0");key(view,CnCwKey.OK);
            paste(view,"20");key(view,CnCwKey.OK);paste(view,"1");
            key(view,CnCwKey.EXE);settle(view);
            check(state(view).hasStructuredApplicationResult(),"table result missing");
            key(view,CnCwKey.DOWN);check((int)field(view,"tableFirstRow")==1,"table down");
            key(view,CnCwKey.PAGE_DOWN);check((int)field(view,"tableFirstRow")==5,"table page down");
            key(view,CnCwKey.PAGE_UP);check((int)field(view,"tableFirstRow")==1,"table page up");
            touch(view,MotionEvent.ACTION_DOWN,80,70);touch(view,MotionEvent.ACTION_UP,80,70);
            check(state(view).resultShown(),"table tap activated hidden editor");
        } finally {view.onDetachedFromWindow();Handler.reset();}
    }

    private static void homeCanceledTaps() throws Exception {
        CalculatorView view=view();
        try {
            for(int kind=0;kind<4;kind++) {
                key(view,CnCwKey.HOME);
                touch(view,MotionEvent.ACTION_DOWN,210,85);
                check(state(view).screen()==com.codex.fx991.core.cw.CnCwScreen.HOME,"card opened before release");
                if(kind==0) {touch(view,MotionEvent.ACTION_MOVE,240,85);touch(view,MotionEvent.ACTION_MOVE,210,85);}
                if(kind==1)touch(view,MotionEvent.ACTION_CANCEL,210,85);
                if(kind==2)view.onWindowFocusChanged(false);
                touch(view,MotionEvent.ACTION_UP,kind==3?10:210,85);
                check(state(view).screen()==com.codex.fx991.core.cw.CnCwScreen.HOME,"canceled card activated: "+kind);
            }
        } finally {view.onDetachedFromWindow();Handler.reset();}
    }

    private static void homeViewportTaps() throws Exception {
        CalculatorView view=view();
        try {
            RectF lcd=new PhysicalKeyLayout(1).displayBounds(420,933);
            Method bounds=CalculatorView.class.getDeclaredMethod("homeCardBounds",RectF.class,int.class,RectF.class);
            bounds.setAccessible(true);
            for(int page=0;page<2;page++)for(int slot=0;slot<6;slot++) {
                key(view,CnCwKey.HOME);
                if(page==1)key(view,CnCwKey.PAGE_DOWN);
                if(slot>=state(view).homeVisibleItems().size())continue;
                String expected=state(view).homeVisibleItems().get(slot).id();
                RectF card=new RectF();bounds.invoke(view,lcd,slot,card);
                touch(view,MotionEvent.ACTION_DOWN,card.centerX(),card.centerY());
                touch(view,MotionEvent.ACTION_UP,card.centerX(),card.centerY());
                check(state(view).application()!=null&&state(view).application().name().equals(expected),"wrong home item "+expected);
            }
        } finally {view.onDetachedFromWindow();Handler.reset();}
    }

    private static void homeBalancedLayout() throws Exception {
        CalculatorView view = view();
        try {
            RectF lcd = new PhysicalKeyLayout(1).displayBounds(420,933);
            Method bounds = CalculatorView.class.getDeclaredMethod("homeCardBounds",RectF.class,int.class,RectF.class);
            Method draw = CalculatorView.class.getDeclaredMethod("drawHomeScreen",android.graphics.Canvas.class,RectF.class);
            bounds.setAccessible(true); draw.setAccessible(true);
            key(view,CnCwKey.HOME);
            for(int page=0;page<2;page++) {
                int columns=page==0?3:2;
                check(state(view).homeVisibleItems().size()==columns*2,"unexpected home count");
                RectF first=new RectF(),last=new RectF(),below=new RectF();
                bounds.invoke(view,lcd,0,first);bounds.invoke(view,lcd,columns-1,last);
                bounds.invoke(view,lcd,columns,below);
                check(Math.abs(first.left-lcd.left-(lcd.right-last.right))<.01f,"unequal outer margins");
                check(first.right<last.left && first.bottom<below.top,"cards overlap");
                check(Math.abs(first.left-below.left)<.01f,"rows misaligned");
                android.graphics.Canvas canvas=new android.graphics.Canvas();draw.invoke(view,canvas,lcd);
                check(canvas.texts.contains("应用")&&canvas.texts.contains((page+1)+" / 2"),"page header missing");
                check(!canvas.texts.contains("x =")&&!canvas.texts.contains("x <"),"old bold placeholder icons remain");
                if(page==0)check(canvas.texts.contains("x = y")&&canvas.texts.contains("x < y"),"requested equation icons missing");
                for(var item:state(view).homeVisibleItems())check(canvas.texts.contains(item.label()),"missing label "+item.label());
                int selected=state(view).selectedIndex();
                key(view,CnCwKey.DOWN);
                check(state(view).selectedIndex()==selected+columns,"down disagrees with visible columns");
                key(view,CnCwKey.UP);
                check(state(view).selectedIndex()==selected,"up does not restore column");
                key(view,CnCwKey.PAGE_DOWN);
            }
        } finally {view.onDetachedFromWindow();Handler.reset();}
    }

    private static void errorIsNotScientific() throws Exception {
        CalculatorView view = view();
        try {
            Method draw = CalculatorView.class.getDeclaredMethod("drawNaturalScientificResult",
                    android.graphics.Canvas.class, String.class, RectF.class,
                    float.class, float.class, float.class);
            draw.setAccessible(true);
            for (String value : new String[] { "Math ERROR", "Syntax ERROR", "TIMEOUT",
                    "1Eoops", "NaNE3", "1E2i", "1+2E3", "InfinityE2" }) {
                check(Boolean.FALSE.equals(draw.invoke(view, null, value,
                        new RectF(0, 0, 400, 300), 0f, 300f, 380f)), value);
            }
        } finally {
            view.onDetachedFromWindow();
            Handler.reset();
        }
    }

    private static Object field(CalculatorView view, String name) throws Exception {
        Field field = CalculatorView.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(view);
    }

    private static void key(CalculatorView view, CnCwKey key) throws Exception {
        Method method = CalculatorView.class.getDeclaredMethod("dispatchKey", CnCwKey.class);
        method.setAccessible(true);
        method.invoke(view, key);
    }

    private static CnCwUiState state(CalculatorView view) throws Exception {
        return (CnCwUiState) field(view, "state");
    }

    private static void paste(CalculatorView view, String text) throws Exception {
        ClipboardManager clipboard = (ClipboardManager) view.getContext()
                .getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("test", text));
        Method method = CalculatorView.class.getDeclaredMethod("pasteClipboardText");
        method.setAccessible(true);
        method.invoke(view);
    }

    private static ExecutorService executor(CalculatorView view) throws Exception {
        return (ExecutorService) field(view, "evaluationExecutor");
    }

    private static CountDownLatch block(CalculatorView view) throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        executor(view).submit(() -> {
            started.countDown();
            try { release.await(); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        check(started.await(2, TimeUnit.SECONDS), "worker did not start");
        return release;
    }

    private static void settle(CalculatorView view) throws Exception {
        executor(view).submit(() -> {}).get(2, TimeUnit.SECONDS);
        Handler.advanceBy(0);
    }

    private static void executionIsAsync(CnCwKey execute) throws Exception {
        CalculatorView view = view();
        CountDownLatch release = block(view);
        try {
            paste(view, "1+1");
            key(view, execute);
            check(!state(view).resultShown(), "evaluation ran synchronously on the caller");
            check(field(view, "pendingEvaluation") != null, "no queued task");
            release.countDown();
            settle(view);
            check("2".equals(state(view).result()), "worker result missing");
        } finally {
            release.countDown();
            view.onDetachedFromWindow();
            Handler.reset();
        }
    }

    private static void repeatedExecute() throws Exception {
        CalculatorView view = view();
        CountDownLatch release = block(view);
        try {
            paste(view, "1+1"); key(view, CnCwKey.EXE);
            Object original = field(view, "pendingEvaluation");
            for (int i = 0; i < 50; i++) key(view, CnCwKey.EXE);
            check(field(view, "pendingEvaluation") == original, "duplicate EXE restarted identical calculation");
            paste(view, "+1"); key(view, CnCwKey.EXE);
            check(field(view, "pendingEvaluation") != original, "edited expression must start new calculation");
            release.countDown(); settle(view);
            check("3".equals(state(view).result()), "latest calculation lost");
        } finally { release.countDown(); view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void postedExecute() throws Exception {
        CalculatorView view = view();
        try {
            paste(view, "2+2"); key(view, CnCwKey.EXE);
            executor(view).submit(() -> {}).get(2, TimeUnit.SECONDS);
            Object original = field(view, "pendingEvaluation");
            key(view, CnCwKey.EXE);
            check(field(view, "pendingEvaluation") == original, "ready result was discarded and recalculated");
            settle(view); check("4".equals(state(view).result()), "ready result missing");
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void switchCancelsCalculation() throws Exception {
        CalculatorView view = view();
        CountDownLatch release = block(view);
        try {
            paste(view, "1+1"); key(view, CnCwKey.EXE);
            java.util.concurrent.Future<?> original = (java.util.concurrent.Future<?>) field(view, "pendingEvaluation");
            key(view, CnCwKey.HOME); key(view, CnCwKey.RIGHT); key(view, CnCwKey.OK);
            check(original.isCancelled() && field(view, "pendingEvaluation") == null, "old mode calculation survived");
            release.countDown(); settle(view);
            check(state(view).application() == com.codex.fx991.core.mode.ApplicationMode.STATISTICS
                    && state(view).applicationLanding(), "old result replaced statistics landing");
        } finally { release.countDown(); view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void pasteInvalidates() throws Exception {
        CalculatorView view = view();
        CountDownLatch release = block(view);
        try {
            paste(view, "1");
            key(view, CnCwKey.EXE);
            paste(view, "+2");
            check("1+2".equals(state(view).expression()), "paste not accepted");
            release.countDown();
            settle(view);
            check("1+2".equals(state(view).expression()) && !state(view).resultShown(),
                    "old worker replaced pasted expression with " + state(view).expression());
        } finally {
            release.countDown();
            view.onDetachedFromWindow();
            Handler.reset();
        }
    }

    private static void errorOkStaysInline() throws Exception {
        CalculatorView view = view();
        CountDownLatch release = null;
        try {
            paste(view, "1/0"); key(view, CnCwKey.EXE); settle(view);
            check(state(view).calculationState().isError(), "expected calculation error");
            release = block(view);
            key(view, CnCwKey.OK);
            check(!state(view).calculationState().isError(), "error dismissal was incorrectly queued");
            check(field(view, "pendingEvaluation") == null, "dismissal started an evaluation job");
            key(view, CnCwKey.DIGIT_2);
            check(!state(view).calculationState().isError(), "fast editing remains on error overlay");
        } finally {
            if (release != null) release.countDown();
            view.onDetachedFromWindow(); Handler.reset();
        }
    }

    private static void cursorInvalidates() throws Exception {
        CalculatorView view = view();
        CountDownLatch release = block(view);
        try {
            paste(view, "123");
            key(view, CnCwKey.EXE);
            Method move = CalculatorView.class.getDeclaredMethod("moveCursorAtomically",
                    CnCwCursorPath.class, boolean.class);
            move.setAccessible(true);
            move.invoke(view, CnCwCursorPath.rootBoundary(0), false);
            release.countDown();
            settle(view);
            check(state(view).cursor() == 0 && !state(view).resultShown(),
                    "old result replaced touched cursor");
        } finally { release.countDown(); view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void postedResultInvalidates() throws Exception {
        CalculatorView view = view();
        try {
            paste(view, "1"); key(view, CnCwKey.EXE);
            // Worker has finished; its UI callback is pending, so cancelling the
            // Future alone cannot protect the newer text. Revision must change.
            executor(view).submit(() -> {}).get(2, TimeUnit.SECONDS);
            paste(view, "+2");
            Handler.advanceBy(0);
            check("1+2".equals(state(view).expression()) && !state(view).resultShown(),
                    "already posted callback replaced newer text");
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void selectionInvalidates() throws Exception {
        CalculatorView view = view();
        CountDownLatch release = block(view);
        try {
            paste(view, "123");
            key(view, CnCwKey.EXE);
            RectF lcd = new PhysicalKeyLayout(1).displayBounds(420, 933);
            view.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0, new int[]{4},
                    new float[]{lcd.left + 12}, new float[]{lcd.top + 35}));
            Handler.advanceBy(360);
            check(state(view).hasSelection(), "long press did not create selection");
            release.countDown();
            settle(view);
            check(state(view).hasSelection() && !state(view).resultShown(),
                    "old result replaced touch selection");
        } finally { release.countDown(); view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void cellInvalidates() throws Exception {
        CalculatorView view = view();
        CountDownLatch release = block(view);
        try {
            key(view, CnCwKey.HOME);
            for (int i = 0; i < 9; i++) key(view, CnCwKey.RIGHT);
            key(view, CnCwKey.OK);
            key(view, CnCwKey.OK);
            check(state(view).hasWorkflowInput(), "ratio workflow not opened");
            paste(view, "1"); key(view, CnCwKey.RIGHT);
            paste(view, "2"); key(view, CnCwKey.RIGHT);
            paste(view, "3"); key(view, CnCwKey.EXE);
            RectF lcd = new PhysicalKeyLayout(1).displayBounds(420, 933);
            Method select = CalculatorView.class.getDeclaredMethod("selectWorkflowCellAt",
                    float.class, float.class);
            select.setAccessible(true);
            select.invoke(view, lcd.left + 45, lcd.top + lcd.height() * .22f + 24);
            release.countDown(); settle(view);
            check(state(view).workflowInput().selectedColumn() == 0 && !state(view).resultShown(),
                    "old result replaced workflow focus");
        } finally { release.countDown(); view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void workflowOkStaysInline() throws Exception {
        CalculatorView view = view();
        CountDownLatch release = block(view);
        try {
            key(view, CnCwKey.HOME);
            for (int i = 0; i < 9; i++) key(view, CnCwKey.RIGHT);
            key(view, CnCwKey.OK); key(view, CnCwKey.OK);
            paste(view, "1"); key(view, CnCwKey.OK); key(view, CnCwKey.DIGIT_2);
            check(state(view).workflowInput().selectedColumn() == 1,
                    "OK cell navigation was deferred and lost to the following digit");
            check("2".equals(state(view).expression()), "next digit was appended to the old cell");
        } finally { release.countDown(); view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static RectF digit() {
        return new PhysicalKeyLayout(1).arrange(420, 933).stream()
                .filter(hit -> hit.definition.key == CnCwKey.DIGIT_1)
                .findFirst().orElseThrow().touchBounds;
    }

    private static MotionEvent event(int action, int index, int[] ids, float[] xs, float[] ys) {
        return new MotionEvent(action, index, ids, xs, ys);
    }

    private static void downDigit(CalculatorView view) {
        RectF bounds = digit();
        view.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0, new int[]{9},
                new float[]{bounds.centerX()}, new float[]{bounds.centerY()}));
    }

    private static void crossedRelease() throws Exception {
        CalculatorView view = view();
        try {
            RectF bounds = digit();
            RectF lcd = new PhysicalKeyLayout(1).displayBounds(420, 933);
            float x = lcd.centerX(), y = lcd.centerY();
            view.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0, new int[]{4},
                    new float[]{x}, new float[]{y}));
            view.onTouchEvent(event(MotionEvent.ACTION_POINTER_DOWN, 1, new int[]{4, 9},
                    new float[]{x, bounds.centerX()}, new float[]{y, bounds.centerY()}));
            view.onTouchEvent(event(MotionEvent.ACTION_POINTER_UP, 0, new int[]{4, 9},
                    new float[]{x, bounds.centerX()}, new float[]{y, bounds.centerY()}));
            view.onTouchEvent(event(MotionEvent.ACTION_UP, 0, new int[]{9},
                    new float[]{bounds.centerX()}, new float[]{bounds.centerY()}));
            String before = state(view).expression();
            Handler.advanceBy(1000);
            check(before.equals(state(view).expression()),
                    "key kept repeating after both fingers released: " + state(view).expression());
            check(!((CnCwTouchRouter) field(view, "touchRouter")).isPressed(CnCwKey.DIGIT_1),
                    "key remains pressed");
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void focusStopsRepeat() throws Exception {
        CalculatorView view = view();
        try {
            downDigit(view);
            view.onWindowFocusChanged(false);
            String before = state(view).expression();
            Handler.advanceBy(1000);
            check(before.equals(state(view).expression()), "repeat continued without window focus");
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void ordinaryRepeat() throws Exception {
        CalculatorView view = view();
        try {
            downDigit(view);
            Handler.advanceBy(500);
            check(state(view).expression().length() > 1, "held key did not repeat");
            RectF bounds = digit();
            view.onTouchEvent(event(MotionEvent.ACTION_UP, 0, new int[]{9},
                    new float[]{bounds.centerX()}, new float[]{bounds.centerY()}));
            String before = state(view).expression();
            Handler.advanceBy(1000);
            check(before.equals(state(view).expression()), "repeat survived release");
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void focusCancelsEvaluation() throws Exception {
        CalculatorView view = view();
        CountDownLatch release = block(view);
        try {
            paste(view, "1+1"); key(view, CnCwKey.EXE);
            view.onWindowFocusChanged(false);
            check(field(view, "pendingEvaluation") == null, "background task not cancelled");
            release.countDown(); settle(view);
            check(!state(view).resultShown() && !(boolean) field(view, "evaluating"),
                    "inactive window published a result");
        } finally { release.countDown(); view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void reattachEvaluates() throws Exception {
        CalculatorView view = view();
        try {
            view.onDetachedFromWindow();
            view.onAttachedToWindow();
            paste(view, "2"); key(view, CnCwKey.EXE); settle(view);
            check("2".equals(state(view).result()), "reattached executor did not evaluate");
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void detachStopsRepeat() throws Exception {
        CalculatorView view = view();
        try {
            downDigit(view);
            view.onDetachedFromWindow();
            String before = state(view).expression();
            Handler.advanceBy(1000);
            check(before.equals(state(view).expression()), "repeat continued after detach");
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static android.graphics.Canvas drawMethod(CalculatorView view, String name) throws Exception {
        android.graphics.Canvas canvas = new android.graphics.Canvas();
        Method draw = CalculatorView.class.getDeclaredMethod(name, android.graphics.Canvas.class, RectF.class);
        draw.setAccessible(true);
        Method boundsMethod = CalculatorView.class.getDeclaredMethod("displayBounds", float.class);
        boundsMethod.setAccessible(true);
        RectF lcd = (RectF) boundsMethod.invoke(view, (float) view.getWidth());
        draw.invoke(view, canvas, lcd);
        return canvas;
    }

    private static void tapRect(CalculatorView view, RectF rect) {
        touch(view, MotionEvent.ACTION_DOWN, rect.centerX(), rect.centerY());
        touch(view, MotionEvent.ACTION_UP, rect.centerX(), rect.centerY());
    }

    private static void casioDefaultAndFormatKey() throws Exception {
        CalculatorView view = view();
        try {
            check(state(view).settings().inputOutput() == CnCwSettings.InputOutput.MATH_MATH,
                    "CalculatorView defaults to Casio MATH_MATH");
            paste(view, "1/3"); key(view, CnCwKey.EXE); settle(view);
            check("1/3".equals(state(view).result()),
                    "1/3 renders exact stacked fraction by default: " + state(view).result());
            android.graphics.Canvas canvas = drawMethod(view, "drawApplicationScreen");
            check(canvas.texts.stream().noneMatch(t -> t.contains("⇄")),
                    "no redundant floating toggle badge on LCD: " + canvas.texts);

            // FORMAT key opens Casio format menu; pressing FORMAT again quick-toggles exact <-> decimal.
            key(view, CnCwKey.FORMAT);
            check(state(view).screen() == CnCwScreen.FORMAT && !state(view).menuItems().isEmpty(),
                    "FORMAT key opens populated format popup");
            key(view, CnCwKey.FORMAT);
            check(state(view).screen() == CnCwScreen.CALCULATE
                            && state(view).result().startsWith("0.333333"),
                    "second FORMAT press quick-toggled to decimal, got: " + state(view).result());

            // Pressing FORMAT on an empty or error screen must never open a blank popup trap.
            key(view, CnCwKey.AC);
            key(view, CnCwKey.FORMAT);
            check(state(view).screen() == CnCwScreen.CALCULATE,
                    "FORMAT on blank editor must not trap user in empty popup");
            paste(view, "1+"); key(view, CnCwKey.EXE); settle(view);
            check(state(view).calculationState().isError(), "1+ produces Syntax ERROR");
            key(view, CnCwKey.FORMAT);
            check(state(view).screen() == CnCwScreen.CALCULATE,
                    "FORMAT on Syntax ERROR must not trap user in empty popup");

            // Structured TEXT workflow outcomes (e.g. Inequality) must never draw serialized comma input.
            key(view, CnCwKey.HOME);
            CnCwMachine machine = (CnCwMachine) field(view, "machine");
            Field stateField = CalculatorView.class.getDeclaredField("state");
            stateField.setAccessible(true);
            int ineqIdx = -1;
            for (int i = 0; i < state(view).homeItems().size(); i++) {
                if ("INEQUALITY".equals(state(view).homeItems().get(i).id())) ineqIdx = i;
            }
            stateField.set(view, machine.activateHomeItem(ineqIdx));
            key(view, CnCwKey.OK); // quadratic inequality
            keys(view, CnCwKey.OK, CnCwKey.DIGIT_1, CnCwKey.OK, CnCwKey.DIGIT_0, CnCwKey.OK,
                    CnCwKey.NEGATE, CnCwKey.DIGIT_1, CnCwKey.EXE);
            settle(view);
            android.graphics.Canvas ineqCanvas = drawMethod(view, "drawApplicationScreen");
            check(ineqCanvas.texts.stream().noneMatch(t -> t.contains("1,1,0")),
                    "inequality result must not leak serialized comma tokens: " + ineqCanvas.texts);
            check(ineqCanvas.texts.stream().anyMatch(t -> t.contains("二次不等式")),
                    "inequality result shows clean workflow title: " + ineqCanvas.texts);

            // Return to Calculate and verify Fix 2 trailing zeros and Sci 3 raised exponent.
            key(view, CnCwKey.ON);
            machine = (CnCwMachine) field(view, "machine");
            stateField.set(view, machine.applySettings(state(view).settings()
                    .withInputOutput(CnCwSettings.InputOutput.MATH_DECIMAL)
                    .withDisplay(CnCwSettings.DisplayMode.FIX, 2)));
            key(view, CnCwKey.AC);
            paste(view, "3"); key(view, CnCwKey.EXE); settle(view);
            check("3.00".equals(state(view).result()), "Fix 2 result preserved: " + state(view).result());
            android.graphics.Canvas fixCanvas = drawMethod(view, "drawApplicationScreen");
            check(fixCanvas.texts.contains("3.00"), "Fix 2 drawn verbatim: " + fixCanvas.texts);

            machine = (CnCwMachine) field(view, "machine");
            stateField.set(view, machine.applySettings(state(view).settings()
                    .withDisplay(CnCwSettings.DisplayMode.SCI, 3)));
            key(view, CnCwKey.AC);
            paste(view, "1234"); key(view, CnCwKey.EXE); settle(view);
            android.graphics.Canvas sciCanvas = drawMethod(view, "drawApplicationScreen");
            check(sciCanvas.texts.contains("1.23×10") && sciCanvas.texts.contains("3"),
                    "Sci 3 drawn naturally with normalized exponent: " + sciCanvas.texts);
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void livePreviewDrawing() throws Exception {
        CalculatorView view = view();
        try {
            paste(view, "125*8+45");
            check("1045".equals(state(view).livePreview()),
                    "live preview computed: " + state(view).livePreview());
            android.graphics.Canvas canvas = drawMethod(view, "drawApplicationScreen");
            check(canvas.texts.contains("= 1045"), "live preview drawn on LCD: " + canvas.texts);
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void keys(CalculatorView view, CnCwKey... sequence) throws Exception {
        for (CnCwKey k : sequence) key(view, k);
    }

    private static void statusBarPillTaps() throws Exception {
        CalculatorView view = view();
        try {
            paste(view, "2+3"); key(view, CnCwKey.EXE); settle(view);
            keys(view, CnCwKey.DIGIT_1, CnCwKey.ADD, CnCwKey.DIGIT_2);
            drawMethod(view, "drawApplicationScreen");

            RectF angleBounds = (RectF) field(view, "statusAngleBounds");
            RectF undoBounds = (RectF) field(view, "statusUndoBounds");
            RectF historyBounds = (RectF) field(view, "statusHistoryBounds");
            RectF formatBounds = (RectF) field(view, "statusFormatBounds");
            check(!angleBounds.isEmpty() && !undoBounds.isEmpty()
                    && !historyBounds.isEmpty() && !formatBounds.isEmpty(),
                    "status bar pills must expose hit bounds");

            tapRect(view, angleBounds);
            check(state(view).settings().angleUnit() == AngleUnit.RAD, "angle pill DEG -> RAD");
            tapRect(view, undoBounds);
            check("1+".equals(state(view).expression()), "undo pill undid last edit: " + state(view).expression());

            tapRect(view, historyBounds);
            check(state(view).screen() == CnCwScreen.HISTORY, "history pill opens HISTORY overlay");
            drawMethod(view, "drawMenuScreen");
            RectF backBounds = (RectF) field(view, "statusBackBounds");
            check(!backBounds.isEmpty(), "popup menu exposes status back hit zone");
            tapRect(view, backBounds);
            check(state(view).screen() == CnCwScreen.CALCULATE, "status back returns to CALCULATE");

            drawMethod(view, "drawApplicationScreen");
            tapRect(view, (RectF) field(view, "statusFormatBounds"));
            check(state(view).screen() == CnCwScreen.SETTINGS_FORMAT, "format pill opens SETTINGS_FORMAT");
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void popupMenuTouchAndScroll() throws Exception {
        CalculatorView view = view();
        try {
            key(view, CnCwKey.TOOLS);
            check(state(view).screen() == CnCwScreen.TOOLS, "TOOLS menu opened");
            RectF lcd = new PhysicalKeyLayout(1).displayBounds(420, 933);
            // Vertical drag upward scrolls menu selection without activating.
            float x = lcd.centerX();
            float startY = lcd.bottom - 18f;
            touch(view, MotionEvent.ACTION_DOWN, x, startY);
            touch(view, MotionEvent.ACTION_MOVE, x, startY - 30f);
            touch(view, MotionEvent.ACTION_MOVE, x, startY - 60f);
            touch(view, MotionEvent.ACTION_UP, x, startY - 60f);
            check(state(view).screen() == CnCwScreen.TOOLS && state(view).selectedIndex() > 0,
                    "vertical drag scrolled TOOLS menu: selected=" + state(view).selectedIndex());

            // Tapping visible row 0 activates that menu item cleanly.
            float row0Y = lcd.top + lcd.height() * 0.22f;
            touch(view, MotionEvent.ACTION_DOWN, x, row0Y);
            touch(view, MotionEvent.ACTION_UP, x, row0Y);
            check(state(view).screen() == CnCwScreen.CALCULATE, "tapping popup row activated and closed menu");

            // Application landing tap (Equation mode).
            key(view, CnCwKey.HOME);
            CnCwMachine machine = (CnCwMachine) field(view, "machine");
            int eqIndex = -1;
            for (int i = 0; i < state(view).homeItems().size(); i++) {
                if ("EQUATION".equals(state(view).homeItems().get(i).id())) eqIndex = i;
            }
            Field stateField = CalculatorView.class.getDeclaredField("state");
            stateField.setAccessible(true);
            stateField.set(view, machine.activateHomeItem(eqIndex));
            check(state(view).applicationLanding(), "Equation opened landing");
            touch(view, MotionEvent.ACTION_DOWN, x, row0Y);
            touch(view, MotionEvent.ACTION_UP, x, row0Y);
            check(!state(view).applicationLanding(), "tapping landing row entered Equation workflow");
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void homeHorizontalSwipeAndPageTap() throws Exception {
        CalculatorView view = view();
        try {
            key(view, CnCwKey.HOME);
            check(state(view).homeViewportStart() == 0, "HOME starts on page 0");
            RectF lcd = new PhysicalKeyLayout(1).displayBounds(420, 933);
            float y = lcd.centerY();
            // Swipe left -> page 2.
            touch(view, MotionEvent.ACTION_DOWN, lcd.right - 30f, y);
            touch(view, MotionEvent.ACTION_MOVE, lcd.centerX(), y);
            touch(view, MotionEvent.ACTION_UP, lcd.left + 40f, y);
            check(state(view).homeViewportStart() == 6, "left swipe moved HOME to page 2");
            // Swipe right -> page 1.
            touch(view, MotionEvent.ACTION_DOWN, lcd.left + 40f, y);
            touch(view, MotionEvent.ACTION_MOVE, lcd.centerX(), y);
            touch(view, MotionEvent.ACTION_UP, lcd.right - 30f, y);
            check(state(view).homeViewportStart() == 0, "right swipe returned HOME to page 1");
            // Tap page badge -> flips page.
            drawMethod(view, "drawHomeScreen");
            RectF pageBounds = (RectF) field(view, "homePageBounds");
            check(!pageBounds.isEmpty(), "homePageBounds populated");
            tapRect(view, pageBounds);
            check(state(view).homeViewportStart() == 6, "page badge tap advanced HOME to page 2");
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void persistenceRoundTripAcrossViews() throws Exception {
        Handler.reset();
        Context shared = new Context();
        CalculatorView v1 = new CalculatorView(shared);
        v1.layout(0, 0, 420, 933);
        try {
            drawMethod(v1, "drawApplicationScreen");
            tapRect(v1, (RectF) field(v1, "statusAngleBounds")); // DEG -> RAD
            paste(v1, "1/4"); key(v1, CnCwKey.EXE); settle(v1);
            v1.persistState();
        } finally { v1.onDetachedFromWindow(); }

        CalculatorView v2 = new CalculatorView(shared);
        v2.layout(0, 0, 420, 933);
        try {
            check(state(v2).settings().angleUnit() == AngleUnit.RAD, "restarted view restored RAD");
            check(Math.abs(state(v2).ans() - 0.25) < 1e-9, "restarted view restored Ans=0.25");
            check(state(v2).historySize() == 1, "restarted view restored history");
        } finally { v2.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void displayCutoutSafeInset() throws Exception {
        CalculatorView view = view();
        try {
            Method boundsMethod = CalculatorView.class.getDeclaredMethod("displayBounds", float.class);
            boundsMethod.setAccessible(true);
            RectF before = (RectF) boundsMethod.invoke(view, 420f);
            view.setTopSafeInset(60);
            RectF after = (RectF) boundsMethod.invoke(view, 420f);
            check(after.top >= 60f && after.top > before.top,
                    "topSafeInset must push display below cutout: before=" + before.top + " after=" + after.top);
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void cursorBlinkAndNaturalRadicals() throws Exception {
        CalculatorView view = view();
        try {
            // Cursor does not blink until window is focused.
            Handler.advanceBy(1200);
            check((boolean) field(view, "cursorVisible"), "cursor stays visible while unfocused");

            view.onWindowFocusChanged(true);
            Handler.advanceBy(550);
            check(!(boolean) field(view, "cursorVisible"), "focused cursor blinked off after 550ms");
            Handler.advanceBy(550);
            check((boolean) field(view, "cursorVisible"), "focused cursor blinked back on");

            view.onWindowFocusChanged(false);
            Handler.advanceBy(1200);
            check((boolean) field(view, "cursorVisible"), "focus loss stopped blink and reset cursorVisible");

            // Natural radical & cube root draw paths cleanly without errors.
            keys(view, CnCwKey.SQRT, CnCwKey.DIGIT_4);
            android.graphics.Path path = (android.graphics.Path) field(view, "iconPath");
            int segmentsBefore = path.segments;
            drawMethod(view, "drawApplicationScreen");
            check(path.segments > segmentsBefore, "natural RADICAL drew geometric radical path");

            // After EXE (resultShown == true), cursor line is hidden.
            key(view, CnCwKey.EXE); settle(view);
            android.graphics.Canvas resultCanvas = drawMethod(view, "drawApplicationScreen");
            check(resultCanvas.lines == 0, "cursor line hidden when resultShown is true: lines=" + resultCanvas.lines);

            // Ghost auto-close paren appears while editing unclosed sin(30 and hides after EXE.
            keys(view, CnCwKey.AC, CnCwKey.SIN, CnCwKey.DIGIT_3, CnCwKey.DIGIT_0);
            android.graphics.Canvas editingCanvas = drawMethod(view, "drawApplicationScreen");
            check(editingCanvas.texts.contains(")"), "ghost auto-close paren drawn while editing: " + editingCanvas.texts);
            key(view, CnCwKey.EXE); settle(view);
            android.graphics.Canvas doneCanvas = drawMethod(view, "drawApplicationScreen");
            check(!doneCanvas.texts.contains(")"), "ghost paren disappears after EXE: " + doneCanvas.texts);
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void narrowSelectionTapAndWorkflowClipboard() throws Exception {
        CalculatorView view = view();
        try {
            paste(view, "sin(30)+123456");
            drawMethod(view, "drawApplicationScreen");
            RectF lcd = new PhysicalKeyLayout(1).displayBounds(420, 933);
            CnCwMachine machine = (CnCwMachine) field(view, "machine");
            Method pathForBoundary = CalculatorView.class.getDeclaredMethod("semanticSelectionPathForBoundary", int.class);
            pathForBoundary.setAccessible(true);
            Method boundaryX = CalculatorView.class.getDeclaredMethod("displaySemanticBoundaryX", CnCwCursorPath.class);
            boundaryX.setAccessible(true);
            float x1 = (float) boundaryX.invoke(view, pathForBoundary.invoke(view, 1));
            float x3 = (float) boundaryX.invoke(view, pathForBoundary.invoke(view, 3));
            float midX = (x1 + x3) * 0.5f;
            float tapY = lcd.top + 35f;

            // Long-press on "30" selects "30".
            touch(view, MotionEvent.ACTION_DOWN, midX, tapY);
            Handler.advanceBy(360);
            touch(view, MotionEvent.ACTION_UP, midX, tapY);
            check("30".equals(machine.selectedExpression()), "expected selectedExpression=30, got " + machine.selectedExpression());

            // Narrow tap inside selected "30" (within handleXSlop=28dp) must open clipboard dialog instead of being swallowed.
            android.app.AlertDialog.items = null;
            touch(view, MotionEvent.ACTION_DOWN, midX, tapY);
            touch(view, MotionEvent.ACTION_UP, midX, tapY);
            check(android.app.AlertDialog.items != null, "tapping narrow selection did not open clipboard dialog");
            java.util.List<String> items = java.util.Arrays.stream(android.app.AlertDialog.items)
                    .map(CharSequence::toString).toList();
            check(items.contains("复制选区") && items.contains("剪切选区") && items.contains("粘贴替换"),
                    "unexpected selection menu items: " + items);

            // Dragging the right boundary handle >5dp expands selection without opening the clipboard dialog.
            android.app.AlertDialog.items = null;
            float xEnd = (float) boundaryX.invoke(view, pathForBoundary.invoke(view, 6));
            touch(view, MotionEvent.ACTION_DOWN, x3, tapY);
            touch(view, MotionEvent.ACTION_MOVE, x3 + 12f, tapY);
            touch(view, MotionEvent.ACTION_MOVE, xEnd, tapY);
            touch(view, MotionEvent.ACTION_UP, xEnd, tapY);
            check(android.app.AlertDialog.items == null, "handle drag must not open clipboard dialog");
            check(state(view).selectionEnd() > 3, "handle drag must expand selectionEnd, got " + state(view).selectionEnd());

            // Long-pressing workflow cell opens workflow cell clipboard menu.
            key(view, CnCwKey.HOME);
            int ineqIdx = -1;
            for (int i = 0; i < state(view).homeItems().size(); i++) {
                if ("INEQUALITY".equals(state(view).homeItems().get(i).id())) ineqIdx = i;
            }
            Field stateField = CalculatorView.class.getDeclaredField("state");
            stateField.setAccessible(true);
            stateField.set(view, machine.activateHomeItem(ineqIdx));
            keys(view, CnCwKey.DOWN, CnCwKey.DOWN, CnCwKey.OK);
            check(state(view).hasWorkflowInput(), "inequality workflow not opened");

            android.app.AlertDialog.items = null;
            touch(view, MotionEvent.ACTION_DOWN, lcd.centerX(), lcd.centerY());
            Handler.advanceBy(400);
            touch(view, MotionEvent.ACTION_UP, lcd.centerX(), lcd.centerY());
            check(android.app.AlertDialog.items != null, "workflow cell long-press did not open menu");
            java.util.List<String> cellItems = java.util.Arrays.stream(android.app.AlertDialog.items)
                    .map(CharSequence::toString).toList();
            check(cellItems.contains("粘贴"), "workflow cell menu missing paste: " + cellItems);
        } finally { view.onDetachedFromWindow(); Handler.reset(); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    @FunctionalInterface private interface Test { void run() throws Exception; }

    private static void run(String name, Test test) {
        try { test.run(); System.out.println("PASS " + name); }
        catch (Throwable error) { failed++; System.out.println("FAIL " + name + ": " + error); }
    }
}
