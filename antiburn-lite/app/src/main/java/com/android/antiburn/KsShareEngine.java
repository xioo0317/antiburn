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
 * v3.8.19 快手「互动按钮」隐藏 —— 按 resource-id 精确命中的表驱动独立引擎。
 *
 * <p><b>v3.8.21 修复「时好时坏」</b>：旧版用「touched 里的旧 View 仍 GONE」当幂等锁，
 * 快手单 Activity + ViewPager 多页结构下滑到新页时，新出现一个 VISIBLE 的同 id 容器，
 * 而旧页缓存里的那个仍挂载且 GONE，幂等锁误判「已处理」跳过重扫 → 新页漏隐藏。
 * 改为<b>每次都扫当前整棵树</b>，只处理 VISIBLE 的目标；touched 仅用于还原，不再当锁。
 * 主因是幂等锁，加载/配置刷新时序只是放大因素。</p>
 *
 * <p><b>v3.8.20 改为隐藏整套右侧操作栏的根容器</b>：用户先前逐个提供 forward/collect/
 * comment/like_button 四个子按钮，现给出它们的共同父容器，一次隐藏右侧全部（含点赞 / 评论 /
 * 收藏 / 分享 / 私聊 / 作者头像）。只留根容器 id，四个子 id 全部撤掉——否则父容器 GONE 后
 * 子节点遍历不到，留着也是死配置。</p>
 *
 * <p><b>用户抓树实证</b>（com.smile.gifmaker，uiautomator 导出）：</p>
 * <pre>
 *  右侧操作栏根容器：class=android.widget.LinearLayout
 *              id=com.smile.gifmaker:id/group_right_action_bar_root_layout
 *              302x1184px(约101x395dp)  position=[778,1012]  child-count=7  clickable=false
 *              → 七个子节点即点赞/评论/收藏/分享/私聊/头像等互动入口，整条 GONE 全消失
 * </pre>
 *
 * <p><b>识别口径</b>：只认 resource-id 精确匹配（{@link VideoHideEngine#resName(View)} 返回的
 * entry name），不认坐标 / 宽高 / content-desc 里的数字——这些都是变量。命中父容器后把
 * <b>整棵子树 GONE</b>（用户要求「父结点隐藏包括父结点下的子结点」）。子 View 无需单独处理：
 * 父容器 GONE 后整棵子树都不可见。</p>
 *
 * <p><b>扩展</b>：需要隐藏其它整块时只在 {@link #TARGET_IDS} 加一行 id，配置链路 / 设置页
 * 开关都不动（同一个 {@link Config#enableKsHideShare} 开关统一控制这一组）。</p>
 *
 * <p><b>安全边界</b>：只在开关打开时动手；所有 View 操作 try/catch；开关关掉 / 切页 / 宿主
 * 重建时把可见性全部还原。用 {@link IdentityHashMap} 记原始 visibility，幂等基于「已改 View
 * 仍挂载且仍 GONE」。</p>
 *
 * <p><b>诊断</b>：镜像 {@code SHARE } 前缀到主日志 antiburn.log（diagForce 跳过开关与节流），
 * 同时写 {@code antiburn_share.log}，记录命中 id / desc / 几何，方便用户核对遮了谁。</p>
 */
public final class KsShareEngine {

    private static final String TAG = "AbShare";
    private static final String LOG_FILE = "antiburn_share.log";
    private static final int MAX_DEPTH = 40;
    private static final long APPLY_THROTTLE_MS = 300L;

    /** 要隐藏的父容器 resource-id entry name（getResourceEntryName 口径，不含包名）。 */
    private static final String[] TARGET_IDS = {
            // v3.8.20：右侧操作栏根容器（LinearLayout, child-count=7）——点赞/评论/收藏/分享/
            // 私聊/头像整条一起 GONE。取代之前逐个列的 forward/collect/comment/like_button。
            "group_right_action_bar_root_layout",
            // 后续用户再给其它整块时，在此追加 id 即可。
    };

    private static View currentDecor;
    private static View registeredDecor;
    private static android.view.ViewTreeObserver.OnGlobalLayoutListener glListener;
    private static long lastApply = 0;
    /** 低频诊断节流：树上无可见目标时不每次都写盘，避免 600ms 一次刷爆日志。 */
    private static long lastScanLog = 0;

    /** 上一次已处理的 decor；换页/换 decor 时先还原再重扫。 */
    private static View appliedDecor = null;
    /** 已命中的父容器 → 原始 visibility（IdentityHashMap：View 不能用 equals 比较）。 */
    private static final Map<View, Integer> touched = new IdentityHashMap<>();

    private KsShareEngine() {
    }

    /** 由 {@link KuaishouHook#init} 在快手进程调用，和主引擎/其它试验引擎各自独立 hook。 */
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

    /** 主入口：开关关→还原；开→扫全树命中目标 id 整棵子树 GONE（幂等但可重扫）。 */
    private static void applyNow(View decor, String from) {
        boolean on;
        try {
            Config.reload();
            on = Config.enableKsHideShare;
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
        // 清掉宿主重建后已 detach 的旧引用（保留 touched 仅用于还原，不再当幂等锁）。
        pruneDetached();

        // v3.8.21 关键修复：每次都扫当前整棵树，不再用「touched 里的旧 View 仍 GONE」跳过。
        // 快手是单 Activity + ViewPager 多页结构，滑到新页会出现一个全新的、VISIBLE 的同 id
        // 容器；旧页那个仍挂在主树缓存里保持 GONE。旧 verify() 只认旧 View、不认新 View，
        // 会误判「已处理」而 return，导致新页漏隐藏——这就是「时好时坏」的根因。
        List<View> all = new ArrayList<>();
        collectAll((ViewGroup) decor, all, 0);

        // 候选：当前树上所有 id 命中的容器
        List<View> hits = new ArrayList<>();
        for (View v : all) {
            if (isTarget(v)) {
                hits.add(v);
            }
        }
        // 只处理仍 VISIBLE 的；已 GONE 且已在 touched 的直接跳过，避免每帧重复 setVisibility。
        int needGone = 0;
        for (View v : hits) {
            if (v.getVisibility() != View.GONE) {
                needGone++;
            }
        }
        // 无可处理项：低频记一条扫描摘要（区分「没扫到 id」和「已全部隐藏」），不刷盘。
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
                continue;   // 已隐藏（可能本轮刚 GONE，或旧页缓存里保持 GONE 的那个）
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

    /** id 精确命中入口：父容器 resource-id entry name 在目标表里。 */
    private static boolean isTarget(View v) {
        if (v == null) {
            return false;
        }
        try {
            String id = VideoHideEngine.resName(v);
            if (id == null || id.startsWith("#") || "0".equals(id)) {
                return false;   // 无语义名 / 动态 id 不认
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
        String line = System.currentTimeMillis() + " [share] " + s;
        android.util.Log.i(TAG, s);
        try {
            for (String ln : s.split("\n")) {
                if (!ln.isEmpty()) {
                    XposedInit.diagForce("SHARE " + ln);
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
            float d = v.getResources().getDisplayMetrics().density;
            return v.getWidth() + "x" + v.getHeight() + "@(" + l[0] + "," + l[1] + ")"
                    + " desc=" + descOf(v);
        } catch (Throwable t) {
            return "err";
        }
    }

    /** 带 content-desc 的描述，便于用户确认命中的是分享还是收藏。 */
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
        return v.getClass().getSimpleName() + " id=" + id + " desc=" + descOf(v);
    }

    private static String descOf(View v) {
        try {
            CharSequence c = v.getContentDescription();
            return c == null ? "-" : String.valueOf(c);
        } catch (Throwable ignored) {
            return "?";
        }
    }

    private static String shortName(String cn) {
        int i = cn.lastIndexOf('.');
        return i >= 0 ? cn.substring(i + 1) : cn;
    }
}
