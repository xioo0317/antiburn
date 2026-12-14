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
 * v3.8.15「视频画面铺满盖住底部黑条」——快手底部通栏 GONE + 视频画面纵向铺满的<b>独立试验引擎</b>。
 *
 * <p><b>v3.8.14 日志实证</b>（主日志可读 NAVTAB 诊断）：</p>
 * <pre>
 *   BAR FrameLayout id=bottom_bar_container geo=1080x132@(0,2234) kids=7
 *   BAR GONE ok                          ← 整条应用导航已 GONE，按它没反应（用户确认是对的）
 *   SURFACE SurfaceView geo=1256x2234@(-88,0)   ← 22 帧全是 2234，从没变过
 *   FILL lp.height=MATCH_PARENT x26             ← 改 LayoutParams 全部被宿主重算覆盖
 *   ANC#7  milano_container_layout      1080x2366   ← 根内容布局（让出 48px 手势条）
 *   ANC#6  nasa_slide_play_view_pager_layout 1080x2234  ← 播放区：2366 - 132(导航栏)
 * </pre>
 *
 * <p><b>真因</b>：快手把播放区高度硬算成「根内容布局高 - 导航栏高」= 2234。导航栏被 GONE
 * 后它<b>不会按 2366 重算</b>，所以 2234~2366 那 132px 露出父容器黑底，就是用户看到的黑道。
 * 每帧 {@code setLayoutParams(MATCH_PARENT)} 都会被宿主 onMeasure 改回去，这条路已用 26 次
 * 实证走不通。</p>
 *
 * <p><b>本版做法</b>：改<b>绘制变换</b>而非布局参数。</p>
 * <ol>
 *   <li>导航栏 GONE 逻辑（v3.8.14 几何命中 bottom_bar_container）<b>完全保留</b>，用户已确认
 *       「按它没反应是对的」；</li>
 *   <li>取被 GONE 导航栏的 <b>bottom（2366）</b>作目标高度，从画面沿祖先链找<b>最外层</b>
 *       「宽接近全屏、高不足目标」的一层容器（日志里即 ANC#6，1080x2234），
 *       设 {@code pivotY=0} + {@code scaleY=2366/2234≈1.059}；整棵子树（含 SurfaceView）
 *       一起从顶部向下放大，底部正好压到黑条底边，且父层 2366 不裁剪（clipChildren 边界内）；
 *       <b>只设一层</b>，避免父子 scale 叠乘；</li>
 *   <li>绘制变换独立于 LayoutParams，宿主重算 onMeasure 不会重置；若宿主主动改 scaleY，
 *       verify() 每帧校验并重新压制。</li>
 * </ol>
 *
 * <p><b>比例 / letterbox 说明</b>：抓树里 1256x2234 的宽高比 0.5622 ≈ 9:16，是竖屏 9:16
 * 视频按 centerCrop 铺满 2234 后左右各裁 88px，<b>不是</b>上下 letterbox 黑边。本版按
 * 「画面实际尺寸 → 目标高度」动态算 scaleY，与视频比例无关，9:16 / 更长竖屏 / 横屏源
 * 都能各自铺满；日志会 dump 每个主画面的 ratio 并标记明显偏离 9:16 的情况，供后续判断
 * 是否需要单独 hook 播放器缩放类型（kwaiplayerkit scaleType）。</p>
 *
 * <p><b>安全边界</b>：只在 {@link Config#enableKsHideNavMine} 打开时动手；所有 View 操作
 * try/catch；系统手势条由 class=android.view.View、kids=0、id 三重排除；开关关掉 / 切页 /
 * 进程重载时把可见性、LayoutParams、scale/pivot/translation <b>全部还原</b>。</p>
 *
 * <p><b>诊断</b>：逐行镜像 {@code NAVTAB } 前缀到主日志 antiburn.log（diagForce 跳过开关与
 * 节流），同时写 {@code antiburn_navtab.log}。</p>
 */
public final class KsBottomTabEngine {

    private static final String TAG = "AbNavTab";
    private static final String LOG_FILE = "antiburn_navtab.log";
    private static final int MAX_DEPTH = 40;
    private static final long APPLY_THROTTLE_MS = 350L;
    /** 从画面向上找可缩放祖先的层数上限。 */
    private static final int EXPAND_ANCESTORS = 12;
    /** 目标状态种类。 */
    private static final int T_GONE = 0;
    private static final int T_FILL = 1;   // 兼容旧 Snap（本版不再产生）
    private static final int T_SCALE = 2;

    private static View currentDecor;
    private static View registeredDecor;
    private static android.view.ViewTreeObserver.OnGlobalLayoutListener glListener;
    private static long lastApply = 0;

    /** 上一次成功应用到的 decor；为 null 表示当前未应用。 */
    private static View appliedDecor = null;

    /** 改过的 View → 原始状态（IdentityHashMap：View 不能用 equals 比较）。 */
    private static final Map<View, Snap> touched = new IdentityHashMap<>();

    private static final class Snap {
        final int visibility;
        final ViewGroup.LayoutParams lp;
        final int height;
        final int topMargin;
        final int bottomMargin;
        final float pivotY;
        final float scaleX;
        final float scaleY;
        final float translationY;
        /** 目标状态：T_GONE / T_FILL / T_SCALE。 */
        final int target;
        /** T_SCALE 时期望的 scaleY，供 holds 校验宿主是否改回去。 */
        final float wantedScaleY;

        Snap(View v, int target, float wantedScaleY) {
            this.visibility = v.getVisibility();
            this.lp = v.getLayoutParams();
            this.height = lp == null ? 0 : lp.height;
            this.target = target;
            this.wantedScaleY = wantedScaleY;
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                this.topMargin = m.topMargin;
                this.bottomMargin = m.bottomMargin;
            } else {
                this.topMargin = 0;
                this.bottomMargin = 0;
            }
            this.pivotY = v.getPivotY();
            this.scaleX = v.getScaleX();
            this.scaleY = v.getScaleY();
            this.translationY = v.getTranslationY();
        }

        void restore(View v) {
            try {
                v.setPivotY(pivotY);
                v.setScaleX(scaleX);
                v.setScaleY(scaleY);
                v.setTranslationY(translationY);
                if (lp != null) {
                    lp.height = height;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                        m.topMargin = topMargin;
                        m.bottomMargin = bottomMargin;
                    }
                    v.setLayoutParams(lp);
                }
                v.setVisibility(visibility);
            } catch (Throwable ignored) {
            }
        }

        /** 目标状态是否还成立；宿主刷新布局 / 重设变换后返回 false，触发重扫。 */
        boolean holds(View v) {
            try {
                if (v.getParent() == null) {
                    return false;
                }
                if (target == T_GONE) {
                    return v.getVisibility() == View.GONE;
                }
                if (target == T_SCALE) {
                    return Math.abs(v.getScaleY() - wantedScaleY) < 0.002f && v.getPivotY() == 0f;
                }
                ViewGroup.LayoutParams cur = v.getLayoutParams();
                return cur != null && cur.height == ViewGroup.LayoutParams.MATCH_PARENT;
            } catch (Throwable ignored) {
                return false;
            }
        }
    }

    private KsBottomTabEngine() {
    }

    /** 由 {@link KuaishouHook#init} 在快手进程调用，和主引擎各自独立 hook。 */
    static void init(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Activity a = (Activity) param.thisObject;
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
        // v3.8.16：视频页稳定后 View 树不再变化，onGlobalLayout 会停止回调，
        // 而宿主可能悄悄把 bar 设回 VISIBLE / 重置 scale —— 没有触发点就再也没机会压制。
        // 主线程 600ms 轻轮询兜底（verify 成立时立即 return，几乎零开销）。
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

    /** 把唯一全局布局监听迁移到当前页 decor，切页时移除旧监听（避免 Activity 泄漏）。 */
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

    /** 主入口：开关关→还原；开→导航栏 GONE + 画面绘制变换铺满（幂等但可重扫）。 */
    private static void applyNow(View decor, String from) {
        boolean on;
        try {
            Config.reload();
            on = Config.enableKsHideNavMine;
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
        int decorH = decor.getHeight();
        int decorW = decor.getWidth();
        if (decorH <= 0 || decorW <= 0) {
            // 还没布局（onResume 首帧 size=0x0），交给后续 layout 回调。
            return;
        }
        float d = density(decor);
        if (d <= 0f) {
            return;
        }
        if (appliedDecor != null && appliedDecor != decor) {
            restoreAll();
        }
        pruneDetached();
        // 幂等基于「已改过的状态是否仍成立」，而不是当帧有没有产生改动：
        // v3.8.14 用 hit 上锁，bar 被 GONE 后 findBottomBar 因要求 VISIBLE 找不到它，
        // 于是每帧全量重扫 1518 个 View 还写 2000+ 行日志。
        if (appliedDecor == decor && verify()) {
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("=== APPLY from=").append(from).append(" on=").append(on ? 1 : 0)
                .append(" decor=").append(geo(decor))
                .append(" decorH=").append(decorH).append(" decorW=").append(decorW)
                .append(" shPx=").append(screenH(decor)).append(" d=").append(d)
                .append(" ===\n");

        List<View> all = new ArrayList<>();
        collectAll((ViewGroup) decor, all, 0);
        sb.append("views=").append(all.size()).append('\n');
        dumpBottom(all, sb, decorH, decorW, d);
        dumpSurfaces(all, sb, decorH, decorW);

        // ① 底部通栏 GONE —— v3.8.14 已验证有效（bottom_bar_container 1080x132@(0,2234)），
        //    用户确认「按它没反应是对的」，本版完全不动这段逻辑。
        View bar = findBottomBar(all, decorH, decorW, d);
        int barTop = -1;
        int barBottom = -1;
        int barGone = 0;
        if (bar != null) {
            try {
                int[] bl = new int[2];
                bar.getLocationOnScreen(bl);
                barTop = bl[1];
                barBottom = bl[1] + bar.getHeight();
            } catch (Throwable ignored) {
            }
            sb.append("BAR ").append(desc(bar)).append(" cls=").append(bar.getClass().getName())
                    .append(" geo=").append(geo(bar)).append(" kids=")
                    .append(((ViewGroup) bar).getChildCount())
                    .append(" top=").append(barTop).append(" bottom=").append(barBottom).append('\n');
            snap(bar, T_GONE, 0f);
            try {
                bar.setVisibility(View.GONE);
                barGone = 1;
                sb.append("BAR GONE ok\n");
            } catch (Throwable t) {
                sb.append("BAR GONE failed: ").append(t).append('\n');
            }
        } else {
            sb.append("BAR none (主窗口内未找到贴底通栏)\n");
        }

        // 目标高度 = 黑条底边（2366），它是根内容布局底、手势条顶；
        // 只有命中的确实是贴底通栏时才采用，否则退到 decor 满高。
        int targetH = decorH;
        if (barBottom > 0 && barTop >= decorH * 0.88f && barBottom <= decorH * 1.02f) {
            targetH = barBottom;
        } else if (bar == null) {
            // 重扫时导航栏已 GONE，findBottomBar 因要求 VISIBLE 找不到它：从已记录的
            // GONE 层复用同一个黑条底边，避免目标高度在 2366 与 2414 之间跳变。
            for (Map.Entry<View, Snap> e : touched.entrySet()) {
                if (e.getValue().target != T_GONE) {
                    continue;
                }
                try {
                    int[] bl = new int[2];
                    e.getKey().getLocationOnScreen(bl);
                    int bb = bl[1] + e.getKey().getHeight();
                    if (bb > 0 && bl[1] >= decorH * 0.88f && bb <= decorH * 1.02f) {
                        targetH = bb;
                    }
                } catch (Throwable ignored) {
                }
                break;
            }
        }
        sb.append("targetH=").append(targetH).append(" (黑条底边 / decor 满高兜底)\n");

        // ② 视频画面铺满：绘制变换 scaleY，只选最外层一层容器，整棵子树一起放大。
        int scaled = 0;
        int surfaceN = 0;
        for (View s : all) {
            if (!isMainSurface(s, decorH, decorW) || !onScreen(s, decorH, decorW)) {
                continue;
            }
            surfaceN++;
            float ratio = s.getHeight() > 0 ? (float) s.getWidth() / (float) s.getHeight() : 0f;
            sb.append("  SURFACE ").append(desc(s)).append(" geo=").append(geo(s))
                    .append(" ratio=").append(Math.round(ratio * 10000) / 10000f)
                    .append(" (9:16=0.5625)")
                    .append(ratio < 0.45f || ratio > 0.78f ? " [非9:16, 留意letterbox/裁切]" : "")
                    .append('\n');
            View root = outermostShrunk(s, decor, targetH, decorH, decorW);
            if (root == null) {
                sb.append("    SCALE none (祖先都已够高)\n");
                continue;
            }
            int h = root.getHeight();
            if (h <= 0) {
                continue;
            }
            float want = (float) targetH / (float) h;
            if (want <= 1.002f) {
                sb.append("    SCALE skip want=").append(want).append('\n');
                continue;
            }
            snap(root, T_SCALE, want);
            try {
                root.setPivotY(0f);
                root.setScaleY(want);
                scaled++;
                sb.append("    SCALE root=").append(desc(root))
                        .append(" h=").append(h).append(" targetH=").append(targetH)
                        .append(" scaleY=").append(Math.round(want * 10000) / 10000f)
                        .append(" pivotY=0 (整棵子树一起放大)\n");
            } catch (Throwable t) {
                sb.append("    SCALE failed: ").append(t).append('\n');
            }
        }
        sb.append("surfaces=").append(surfaceN).append('\n');

        // v3.8.16 兜底：主路径靠「主画面尺寸 + 在屏内」找缩放根，采样恰好落在
        // ViewPager 滑动动画帧时会全部落空（surfaces=0）。改用快手稳定的 resource-id
        // 直接锚定最外层播放容器 nasa_slide_play_view_pager_layout（日志里 1080x2234）。
        if (scaled == 0) {
            View byId = findScaleRootById(all, targetH, decorH, decorW, sb);
            if (byId != null && byId.getHeight() > 0) {
                float want = (float) targetH / (float) byId.getHeight();
                if (want > 1.002f) {
                    snap(byId, T_SCALE, want);
                    try {
                        byId.setPivotY(0f);
                        byId.setScaleY(want);
                        scaled++;
                        sb.append("    SCALE-BYID root=").append(desc(byId))
                                .append(" h=").append(byId.getHeight())
                                .append(" targetH=").append(targetH)
                                .append(" scaleY=").append(Math.round(want * 10000) / 10000f)
                                .append(" pivotY=0\n");
                    } catch (Throwable t) {
                        sb.append("    SCALE-BYID failed: ").append(t).append('\n');
                    }
                }
            }
        }

        boolean hit = barGone > 0 || scaled > 0;
        if (hit) {
            appliedDecor = decor;
        }
        sb.append("RESULT hit=").append(hit ? 1 : 0)
                .append(" barGone=").append(barGone)
                .append(" scaled=").append(scaled)
                .append(" targetH=").append(targetH).append('\n');
        log(sb.toString());
    }

    /** 全树收集 View（含 ViewGroup）。 */
    private static void collectAll(ViewGroup g, List<View> out, int depth) {
        if (g == null || depth > MAX_DEPTH || out.size() >= 1500) {
            return;
        }
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c == null) {
                continue;
            }
            out.add(c);
            if (c instanceof ViewGroup) {
                collectAll((ViewGroup) c, out, depth + 1);
            }
        }
    }

    /** 视频画面节点。 */
    private static boolean isSurface(View v) {
        if (v == null) {
            return false;
        }
        if (v instanceof android.view.TextureView || v instanceof android.view.SurfaceView
                || v instanceof android.widget.VideoView) {
            return true;
        }
        String n = v.getClass().getName();
        return n.contains("TextureView") || n.contains("SurfaceView") || n.contains("VideoView")
                || n.contains("GLTextureView");
    }

    /** 主播放画面：尺寸合理、接近屏高；排除 150x16777198 / 0x0 这类占位与代理 View。 */
    private static boolean isMainSurface(View v, int decorH, int decorW) {
        if (!isSurface(v)) {
            return false;
        }
        int w = v.getWidth();
        int h = v.getHeight();
        return h >= decorH * 0.5f && h <= decorH * 1.3f
                && w >= decorW * 0.6f && w <= decorW * 2f;
    }

    /** 跳过 ViewPager 预加载的离屏页（真机日志里 y=2234 / x=14213 那一批）。 */
    private static boolean onScreen(View v, int decorH, int decorW) {
        try {
            int[] l = new int[2];
            v.getLocationOnScreen(l);
            return l[1] > -decorH * 0.5f && l[1] < decorH * 0.6f
                    && l[0] > -decorW && l[0] < decorW * 1.5f;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 沿画面祖先链取<b>最外层</b>「宽接近全屏、高度不足目标、在屏内」的一层容器。
     * 只返回一层，避免父子 scale 叠乘；父层（2366）高于目标，不会裁剪放大后的画面。
     */
    private static View outermostShrunk(View s, View decor, int targetH, int decorH, int decorW) {
        View best = null;
        View cur = s.getParent() instanceof View ? (View) s.getParent() : null;
        int depth = 0;
        while (cur != null && cur != decor && depth < EXPAND_ANCESTORS) {
            try {
                if (cur instanceof ViewGroup
                        && cur.getWidth() >= decorW * 0.85f
                        && cur.getHeight() >= decorH * 0.5f
                        && cur.getHeight() < targetH - 4
                        && onScreen(cur, decorH, decorW)) {
                    best = cur;
                }
            } catch (Throwable ignored) {
            }
            cur = cur.getParent() instanceof View ? (View) cur.getParent() : null;
            depth++;
        }
        return best;
    }

    /**
     * 底部通栏：贴底、全宽、高 10~90dp、child 2~8、非纯 View、非系统条 id。
     * 系统手势条 navigationBarBackground 是 android.view.View、kids=0、16dp，三重排除。
     * v3.8.14 已验证能命中 bottom_bar_container，本版不改。
     */
    private static View findBottomBar(List<View> all, int decorH, int decorW, float d) {
        View best = null;
        int bestKids = -1;
        for (View v : all) {
            if (!isBottomBar(v, decorH, decorW, d)) {
                continue;
            }
            int k = ((ViewGroup) v).getChildCount();
            if (k > bestKids) {
                bestKids = k;
                best = v;
            }
        }
        return best;
    }

    private static boolean isBottomBar(View v, int decorH, int decorW, float d) {
        try {
            if (v == null || !(v instanceof ViewGroup) || v.getVisibility() != View.VISIBLE) {
                return false;
            }
            ViewGroup g = (ViewGroup) v;
            int kids = g.getChildCount();
            if (kids < 2 || kids > 8) {
                return false;
            }
            if ("android.view.View".equals(v.getClass().getName())) {
                return false;
            }
            String id = v.getId() > 0 ? VideoHideEngine.resName(v) : "";
            if (id.contains("navigationBarBackground") || id.contains("statusBarBackground")) {
                return false;
            }
            float hdp = g.getHeight() / d;
            if (hdp < 10f || hdp > 90f || g.getWidth() < decorW * 0.85f) {
                return false;
            }
            int[] loc = new int[2];
            g.getLocationOnScreen(loc);
            int bottom = loc[1] + g.getHeight();
            return loc[1] >= decorH * 0.80f && bottom >= decorH * 0.88f && bottom <= decorH * 1.02f;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** dump 主窗口内所有底部 ViewGroup 候选，带 bar? 判定，便于下轮直接看命中失败原因。 */
    private static void dumpBottom(List<View> all, StringBuilder sb, int decorH, int decorW, float d) {
        int n = 0;
        for (View v : all) {
            if (!(v instanceof ViewGroup) || v.getWidth() <= 0 || v.getHeight() <= 0) {
                continue;
            }
            int[] l = new int[2];
            try {
                v.getLocationOnScreen(l);
            } catch (Throwable ignored) {
                continue;
            }
            if (l[1] < decorH * 0.70f || v.getWidth() < decorW * 0.60f) {
                continue;
            }
            sb.append("  BOT#").append(n++).append(' ').append(desc(v))
                    .append(" cls=").append(v.getClass().getName())
                    .append(" geo=").append(geo(v))
                    .append(" kids=").append(((ViewGroup) v).getChildCount())
                    .append(" bar?=").append(isBottomBar(v, decorH, decorW, d) ? 1 : 0)
                    .append(" vis=").append(v.getVisibility())
                    .append('\n');
        }
        sb.append("botCand=").append(n).append('\n');
    }

    /**
     * v3.8.16：dump <b>所有</b> isSurface 候选及被过滤原因。
     * v3.8.15 只输出 surfaces=0，无法区分「树里根本没有画面」与「被尺寸/位置条件筛掉」。
     */
    private static void dumpSurfaces(List<View> all, StringBuilder sb, int decorH, int decorW) {
        int n = 0;
        for (View v : all) {
            if (!isSurface(v) || n >= 24) {
                if (n >= 24) {
                    break;
                }
                continue;
            }
            float ratio = v.getHeight() > 0 ? (float) v.getWidth() / (float) v.getHeight() : 0f;
            sb.append("  SFC#").append(n++).append(' ').append(desc(v))
                    .append(" geo=").append(geo(v))
                    .append(" main?=").append(isMainSurface(v, decorH, decorW) ? 1 : 0)
                    .append(" scr?=").append(onScreen(v, decorH, decorW) ? 1 : 0)
                    .append(" ratio=").append(Math.round(ratio * 10000) / 10000f)
                    .append('\n');
        }
        sb.append("sfcCand=").append(n).append('\n');
    }

    /**
     * 按快手稳定 resource-id 找最外层播放容器作缩放根；只返回一层，避免 scale 叠乘。
     * 优先级与日志中的祖先链一致：nasa_slide_play_view_pager_layout(2234) →
     * texture_view_frame → slide_playerkit_view。
     */
    private static View findScaleRootById(List<View> all, int targetH, int decorH, int decorW,
                                         StringBuilder sb) {
        String[] keys = {"nasa_slide_play_view_pager_layout", "texture_view_frame",
                "slide_playerkit_view"};
        for (String key : keys) {
            View best = null;
            int bestH = -1;
            for (View v : all) {
                if (!(v instanceof ViewGroup) || v.getId() <= 0) {
                    continue;
                }
                String id;
                try {
                    id = VideoHideEngine.resName(v);
                } catch (Throwable ignored) {
                    continue;
                }
                if (!id.contains(key)) {
                    continue;
                }
                int h = v.getHeight();
                if (h > bestH && h >= decorH * 0.5f && h < targetH - 4
                        && v.getWidth() >= decorW * 0.85f && onScreen(v, decorH, decorW)) {
                    bestH = h;
                    best = v;
                }
            }
            if (best != null) {
                sb.append("  ID-ROOT key=").append(key).append(' ').append(desc(best))
                        .append(" geo=").append(geo(best)).append('\n');
                return best;
            }
        }
        return null;
    }

    /** 记录原始状态（只记第一次）。 */
    private static void snap(View v, int target, float wantedScaleY) {
        try {
            if (!touched.containsKey(v)) {
                touched.put(v, new Snap(v, target, wantedScaleY));
            }
        } catch (Throwable ignored) {
        }
    }

    /** 清掉已被宿主从 View 树摘掉的旧记录，避免重扫时 touched 无限累积。 */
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

    /**
     * 目标状态是否全部还成立；宿主刷新布局 / 重设变换后返回 false，触发重扫。
     *
     * <p>v3.8.16 关键修复：还必须已有<b>生效的 T_SCALE 记录</b>才算完成。
     * v3.8.15 在视频页加载前的空扫描（surfaces=0）里只 GONE 了导航栏就上了锁，
     * 此后 verify 恒 true、onGlobalLayout 又不再回调，用户滑进视频页后画面出现
     * 也再没有机会应用 scaleY —— 这是「黑条依旧」的时序根因。</p>
     */
    private static boolean verify() {
        if (touched.isEmpty()) {
            return false;
        }
        try {
            boolean hasScale = false;
            for (Map.Entry<View, Snap> e : touched.entrySet()) {
                if (!e.getValue().holds(e.getKey())) {
                    return false;
                }
                if (e.getValue().target == T_SCALE) {
                    hasScale = true;
                }
            }
            return hasScale;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 全部还原。 */
    private static void restoreAll() {
        try {
            for (Map.Entry<View, Snap> e : touched.entrySet()) {
                e.getValue().restore(e.getKey());
            }
        } catch (Throwable ignored) {
        } finally {
            touched.clear();
            appliedDecor = null;
            log("RESTORE all");
        }
    }

    /** 写诊断：独立文件 + 镜像到主日志 antiburn.log。 */
    private static void log(String s) {
        String line = System.currentTimeMillis() + " [navtab] " + s;
        android.util.Log.i(TAG, s);
        try {
            for (String ln : s.split("\n")) {
                if (!ln.isEmpty()) {
                    XposedInit.diagForce("NAVTAB " + ln);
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

    private static int screenW(View v) {
        try {
            android.util.DisplayMetrics dm = v.getResources().getDisplayMetrics();
            return Math.min(dm.widthPixels, dm.heightPixels);
        } catch (Throwable ignored) {
            return v.getWidth();
        }
    }

    private static int screenH(View v) {
        try {
            android.util.DisplayMetrics dm = v.getResources().getDisplayMetrics();
            return Math.max(dm.widthPixels, dm.heightPixels);
        } catch (Throwable ignored) {
            return v.getHeight();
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
            id = v.getId() > 0 ? VideoHideEngine.resName(v) : "0";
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
