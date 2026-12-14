package com.android.antiburn;

import android.app.Activity;
import android.content.res.Resources;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.android.antiburn.compat.XC_MethodHook;
import com.android.antiburn.compat.XposedHelpers;
import com.android.antiburn.compat.callbacks.XC_LoadPackage;

/**
 * v3.8.17 通用节点树导出器 —— 六目标 App 全覆盖，写 {@code <应用拼名>.log}。
 *
 * <p>取代旧 {@link VideoAppProbe} 的「只对快手 / B站 + 需开诊断日志 + 30 秒一次」限制：
 * 调试期目标是「用户不再手动抓树，直接指出想隐藏的地方」，因此本导出器：</p>
 * <ul>
 *   <li><b>常开</b>：不看 {@link Config#enableLog}，由编译期 {@link #TREE_DUMP_ENABLED} 控制，
 *       调试结束改 false 即全量停用；</li>
 *   <li><b>六 App 全覆盖</b>：抖音 / 快手 / B站 / 红果短剧 / 火龙漫剧 / 红果免费漫剧，
 *       文件名由 {@link VideoApps#treeLogName(String)} 统一给出（douyin/kuaishou/bilibili/
 *       hongguoduanju/huolong/hongguomianju.log）；</li>
 *   <li><b>页面随动</b>：onResume + 全局布局变化都触发，按 {@link #DUMP_INTERVAL_MS} 节流，
 *       保证用户切到目标页后 ≈1 秒内拿到该页最新树；</li>
 *   <li><b>调试友好</b>：每个节点带序号 / 层级缩进 / 类名 / id 名 + 十六进制 / 屏幕坐标 /
 *       尺寸 / visibility / alpha / shown / clickable / 子节点数 / text / contentDescription，
 *       用户「指出哪里要隐藏」时可凭屏幕位置或文案精确定位到节点。</li>
 * </ul>
 *
 * <p>全程只读：不 setAlpha / setVisibility / setX / setY，不改任何 View 属性；
 * 所有回调 catch (Throwable)，异常绝不冒到宿主主线程（v2.6.4 安全模式教训）。</p>
 */
public final class ViewTreeDumper {

    private static final String TAG = XposedInit.TAG + "TREE";

    /** 调试期总开关：true=六 App 常开导出；隐藏调试完成、恢复周期显隐时一道改 false。 */
    private static final boolean TREE_DUMP_ENABLED = true;

    /** 遍历深度上限：防御 Compose 深层嵌套导致栈溢出 */
    private static final int MAX_DEPTH = 30;
    /** 单次 dump 节点上限：既要看全又要防止撑爆字符串 / 上传额度 */
    private static final int MAX_NODES = 1500;
    /** 单个文本值截断长度 */
    private static final int MAX_TEXT = 80;
    /** dump 节流：一次页面停留 / 布局抖动最多约 1.2 秒写一次 */
    private static final long DUMP_INTERVAL_MS = 1_200L;

    private static volatile long lastDumpAt = 0L;
    /** 上一次写盘的树哈希：静止页不重复 fork su 写盘，只有树真的变了才落文件 */
    private static volatile int lastWrittenHash = Integer.MIN_VALUE;
    /** 每进程只挂一次（handleLoadPackage 可能同一进程回调多次） */
    private static volatile boolean attached = false;
    /** 本进程唯一的日志文件名（应用拼名.log） */
    private static volatile String logName = null;
    /** 本进程包名，写入 dump 头便于核对注入的是哪个包 */
    private static volatile String selfPkg = null;
    /** 本进程当前前台页类名，写入 dump 头便于定位是哪个页面 */
    private static volatile String currentAct = null;
    /** 本进程当前前台页 decor，供全局布局监听复用 */
    private static volatile View currentDecor = null;
    private static volatile View boundDecor = null;
    private static volatile ViewTreeObserverHolder holder = null;

    private ViewTreeDumper() {
    }

