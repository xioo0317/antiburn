package com.android.antiburn;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.android.antiburn.compat.callbacks.XC_LoadPackage;

import java.util.List;

/**
 * 快手专属入口与规则（v3.7.8 文件拆分，「App 拼音 + Hook.java」命名）。
 *
 * <p>快手不再寄生在 DouyinHook.java 里：本文件是快手被注入时的唯一入口，
 * 也是快手专属 id 白名单、形态校验、收集规则的归属地。共用的几何识别 /
 * 周期相位 / 悬浮球 / 诊断 / 隐藏施加仍在 {@link VideoHideEngine} 一份，
 * 引擎按 VideoApps.Kind 一次性读到本文件的规则，不在主链路散落 isKuaishou 判断。</p>
 *
 * <p>锚点来自用户抓树实证（快手 com.smile.gifmaker）：</p>
 * <ul>
 *   <li>作品介绍：{@code element_caption_label}，TextView，屏幕底部 y≈643~700dp，
 *       text 与宽度随视频变化，故只认 id 不认文本；</li>
 *   <li>点赞：{@code like_icon}，android.view.View，54×54dp，贴右缘 x≈301dp，
 *       text 空、clickable=false，是纯图标不是互动数字。</li>
 * </ul>
 *
 * <p>两个锚点都是快手自定义 id、语义明确，与点赞/评论/收藏的互动数字不同名，
 * 不会踩 {@code isBadgeForbidden} 红线。</p>
 */
public final class KuaishouHook {

    /** 作品介绍（视频描述行）锚点。 */
    private static final String ID_INTRO = "element_caption_label";
    /** 点赞图标锚点。 */
    private static final String ID_LIKE = "like_icon";
    private static final int MAX_DEPTH = 32;

    /**
     * v3.8.0 规则分离：快手把开关映射、两个锚点判定与两个专属收集器一次性交给引擎，
     * 引擎不再直接引用本文件，也不再在主链路散落 isKuaishou 分支。
     */
    static final AppRules RULES = new AppRules(VideoApps.Kind.KUAISHOU) {
        @Override
        boolean master() {
            return Config.enableKuaishou;
        }

        @Override
        boolean anyEnabled() {
            return Config.enableKuaishou && (Config.enableKsRight || Config.enableKsTop
                    || Config.enableKsBottom || Config.enableKsCorner);
        }

        @Override
        boolean like() {
            return Config.enableKsRight;
        }

        @Override
        boolean top() {
            return Config.enableKsTop;
        }

        @Override
        boolean bottom() {
            return Config.enableKsBottom;
        }

        @Override
        boolean corner() {
            return Config.enableKsCorner;
        }

        @Override
        boolean left() {
            return corner();
        }

        @Override
        boolean allowLivePage() {
            return true;
        }

        @Override
        boolean introEnabled() {
            return KuaishouHook.introEnabled();
        }

        @Override
        boolean likeIconEnabled() {
            return KuaishouHook.likeEnabled();
        }

        @Override
        boolean isIntroId(String id) {
            return KuaishouHook.isIntroId(id);
        }

        @Override
        boolean isLikeId(String id) {
            return ID_LIKE.equals(id);
        }

        @Override
        void collectIntros(View v, List<View> out, int depth) {
            KuaishouHook.collectIntros(v, out, depth);
        }

        @Override
        void collectLikeIcons(View v, List<View> out, int depth, int swDp) {
            KuaishouHook.collectLikeIcons(v, out, depth, swDp);
        }

        @Override
        String switchBits() {
            // 位序与旧 HOOK 诊断行一致：总开关 / 右 / 顶 / 底 / 角落
            return bits(Config.enableKuaishou, Config.enableKsRight, Config.enableKsTop,
                    Config.enableKsBottom, Config.enableKsCorner);
        }
    };

    private KuaishouHook() {
    }

