package io.github.kelebao.colorosclockseconds.hook;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewParent;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** vc810: debug-only diagnostics for the status-bar clock disappearing behind Dynamic Island. */
final class ClockVisibilityDiag {
    private static final String LOG_PREFIX = "ColorOSClockSeconds: ";
    private static final int TRACE_MAX = 120;
    private static final Object LOCK = new Object();
    private static final ArrayDeque<JSONObject> TRACE = new ArrayDeque<JSONObject>();
    private static final int HIDDEN_TRACE_MAX = 80;
    private static final Object HIDDEN_LOCK = new Object();
    private static final ArrayDeque<JSONObject> HIDDEN_TRACE = new ArrayDeque<JSONObject>();

    private ClockVisibilityDiag() { }

    static void install(ClassLoader classLoader) {
        if (!io.github.kelebao.colorosclockseconds.BuildConfig.ENABLE_DIAGNOSTICS) return;
        try {
            XposedBridge.hookAllMethods(View.class, "setVisibility", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View)) return;
                        if (param.args == null || param.args.length == 0
                                || !(param.args[0] instanceof Integer)) return;
                        View v = (View) param.thisObject;
                        int to = ((Integer) param.args[0]).intValue();
                        int from = v.getVisibility();
                        if (from == to) return;
                        if (!isClockTarget(v)) return;
                        recordChange(v, from, to);
                    } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
        hookHiddenCalls(classLoader);
    }

    static void putDiagnostic(JSONObject root) {
        try {
            root.put("clockVisibilityCheck", diagnosticJson());
        } catch (Throwable ignored) { }
    }

    private static void hookHiddenCalls(ClassLoader cl) {
        try {
            Class<?> dispatcher = Class.forName(
                    "com.oplus.systemui.statusbar.seeding.HiddenIconDispatcherImpl", false, cl);
            XposedBridge.hookAllMethods(dispatcher, "setHiddenIconAreas", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object loc = param.args != null && param.args.length > 0 ? param.args[0] : null;
                        Object areas = param.args != null && param.args.length > 1 ? param.args[1] : null;
                        recordHiddenCall("setHiddenIconAreas", loc, areas, null, true);
                    } catch (Throwable ignored) { }
                }
            });
            XposedBridge.hookAllMethods(dispatcher, "setHiddenStatusBarIcon", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object loc = param.args != null && param.args.length > 0 ? param.args[0] : null;
                        Object areas = param.args != null && param.args.length > 1 ? param.args[1] : null;
                        recordHiddenCall("setHiddenStatusBarIcon", loc, areas, null, false);
                    } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
        try {
            Class<?> clockClass = Class.forName(
                    "com.oplus.systemui.statusbar.widget.StatClock", false, cl);
            XposedBridge.hookAllMethods(clockClass, "onHiddenChanged", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        View v = param.thisObject instanceof View ? (View) param.thisObject : null;
                        Object areas = param.args != null && param.args.length > 0 ? param.args[0] : null;
                        recordHiddenCall("onHiddenChanged", null, areas, v, true);
                    } catch (Throwable ignored) { }
                }
            });
            // StatClock overrides setVisibility; hook the override itself (the base View
            // hook does not intercept virtual dispatch).
            XposedBridge.hookAllMethods(clockClass, "setVisibility", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View)) return;
                        if (param.args == null || param.args.length == 0
                                || !(param.args[0] instanceof Integer)) return;
                        View v = (View) param.thisObject;
                        int to = ((Integer) param.args[0]).intValue();
                        int from = v.getVisibility();
                        if (from != to) recordChange(v, from, to);
                    } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
    }

    private static String rectText(Object areas) {
        if (areas == null) return "null";
        StringBuilder sb = new StringBuilder();
        try {
            if (areas instanceof Iterable) {
                for (Object o : (Iterable<?>) areas) {
                    if (sb.length() > 0) sb.append(',');
                    sb.append(o instanceof Rect ? ((Rect) o).toShortString() : String.valueOf(o));
                }
            } else {
                sb.append(areas);
            }
        } catch (Throwable t) {
            sb.append("err:").append(t);
        }
        return sb.toString();
    }

    private static boolean overlapsClock(Object areas, Rect clockRect) {
        if (clockRect == null || areas == null || !(areas instanceof Iterable)) return false;
        try {
            for (Object o : (Iterable<?>) areas) {
                if (o instanceof Rect && Rect.intersects(clockRect, (Rect) o)) return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    private static void recordHiddenCall(String method, Object location, Object areas,
                                         View target, boolean checkOverlap) {
        try {
            View clock = target != null ? target : ClockSecondsModule.clockDiagCachedClock();
            Rect cr = null;
            if (clock != null && clock.isAttachedToWindow()) {
                int[] loc = new int[2];
                clock.getLocationOnScreen(loc);
                cr = new Rect(loc[0], loc[1], loc[0] + clock.getWidth(), loc[1] + clock.getHeight());
            }
            boolean hit = checkOverlap && overlapsClock(areas, cr);
            JSONObject o = new JSONObject();
            o.put("at", System.currentTimeMillis());
            o.put("uptime", android.os.SystemClock.uptimeMillis());
            o.put("thread", Thread.currentThread().getName());
            o.put("method", method);
            o.put("location", location == null ? "" : String.valueOf(location));
            o.put("areas", rectText(areas));
            o.put("clockRect", cr == null ? "" : cr.toShortString());
            o.put("clockVisibility", clock == null ? -1 : clock.getVisibility());
            o.put("overlap", hit);
            o.put("target", target == null ? "dispatcher" : "clock");
            o.put("stack", stackString(new Throwable().getStackTrace()));
            synchronized (HIDDEN_LOCK) {
                if (HIDDEN_TRACE.size() >= HIDDEN_TRACE_MAX) HIDDEN_TRACE.removeFirst();
                HIDDEN_TRACE.addLast(o);
            }
            XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-HIDDEN " + method
                    + " location=" + o.opt("location")
                    + " overlap=" + hit
                    + " clockRect=" + o.opt("clockRect")
                    + " clockVis=" + o.opt("clockVisibility")
                    + " areas=[" + o.opt("areas") + "]"
                    + " stack=" + o.opt("stack"));
        } catch (Throwable ignored) { }
    }

    private static String visName(int vis) {
        switch (vis) {
            case View.VISIBLE: return "VISIBLE";
            case View.INVISIBLE: return "INVISIBLE";
            case View.GONE: return "GONE";
            default: return String.valueOf(vis);
        }
    }

    private static String ancestorVisibility(View v) {
        StringBuilder sb = new StringBuilder();
        try {
            ViewParent p = v == null ? null : v.getParent();
            int depth = 0;
            while (p instanceof View && depth++ < 16) {
                View pv = (View) p;
                if (sb.length() > 0) sb.append(" > ");
                sb.append(ClockSecondsModule.clockDiagResName(pv)).append(':')
                        .append(visName(pv.getVisibility()))
                        .append("/a").append(Math.round(pv.getAlpha() * 100f) / 100f)
                        .append("/s").append(pv.isShown());
                p = pv.getParent();
            }
        } catch (Throwable ignored) { }
        return sb.toString();
    }

    private static boolean isClockTarget(View v) {
        if (v == null) return false;
        try {
            View cached = ClockSecondsModule.clockDiagCachedClock();
            if (v == cached) return true;
            if (v.getClass().getName().contains("StatClock")) return true;
            if (v instanceof TextView && ClockSecondsModule.clockDiagContainsCandidate(v)) return true;
            List<View> clocks = new ArrayList<View>();
            if (cached != null) clocks.add(cached);
            List<WeakReference<TextView>> candidates = ClockSecondsModule.clockDiagCandidates();
            if (candidates != null) {
                for (WeakReference<TextView> ref : candidates) {
                    TextView tv = ref == null ? null : ref.get();
                    if (tv != null) clocks.add(tv);
                }
            }
            for (View c : clocks) {
                ViewParent p = c.getParent();
                int depth = 0;
                while (p instanceof View && depth++ < 16) {
                    if (p == v) return true;
                    p = ((View) p).getParent();
                }
            }
        } catch (Throwable ignored) { }
        return false;
    }

    private static String stackString(StackTraceElement[] st) {
        if (st == null) return "";
        StringBuilder sb = new StringBuilder();
        int n = 0;
        String self = ClockVisibilityDiag.class.getName();
        String module = ClockSecondsModule.class.getName();
        for (StackTraceElement e : st) {
            if (e == null) continue;
            String cn = e.getClassName();
            if (cn == null) continue;
            if (cn.startsWith(self) || cn.startsWith(module)
                    || cn.contains("XposedBridge")
                    || cn.startsWith("de.robv.android.xposed")) continue;
            if ("android.view.View".equals(cn) && "setVisibility".equals(e.getMethodName())) continue;
            if (n > 0) sb.append(" <- ");
            sb.append(cn).append('#').append(e.getMethodName()).append(':').append(e.getLineNumber());
            if (++n >= 16) break;
        }
        return sb.toString();
    }

    private static void recordChange(View v, int from, int to) {
        try {
            String cls = v.getClass().getName();
            String res = ClockSecondsModule.clockDiagResName(v);
            String text = "";
            if (v instanceof TextView) {
                CharSequence cs = ((TextView) v).getText();
                text = cs == null ? "" : cs.toString();
                if (text.length() > 160) text = text.substring(0, 160);
            }
            int[] loc = new int[2];
            if (v.isAttachedToWindow()) v.getLocationOnScreen(loc);
            boolean shown = false;
            try { shown = v.isShown(); } catch (Throwable ignored) { }
            String stack = stackString(new Throwable().getStackTrace());
            String parent = ClockSecondsModule.clockDiagParentChain(v);
            String ancestors = ancestorVisibility(v);
            JSONObject o = new JSONObject();
            o.put("at", System.currentTimeMillis());
            o.put("uptime", android.os.SystemClock.uptimeMillis());
            o.put("thread", Thread.currentThread().getName());
            o.put("cls", cls);
            o.put("res", res);
            o.put("target", (cls.contains("StatClock")
                    || v == ClockSecondsModule.clockDiagCachedClock()) ? "clock" : "clock-ancestor");
            o.put("from", from);
            o.put("fromName", visName(from));
            o.put("to", to);
            o.put("toName", visName(to));
            o.put("x", loc[0]);
            o.put("y", loc[1]);
            o.put("w", v.getWidth());
            o.put("h", v.getHeight());
            o.put("alpha", Math.round(v.getAlpha() * 100f) / 100f);
            o.put("shownBefore", shown);
            o.put("attached", v.isAttachedToWindow());
            o.put("text", text);
            o.put("parent", parent);
            o.put("ancestors", ancestors);
            o.put("stack", stack);
            synchronized (LOCK) {
                if (TRACE.size() >= TRACE_MAX) TRACE.removeFirst();
                TRACE.addLast(o);
            }
            XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-VIS "
                    + visName(from) + "->" + visName(to)
                    + " from=" + from + " to=" + to
                    + " cls=" + cls + " res=" + res
                    + " alpha=" + o.opt("alpha") + " shown=" + shown
                    + " attached=" + v.isAttachedToWindow()
                    + " text=" + text
                    + " ancestors=" + ancestors
                    + " stack=" + stack);
        } catch (Throwable ignored) { }
    }

    private static JSONObject stateJson(View v) {
        JSONObject o = new JSONObject();
        if (v == null) return o;
        try {
            o.put("cls", v.getClass().getName());
            o.put("res", ClockSecondsModule.clockDiagResName(v));
            o.put("visibility", v.getVisibility());
            o.put("visibilityName", visName(v.getVisibility()));
            o.put("alpha", Math.round(v.getAlpha() * 100f) / 100f);
            o.put("attached", v.isAttachedToWindow());
            try { o.put("shown", v.isShown()); } catch (Throwable ignored) { }
            int[] loc = new int[2];
            if (v.isAttachedToWindow()) v.getLocationOnScreen(loc);
            o.put("x", loc[0]);
            o.put("y", loc[1]);
            o.put("w", v.getWidth());
            o.put("h", v.getHeight());
            o.put("parent", ClockSecondsModule.clockDiagParentChain(v));
            o.put("isClockView", v == ClockSecondsModule.clockDiagCachedClock());
            o.put("clockCandidate", ClockSecondsModule.clockDiagContainsCandidate(v));
            if (v instanceof TextView) {
                CharSequence cs = ((TextView) v).getText();
                String text = cs == null ? "" : cs.toString();
                if (text.length() > 160) text = text.substring(0, 160);
                o.put("text", text);
            }
        } catch (Throwable ignored) { }
        return o;
    }

    private static JSONObject currentJson() {
        JSONObject o = new JSONObject();
        try {
            View cached = ClockSecondsModule.clockDiagCachedClock();
            o.put("cachedClock", stateJson(cached));
            boolean live = false;
            try {
                live = cached != null && cached.isAttachedToWindow() && cached.isShown();
            } catch (Throwable ignored) { }
            o.put("cachedLive", live);
            JSONArray candidates = new JSONArray();
            Set<View> seen = Collections.newSetFromMap(new IdentityHashMap<View, Boolean>());
            List<WeakReference<TextView>> refs = ClockSecondsModule.clockDiagCandidates();
            if (refs != null) {
                for (WeakReference<TextView> ref : refs) {
                    TextView tv = ref == null ? null : ref.get();
                    if (tv != null && seen.add(tv)) candidates.put(stateJson(tv));
                }
            }
            if (cached != null && seen.add(cached)) candidates.put(stateJson(cached));
            o.put("candidates", candidates);
            JSONArray chain = new JSONArray();
            View v = cached;
            int depth = 0;
            while (v != null && depth++ < 16) {
                chain.put(stateJson(v));
                ViewParent p = v.getParent();
                v = p instanceof View ? (View) p : null;
            }
            o.put("ancestorChain", chain);
        } catch (Throwable ignored) { }
        return o;
    }

    private static JSONObject diagnosticJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("current", currentJson());
            JSONArray events = new JSONArray();
            synchronized (LOCK) {
                for (JSONObject e : TRACE) events.put(e);
            }
            o.put("count", events.length());
            o.put("events", events);
            JSONObject hidden = new JSONObject();
            JSONArray hiddenEvents = new JSONArray();
            synchronized (HIDDEN_LOCK) {
                for (JSONObject h : HIDDEN_TRACE) hiddenEvents.put(h);
            }
            hidden.put("count", hiddenEvents.length());
            hidden.put("events", hiddenEvents);
            String hiddenVerdict = "no-hidden-area-event";
            if (hiddenEvents.length() > 0) {
                boolean anyHit = false;
                for (int i = 0; i < hiddenEvents.length(); i++) {
                    JSONObject h = hiddenEvents.optJSONObject(i);
                    if (h != null && h.optBoolean("overlap", false)) { anyHit = true; break; }
                }
                hiddenVerdict = anyHit ? "clock-overlaps-hidden-area" : "clock-outside-hidden-area";
            }
            hidden.put("verdict", hiddenVerdict);
            o.put("hiddenAreaCheck", hidden);
            String verdict = "no-visibility-event";
            if (events.length() > 0) {
                JSONObject last = events.optJSONObject(events.length() - 1);
                int to = last == null ? -1 : last.optInt("to", -1);
                if (to == View.INVISIBLE) verdict = "clock-set-invisible";
                else if (to == View.GONE) verdict = "clock-set-gone";
                else if (to == View.VISIBLE) verdict = "clock-set-visible";
                else verdict = "other-visibility";
            }
            o.put("verdict", verdict);
        } catch (Throwable t) {
            try { o.put("error", String.valueOf(t)); } catch (Throwable ignored) { }
        }
        return o;
    }
}