    /**
     * 在所有目标 App 进程挂载导出器。
     *
     * @param lpparam 目标进程信息
     * @return 是否挂载（非目标 / 调试关闭返回 false）
     */
    static boolean init(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!TREE_DUMP_ENABLED) {
            return false;
        }
        final String name = VideoApps.treeLogName(lpparam.packageName);
        if (name == null) {
            return false;
        }
        logName = name;
        selfPkg = lpparam.packageName;
        XposedInit.diagForce("TREEDUMP ATTACH label=" + name + " pkg=" + lpparam.packageName
                + " proc=" + lpparam.processName + " -> " + name + ".log");
        if (attached) {
            return true;
        }
        attached = true;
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
                        currentAct = a.getClass().getName();
                        rebind(decor);
                        requestDump(decor, currentAct);
                    } catch (Throwable t) {
                        Log.e(TAG, "onResume failed", t);
                    }
                }
            });
        } catch (Throwable t) {
            Log.e(TAG, "hook onResume failed", t);
            XposedInit.diagForce("TREEDUMP HOOK FAIL: " + Log.getStackTraceString(t));
        }
        return true;
    }

    /** 全局布局变化 → 随动再导一次；单例监听，跟随前台 decor 迁移，避免累积泄露。 */
    private static void rebind(View decor) {
        if (decor == null || decor == boundDecor) {
            return;
        }
        try {
            if (holder != null && boundDecor != null) {
                boundDecor.getViewTreeObserver().removeOnGlobalLayoutListener(holder.listener);
            }
        } catch (Throwable ignored) {
        }
        holder = new ViewTreeObserverHolder();
        try {
            decor.getViewTreeObserver().addOnGlobalLayoutListener(holder.listener);
            boundDecor = decor;
        } catch (Throwable ignored) {
        }
    }

    /** 布局变化时补一次 dump（节流内部判定）；只观察，不改 View。 */
    private static final class ViewTreeObserverHolder {
        final android.view.ViewTreeObserver.OnGlobalLayoutListener listener =
                new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        try {
                            View d = currentDecor;
                            if (d != null) {
                                requestDump(d, currentAct);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                };
    }

    /** 节流 + 下一帧再取坐标：onResume 时 View 尚未 layout，getWidth/getLocation 全为 0。 */
    private static void requestDump(final View root, final String actClass) {
        if (root == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastDumpAt < DUMP_INTERVAL_MS) {
            return;
        }
        lastDumpAt = now;
        try {
            root.post(() -> {
                try {
                    dump(root, actClass);
                } catch (Throwable t) {
                    Log.e(TAG, "dump failed", t);
                    XposedInit.diag("TREEDUMP FAIL: " + Log.getStackTraceString(t));
                }
            });
        } catch (Throwable t) {
            try {
                dump(root, actClass);
            } catch (Throwable ignored) {
            }
        }
    }

    /** 导出整棵 View 树到 {@code <拼名>.log}（覆盖写，保留最新页）。 */
    private static void dump(View root, String actClass) {
        if (root == null) {
            return;
        }
        String label = logName;
        if (label == null) {
            return;
        }
        StringBuilder sb = new StringBuilder(32 * 1024);
        sb.append("TREE label=").append(label)
                .append(" ts=").append(System.currentTimeMillis())
                .append(" pkg=").append(selfPkg == null ? "-" : selfPkg)
                .append(" act=").append(TextUtils.isEmpty(actClass) ? "-" : actClass)
                .append(" ver=").append(BuildConfig.VERSION_NAME)
                .append("\n");
        int sw = 0;
        int sh = 0;
        try {
            sw = root.getWidth();
            sh = root.getHeight();
        } catch (Throwable ignored) {
        }
        sb.append("screen=").append(sw).append('x').append(sh).append('\n');
        int[] rootLoc = new int[2];
        try {
            root.getLocationOnScreen(rootLoc);
        } catch (Throwable ignored) {
        }
        int[] counter = {0};
        walk(root, rootLoc[0], rootLoc[1], 0, sb, counter);
        sb.append("TOTAL nodes=").append(counter[0])
                .append(" truncated=").append(counter[0] >= MAX_NODES).append('\n');

        String text = sb.toString();
        // 首行含时间戳，整体 hash 每次都变；只对「树正文」（第二行起）算 hash，
        // 静止页不重复 fork su 写盘，只有结构 / 文案真变了才落文件。
        int bodyStart = text.indexOf('\n');
        String body = bodyStart >= 0 ? text.substring(bodyStart + 1) : text;
        int hash = body.hashCode();
        if (hash == lastWrittenHash) {
            return;
        }
        boolean ok = XposedInit.writeTreeFile(label + ".log", text);
        if (ok) {
            lastWrittenHash = hash;
        }
        XposedInit.diag("TREEDUMP " + label + " nodes=" + counter[0]
                + " chars=" + text.length() + " written=" + ok + " file=" + label + ".log");
        if (!ok) {
            Log.w(TAG, "tree dump write failed: " + label);
        }
    }

    /**
     * 递归遍历，只读属性。序号 {@code #n} 全局递增，用户报「第 n 个节点」即可定位；
     * 缩进表示层级；id 同时给资源名与十六进制，兼顾有 / 无资源名的动态 id。
     */
    private static void walk(View v, int parentScreenX, int parentScreenY,
                             int depth, StringBuilder sb, int[] counter) {
        if (v == null || depth > MAX_DEPTH || counter[0] >= MAX_NODES) {
            return;
        }
        counter[0]++;
        int idx = counter[0];
        for (int i = 0; i < depth; i++) {
            sb.append("  ");
        }
        int id = View.NO_ID;
        try {
            id = v.getId();
        } catch (Throwable ignored) {
        }
        String idName = idName(v, id);

        int[] loc = new int[2];
        try {
            v.getLocationOnScreen(loc);
        } catch (Throwable ignored) {
            loc[0] = parentScreenX + v.getLeft();
            loc[1] = parentScreenY + v.getTop();
        }
        String txt = "";
        String desc = "";
        try {
            if (v instanceof TextView) {
                txt = clamp(String.valueOf(((TextView) v).getText()));
            }
        } catch (Throwable ignored) {
        }
        try {
            CharSequence cd = v.getContentDescription();
            if (cd != null) {
                desc = clamp(cd.toString());
            }
        } catch (Throwable ignored) {
        }
        boolean shown = false;
        try {
            shown = v.isShown();
        } catch (Throwable ignored) {
        }

        sb.append('#').append(idx).append(' ').append(v.getClass().getName())
                .append(" id=").append(idName)
                .append(" hex=").append(Integer.toHexString(id))
                .append(" scr=(").append(loc[0]).append(',').append(loc[1]).append(')')
                .append(" size=").append(v.getWidth()).append('x').append(v.getHeight())
                .append(" vis=").append(v.getVisibility())
                .append(" shown=").append(shown ? 1 : 0)
                .append(" alpha=").append(v.getAlpha())
                .append(" click=").append(v.isClickable())
                .append(" ch=").append(v instanceof ViewGroup ? ((ViewGroup) v).getChildCount() : 0);
        if (!TextUtils.isEmpty(txt)) {
            sb.append(" text=").append(txt);
        }
        if (!TextUtils.isEmpty(desc)) {
            sb.append(" desc=").append(desc);
        }
        sb.append('\n');

        if (!(v instanceof ViewGroup)) {
            return;
        }
        // 不递归 GONE 子树（不绘制），省节点预算；INVISIBLE / alpha0 仍收录，
        // 便于用户指出「想隐藏」的控件即使当前已被隐藏也能被定位。
        if (v.getVisibility() == View.GONE) {
            return;
        }
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount() && counter[0] < MAX_NODES; i++) {
            try {
                walk(g.getChildAt(i), loc[0], loc[1], depth + 1, sb, counter);
            } catch (Throwable t) {
                sb.append("  <child-error ").append(t.getClass().getSimpleName()).append(">\n");
            }
        }
    }

    private static String idName(View v, int id) {
        if (id == View.NO_ID || id <= 0) {
            return "-";
        }
        try {
            Resources r = v.getResources();
            if (r != null) {
                return r.getResourceEntryName(id);
            }
        } catch (Throwable ignored) {
        }
        return "0x" + Integer.toHexString(id);
    }

    private static String clamp(String s) {
        if (s == null) {
            return "";
        }
        String one = s.replace('\n', ' ').replace('\r', ' ').trim();
        return one.length() > MAX_TEXT ? one.substring(0, MAX_TEXT) + "…" : one;
    }
}