    /** 由 XposedInit 的 VideoApps.Kind.KUAISHOU 分支单独调用。 */
    static void init(XC_LoadPackage.LoadPackageParam lpparam) {
        VideoHideEngine.init(lpparam);
        // v3.8.1：快捷设置只用快手做测试 —— 音量加/减同时按下唤出 COUI 面板。
        // v3.8.2：面板改由 App 进程的 QuickPanelActivity 承载，这里只挂按键触发。
        // 开关在功能页「快手 › 快捷设置」，关闭时 QuickSettings 不抢任何按键。
        QuickSettings.init(lpparam);
        // v3.8.10：「隐藏底部我 tab」独立试验引擎 —— GONE 右下角「我」导航项，默认关。
        // 与主引擎解耦，关掉即全部还原；真机验证可行后再决定是否并入 VideoHideEngine。
        KsBottomTabEngine.init(lpparam);
        // v3.8.18：「红包」挂件独立试验引擎 —— 按几何命中贴左右缘的正方形挂件，整棵子树 GONE，默认关。
        KsRedPacketEngine.init(lpparam);
        // v3.8.19：「互动按钮」表驱动引擎 —— 按 id 精确命中分享/收藏/评论父容器，整棵子树 GONE，默认关。
        // 同一个开关控制，后续新增按钮只在引擎 TARGET_IDS 加一行。
        KsShareEngine.init(lpparam);
        // v3.8.22：「精选顶栏」引擎 —— 按 featured_milano_front_view id 命中，整棵子树 GONE，默认关。
        KsTopBarEngine.init(lpparam);
    }

    /**
     * 「视频介绍」开关。兼容旧的全局「底部字幕」开关：老用户没点过新开关时，
     * 原来打开的 enable_bottom_caption 对快手依旧生效，升级不掉功能。
     */
    static boolean introEnabled() {
        return Config.enableKsIntro || Config.enableBottomCaption;
    }

    /** 「点赞」隐藏测试开关，默认关。 */
    static boolean likeEnabled() {
        return Config.enableKsLike;
    }

    static boolean isIntroId(String id) {
        return ID_INTRO.equals(id);
    }

    /**
     * v3.7.9：视频介绍独立 ID 收集器，与 collectLikeIcons 同款全树递归。
     *
     * <p>旧引擎 collectCaptions 有两个遍历缺陷：非 TextView 子节点直接 continue 不递归，
     * 且递归时把 TextView 传回要求 ViewGroup 的方法，实际只检查第一层。快手新版把
     * element_caption_label 包在自定义容器里，旧收集器永远收不到 —— 这正是「点赞成功、
     * 视频介绍失败」的原因。这里改为对任意节点先按 id 判定，再对 ViewGroup 递归全部子节点。</p>
     *
     * <p>只认 id（抓树实证三次都是 element_caption_label），不认 text、宽度、坐标这些变量；
     * 必须是 TextView 叶子，与互动数字 View 天然区分，不踩 isBadgeForbidden 红线。</p>
     */
    static void collectIntros(View v, List<View> out, int depth) {
        if (v == null || out == null || depth > MAX_DEPTH) {
            return;
        }
        if (v instanceof TextView) {
            try {
                if (isIntroId(VideoHideEngine.resName(v))) {
                    if (!out.contains(v)) {
                        out.add(v);
                    }
                    return;   // 命中即止，不收其内部 span / 子 View
                }
            } catch (Throwable ignored) {
                // 单个 View 读 id 失败不影响整棵树
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectIntros(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    /**
     * 点赞图标形态校验：id 精确命中 + 近似正方形 + 尺寸落在抓树实测的 54dp 附近 +
     * 贴屏幕右缘。TextView 一律否决（互动数字绝不进本列表）。
     *
     * @param swDp 屏幕宽度 dp，&lt;=0 时跳过右缘校验
     */
    static boolean isLikeIcon(View v, String id, int swDp) {
        if (v == null || !ID_LIKE.equals(id) || v instanceof TextView) {
            return false;
        }
        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0) {
            return false;
        }
        float density = v.getResources().getDisplayMetrics().density;
        if (density <= 0f) {
            return false;
        }
        float wdp = w / density;
        float hdp = h / density;
        if (wdp < 36f || wdp > 80f || hdp < 36f || hdp > 80f) {
            return false;
        }
        if (Math.abs(wdp - hdp) > 12f) {
            return false;
        }
        if (swDp <= 0) {
            return true;
        }
        int[] loc = new int[2];
        try {
            v.getLocationOnScreen(loc);
        } catch (Throwable ignored) {
            return false;
        }
        return (loc[0] / density) > swDp * 0.72f;
    }

    /** 全树收集快手点赞图标。只收命中锚点的叶子，不收父容器、不收互动数字。 */
    static void collectLikeIcons(View v, List<View> out, int depth, int swDp) {
        if (v == null || out == null || depth > MAX_DEPTH) {
            return;
        }
        try {
            if (isLikeIcon(v, VideoHideEngine.resName(v), swDp)) {
                if (!out.contains(v)) {
                    out.add(v);
                }
                return;
            }
        } catch (Throwable ignored) {
            // 单个 View 读 id 失败不影响整棵树
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectLikeIcons(g.getChildAt(i), out, depth + 1, swDp);
            }
        }
    }
}
