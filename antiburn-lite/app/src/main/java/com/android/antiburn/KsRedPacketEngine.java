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
 * v3.8.18 快手「红包」挂件隐藏 —— 按几何特征命中的独立试验引擎。
 *
 * <p><b>用户抓树实证</b>（com.smile.gifmaker，uiautomator 导出）：</p>
 * <pre>
 *   class: android.widget.FrameLayout
 *   resource-id: （空）
 *   size: 243px = 81dp 正方形
 *   position: [0px, 560px]  （贴屏幕左缘；用户明确「贴左贴右都有可能」）
 *   clickable / long-clickable: true
 *   child-count: 1
 *   visible-to-user: true
 * </pre>
 *
 * <p><b>识别口径</b>（只认几何，不用绝对坐标——用户要求贴左贴右都覆盖、且不同机型坐标不同）：</p>
 * <ol>
 *   <li>{@code FrameLayout}（或其子类）容器，有子节点（{@code childCount>=1}）；</li>
 *   <li>无 resource-id（抓树实证为空；有 id 的交互数字 / 导航项一律不碰）；</li>
 *   <li>近正方形：宽高各落在 60~105dp，且 |w-h| 不超过较小边的 18%；</li>
 *   <li>贴左缘或右缘：left ≤ 12dp 或 right ≥ screenW-12dp；</li>
 *   <li>可点击（clickable=true）；</li>
 *   <li>非 TextView、不是播放器 Surface / 导航容器等安全红线区域。</li>
 * </ol>
 *
 * <p>命中后把整棵子树 {@code setVisibility(GONE)}（用户要求「这个节点树下分支全部不显示」），
 * 用 {@link IdentityHashMap} 记原始 visibility，关开关 / 切页 / 宿主重建时逐个还原。
 * 幂等基于「已改 View 是否仍 GONE 且仍挂载」，不成立才重扫，避免每帧全量遍历。</p>
 *
 * <p><b>安全边界</b>：只在 {@link Config#enableKsHideRedPacket} 打开时动手；所有 View 操作
 * try/catch；开关关掉 / 切页 / 进程重载时把可见性全部还原。</p>
 *
 * <p><b>诊断</b>：逐行镜像 {@code REDPACK } 前缀到主日志 antiburn.log（diagForce 跳过开关与
 * 节流），同时写 {@code antiburn_redpacket.log}。区分「几何命中」与「实际 GONE」。</p>
 */
public final class KsRedPacketEngine {

    private static final String TAG = "AbRedPacket";
    private static final String LOG_FILE = "antiburn_redpacket.log";
    private static final int MAX_DEPTH = 40;
    private static final long APPLY_THROTTLE_MS = 300L;

    private static View currentDecor;
    private static View registeredDecor;
    private static android.view.ViewTreeObserver.OnGlobalLayoutListener glListener;
    private static long lastApply = 0;

    /** 上一次已处理的 decor；换页/换 decor 时先还原再重扫。 */
    private static View appliedDecor = null;
    /** 已命中的 View → 原始 visibility（IdentityHashMap：View 不能用 equals 比较）。 */
    private static final Map<View, Integer> touched = new IdentityHashMap<>();

    private KsRedPacketEngine() {
    }

    /** 由 {@link KuaishouHook#init} 在快手进程调用，和主引擎/底部栏引擎各自独立 hook。 */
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
            log("INIT attached");
        } catch (Throwable t) {
            log("hook Activity.onResume failed: " + t);
        }
        // 视频页稳定后 onGlobalLayout 会停止回调；600ms 轻轮询兜底（verify 成立立即 return）。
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

    /** 把唯一全局布局监听迁移到当前页 decor，切页时移除旧监听。 */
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

    /** 主入口：开关关→还原；开→扫全树命中红包挂件 GONE（幂等但可重扫）。 */
    private static void applyNow(View decor, String from) {
        boolean on;
        try {
            Config.reload();
            on = Config.enableKsHideRedPacket;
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
        float d = density(decor);
        if (d <= 0f) {
            return;
        }
        int screenW = decorW;   // 贴边判定用 decor 全宽（即屏幕宽）
        if (appliedDecor != null && appliedDecor != decor) {
            restoreAll();
        }
        // 幂等：所有已改 View 仍挂载且仍 GONE，且仍是当前 decor，就跳过重扫。
        if (appliedDecor == decor && !touched.isEmpty() && verify()) {
            return;
        }
        // 宿主重建了部分 View：清掉已 detach 的旧引用，避免 verify 永远失败反复全量重扫。
        pruneDetached();

        StringBuilder sb = new StringBuilder();
        sb.append("=== APPLY from=").append(from).append(" on=").append(on ? 1 : 0)
                .append(" decor=").append(decorW).append('x').append(decorH)
                .append(" screenW=").append(screenW).append(" d=").append(d)
                .append(" ===\n");

        List<View> all = new ArrayList<>();
        collectAll((ViewGroup) decor, all, 0);
        sb.append("views=").append(all.size()).append('\n');

        // 候选 dump（只记几何命中的，方便用户核对到底遮了谁）
        List<View> hits = new ArrayList<>();
        for (View v : all) {
            if (isRedPacket(v, d, screenW)) {
                hits.add(v);
            }
        }
        sb.append("hits=").append(hits.size()).append('\n');
        for (View v : hits) {
            sb.append("  HIT ").append(desc(v)).append(" geo=").append(geo(v))
                    .append(" click=").append(v.isClickable()).append('\n');
        }

        int gone = 0;
        for (View v : hits) {
            try {
                if (v.getVisibility() == View.GONE) {
                    if (!touched.containsKey(v)) {
                        touched.put(v, v.getVisibility());
                    }
                    continue;
                }
                if (!touched.containsKey(v)) {
                    touched.put(v, v.getVisibility());
                }
                v.setVisibility(View.GONE);
                gone++;
            } catch (Throwable t) {
                sb.append("  GONE FAIL ").append(t).append('\n');
            }
        }
        sb.append("gone=").append(gone).append(" touched=").append(touched.size()).append('\n');
        appliedDecor = decor;
        log(sb.toString());
    }

    /** 几何命中：FrameLayout 容器、无 id、近正方形 60~105dp、贴左右缘、可点击、有子节点。 */
    private static boolean isRedPacket(View v, float d, int screenW) {
        if (v == null || !(v instanceof ViewGroup) || v instanceof android.widget.TextView) {
            return false;
        }
        // 必须是 FrameLayout（含其子类），用户实证 class=android.widget.FrameLayout
        try {
            if (!isFrameLayout(v.getClass())) {
                return false;
            }
        } catch (Throwable ignored) {
            return false;
        }
        try {
            if (getId(v) > 0) {
                return false;   // 抓树实证 resource-id 为空；有 id 的一律不碰
            }
        } catch (Throwable ignored) {
            return false;
        }
        ViewGroup g = (ViewGroup) v;
        if (g.getChildCount() < 1) {
            return false;
        }
        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0) {
            return false;
        }
        float wdp = w / d;
        float hdp = h / d;
        if (wdp < 60f || wdp > 105f || hdp < 60f || hdp > 105f) {
            return false;
        }
        float min = Math.min(wdp, hdp);
        if (Math.abs(wdp - hdp) > min * 0.18f) {
            return false;
        }
        try {
            if (!v.isClickable()) {
                return false;
            }
        } catch (Throwable ignored) {
            return false;
        }
        int[] loc = new int[2];
        try {
            v.getLocationOnScreen(loc);
        } catch (Throwable ignored) {
            return false;
        }
        float leftDp = loc[0] / d;
        float rightDp = (loc[0] + w) / d;
        float screenWDp = screenW / d;
        boolean leftEdge = leftDp <= 12f;
        boolean rightEdge = rightDp >= screenWDp - 12f;
        return leftEdge || rightEdge;
    }

    /** 沿 FrameLayout 继承链判断（android.widget.FrameLayout 及其子类）。 */
    private static boolean isFrameLayout(Class<?> cls) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            if ("android.widget.FrameLayout".equals(c.getName())) {
                return true;
            }
            c = c.getSuperclass();
        }
        return false;
    }

    private static int getId(View v) {
        try {
            return v.getId();
        } catch (Throwable ignored) {
            return View.NO_ID;
        }
    }

    /** 已改 View 是否仍成立（仍挂载 + 仍 GONE）。 */
    private static boolean verify() {
        try {
            for (Map.Entry<View, Integer> e : touched.entrySet()) {
                View v = e.getKey();
                if (v.getParent() == null || v.getVisibility() != View.GONE) {
                    return false;
                }
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 全部还原到原始 visibility。 */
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

    /** 写诊断：独立文件 + 镜像到主日志 antiburn.log。 */
    private static void log(String s) {
        String line = System.currentTimeMillis() + " [redpacket] " + s;
        android.util.Log.i(TAG, s);
        try {
            for (String ln : s.split("\n")) {
                if (!ln.isEmpty()) {
                    XposedInit.diagForce("REDPACK " + ln);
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

    private static float density(View v) {
        try {
            return v.getResources().getDisplayMetrics().density;
        } catch (Throwable ignored) {
            return 0f;
        }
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
            id = getId(v) > 0 ? VideoHideEngine.resName(v) : "0";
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
