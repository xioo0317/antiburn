package com.android.antiburn;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

import com.android.antiburn.compat.XC_MethodHook;
import com.android.antiburn.compat.XposedHelpers;
import com.android.antiburn.compat.callbacks.XC_LoadPackage;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * v3.8.22 快手「精选顶栏」隐藏 —— 按 resource-id 精确命中的独立引擎。
 *
 * <p><b>用户抓树实证</b>（com.smile.gifmaker，uiautomator 导出）：</p>
 * <pre>
 *  顶栏父容器：class=android.widget.FrameLayout
 *              id=com.smile.gifmaker:id/featured_milano_front_view
 *              1076x243px(约359x81dp)  position=[0,0]  child-count=2  clickable=false
 *              → 精选页顶部整条，整棵 GONE 后顶栏消失
 * </pre>
 *
 * <p><b>识别口径</b>：只认 resource-id 精确匹配（{@link VideoHideEngine#resName(View)} 返回的
 * entry name），不认坐标 / 宽高 / content-desc。命中父容器后把<b>整棵子树 GONE</b>。</p>
 *
 * <p><b>时好时坏防护</b>（沿用 v3.8.21 右侧互动栏的修复教训）：不使用「已改 View 仍 GONE」当
 * 幂等锁——快手单 Activity + ViewPager 多页结构下滑到新页会出现全新 VISIBLE 的同 id 容器。
 * 本引擎<b>每次都扫当前整棵树</b>，只处理 VISIBLE 的目标；{@link #touched} 仅用于还原。</p>
 *
 * <p><b>安全边界</b>：只在 {@link Config#enableKsHideTopBar} 打开时动手；所有 View 操作
 * try/catch；开关关掉 / 切页 / 宿主重建时把可见性全部还原。</p>
 *
 * <p><b>诊断</b>：镜像 {@code TOPBAR } 前缀到主日志 antiburn.log，同时写
 * {@code antiburn_topbar.log}。</p>
 */
public final class KsTopBarEngine {

    private static final String TAG = "AbTopBar";
    private static final String LOG_FILE = "antiburn_topbar.log";
    private static final int MAX_DEPTH = 40;
    private static final long APPLY_THROTTLE_MS = 300L;
    /** 要隐藏的顶栏父容器 resource-id entry name。新增整块时往这里加行即可。 */
    private static final String[] TARGET_IDS = {"featured_milano_front_view"};

    private static View currentDecor;
    private static View registeredDecor;
    private static android.view.ViewTreeObserver.OnGlobalLayoutListener glListener;
    private static long lastApply = 0;
    private static long lastScanLog = 0;

    private static View appliedDecor = null;
    private static final Map<View, Integer> touched = new IdentityHashMap<>();

    private KsTopBarEngine() {
    }

    static void init(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Activity a = (Activity) param.thisObject;
                        if (a == null || a.getWindow() == null) {
                            return;
                        }
                        View decor = a.getWindow().getDecorView();
                        currentDecor = decor;
                        log("RESUME " + shortName(a.getClass().getName()));
                        rebind(decor);
                        applyNow(decor, "resume");
                    } catch (Throwable t) {
                        log("hook onResume failed: " + t);
                    }
                }
            });
            log("INIT attached ids=" + joinIds());
        } catch (Throwable t) {
            log("hook Activity.onResume failed: " + t);
        }
        try {
            android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        View cur = currentDecor;
                        if (cur instanceof ViewGroup) {
                            applyNow(cur, "tick");
                        }
                    } catch (Throwable ignored) {
                    }
                    h.postDelayed(this, 600L);
                }
            }, 600L);
        } catch (Throwable ignored) {
        }
    }

    private static void rebind(View decor) {
        if (decor == null) {
            return;
        }
        if (decor == registeredDecor && glListener != null) {
            return;
        }
        if (registeredDecor != null && glListener != null) {
            try {
                registeredDecor.getViewTreeObserver().removeOnGlobalLayoutListener(glListener);
            } catch (Throwable ignored) {
            }
        }
        glListener = () -> {
            try {
                Config.reload();
                long now = System.currentTimeMillis();
                if (now - lastApply < APPLY_THROTTLE_MS) {
                    return;
                }
                lastApply = now;
                View cur = currentDecor;
                if (cur instanceof ViewGroup) {
                    applyNow(cur, "layout");
                }
            } catch (Throwable ignored) {
            }
        };
        try {
            decor.getViewTreeObserver().addOnGlobalLayoutListener(glListener);
        } catch (Throwable ignored) {
        }
        registeredDecor = decor;
    }

    /** 每次都扫当前整棵树，只把仍 VISIBLE 的目标整棵 GONE。 */
    private static void applyNow(View decor, String from) {
        boolean on;
        try {
            Config.reload();
            on = Config.enableKsHideTopBar;
        } catch (Throwable ignored) {
            on = false;
        }
        if (!on) {
            if (!touched.isEmpty()) {
                restoreAll();
            }
            return;
        }
        if (!(decor instanceof ViewGroup)) {
            return;
        }
        int decorW = decor.getWidth();
        int decorH = decor.getHeight();
        if (decorW <= 0 || decorH <= 0) {
            return;
        }
        if (appliedDecor != null && appliedDecor != decor) {
            restoreAll();
        }
        pruneDetached();

        List<View> all = new ArrayList<>();
        collectAll((ViewGroup) decor, all, 0);
        List<View> hits = new ArrayList<>();
        for (View v : all) {
            if (isTarget(v)) {
                hits.add(v);
            }
        }
        int needGone = 0;
        for (View v : hits) {
            if (v.getVisibility() != View.GONE) {
                needGone++;
            }
        }
        if (needGone == 0) {
            long now = System.currentTimeMillis();
            if (now - lastScanLog > 5000L) {
                lastScanLog = now;
                log("SCAN from=" + from + " views=" + all.size() + " hits=" + hits.size()
                        + " needGone=0 touched=" + touched.size()
                        + (hits.isEmpty() ? " NO_TARGET_ON_PAGE" : " ALL_GONE"));
            }
            appliedDecor = decor;
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("=== APPLY from=").append(from).append(" on=").append(on ? 1 : 0)
                .append(" decor=").append(decorW).append('x').append(decorH)
                .append(" ids=").append(joinIds()).append(" ===\n")
                .append("views=").append(all.size()).append(" hits=").append(hits.size())
                .append(" needGone=").append(needGone).append('\n');
        int gone = 0;
        for (View v : hits) {
            if (v.getVisibility() == View.GONE) {
                continue;
            }
            try {
                if (!touched.containsKey(v)) {
                    touched.put(v, v.getVisibility());
                }
                v.setVisibility(View.GONE);
                gone++;
                sb.append("  GONE ").append(desc(v)).append(" geo=").append(geo(v)).append('\n');
            } catch (Throwable t) {
                sb.append("  GONE FAIL ").append(t).append('\n');
            }
        }
        sb.append("gone=").append(gone).append(" touched=").append(touched.size()).append('\n');
        appliedDecor = decor;
        log(sb.toString());
    }

    private static boolean isTarget(View v) {
        if (v == null) {
            return false;
        }
        try {
            String id = VideoHideEngine.resName(v);
            if (id == null || id.startsWith("#") || "0".equals(id)) {
                return false;
            }
            for (String target : TARGET_IDS) {
                if (target.equals(id)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void restoreAll() {
        try {
            for (Map.Entry<View, Integer> e : touched.entrySet()) {
                try {
                    e.getKey().setVisibility(e.getValue());
                } catch (Throwable ignored) {
                }
            }
            touched.clear();
            appliedDecor = null;
            log("RESTORE all");
        } catch (Throwable ignored) {
        }
    }

    private static void pruneDetached() {
        try {
            List<View> dead = new ArrayList<>();
            for (View v : touched.keySet()) {
                if (v.getParent() == null) {
                    dead.add(v);
                }
            }
            for (View v : dead) {
                touched.remove(v);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void collectAll(ViewGroup g, List<View> out, int depth) {
        if (g == null || depth > MAX_DEPTH) {
            return;
        }
        for (int i = 0; i < g.getChildCount(); i++) {
            try {
                View c = g.getChildAt(i);
                if (c == null) {
                    continue;
                }
                out.add(c);
                if (c instanceof ViewGroup) {
                    collectAll((ViewGroup) c, out, depth + 1);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void log(String s) {
        String line = System.currentTimeMillis() + " [topbar] " + s;
        android.util.Log.i(TAG, s);
        try {
            for (String ln : s.split("\n")) {
                if (!ln.isEmpty()) {
                    XposedInit.diagForce("TOPBAR " + ln);
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            String prev = readLog();
            String next = prev == null || prev.length() > 200_000 ? line + "\n" : prev + line + "\n";
            XposedInit.writeSharedFile(LOG_FILE, next);
        } catch (Throwable ignored) {
        }
    }

    private static String readLog() {
        try {
            String[] dirs = {ConfStore.LOG_DIR, ConfStore.LOG_DIR_FALLBACK};
            for (String d : dirs) {
                java.io.File f = new java.io.File(d, LOG_FILE);
                if (f.exists()) {
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    java.io.FileInputStream fis = new java.io.FileInputStream(f);
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = fis.read(buf)) > 0) {
                        bos.write(buf, 0, n);
                    }
                    fis.close();
                    return bos.toString("UTF-8");
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String joinIds() {
        StringBuilder sb = new StringBuilder();
        for (String id : TARGET_IDS) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(id);
        }
        return sb.toString();
    }

    private static String geo(View v) {
        try {
            if (v == null) {
                return "none";
            }
            int[] l = new int[2];
            v.getLocationOnScreen(l);
            return v.getWidth() + "x" + v.getHeight() + "@(" + l[0] + "," + l[1] + ")";
        } catch (Throwable t) {
            return "err";
        }
    }

    private static String desc(View v) {
        if (v == null) {
            return "null";
        }
        String id;
        try {
            id = VideoHideEngine.resName(v);
        } catch (Throwable ignored) {
            id = "?";
        }
        return v.getClass().getSimpleName() + " id=" + id;
    }

    private static String shortName(String cn) {
        int i = cn.lastIndexOf('.');
        return i >= 0 ? cn.substring(i + 1) : cn;
    }
}
