package com.android.antiburn;

import android.view.View;

import java.util.List;

/**
 * v3.8.0 起「隐藏逻辑引擎」与「各 App 规则」的契约边界。
 *
 * <p>{@link VideoHideEngine} 只保留与 App 无关的隐藏逻辑：View 树收集、统一相位、
 * 几何识别、安全红线、隐藏/恢复原语、悬浮球与诊断。凡是「这个 App 用哪个开关、
 * 认哪个 id、按什么形态收节点」一律由四个拼音 Hook 文件各提供一份 {@link AppRules}，
 * 引擎在 init 时按 {@link VideoApps.Kind} 取一次，不再在主链路散落 isKuaishou ? A : B。</p>
 *
 * <p>这样后续升级引擎（或单独给某个 App 改规则）时，两边可以各自维护：
 * 引擎不动规则、规则文件不碰隐藏原语。本轮先把开关映射、诊断位串、专属锚点
 * 与快手的两个专属收集器收进来，引擎内剩余的历史分支按此契约逐步迁移。</p>
 */
abstract class AppRules {

    final VideoApps.Kind kind;

    AppRules(VideoApps.Kind kind) {
        this.kind = kind;
    }

    /** 本 App 的总开关（快手/B站是各自总开关，抖音/红果沿用总闸）。 */
    abstract boolean master();

    /** 是否进入隐藏窗口：只看「用户开了哪些区域」，不看这一轮收到几个容器。 */
    abstract boolean anyEnabled();

    /** rightList（右侧互动列）对应的开关。 */
    abstract boolean like();

    /** topBar（顶部工具栏）对应的开关。 */
    abstract boolean top();

    /** bottomList（底部操作栏）对应的开关。 */
    abstract boolean bottom();

    /** 角落按钮对应的开关。 */
    abstract boolean corner();

    /** 左侧按钮列对应的开关。 */
    abstract boolean left();

    /** 红果「左滑查看详情」引导条等额外区域。 */
    boolean swipe() {
        return false;
    }

    /** 诊断日志用的开关位串（各家位数不同，语义由规则文件自己定义）。 */
    abstract String switchBits();

    /** 直播间也允许区域隐藏（快手 / B站 为 true，抖音 / 红果沿用「进直播还原」）。 */
    boolean allowLivePage() {
        return false;
    }

    /** 快手「视频介绍」开关。 */
    boolean introEnabled() {
        return false;
    }

    /** 快手「点赞」隐藏测试开关。 */
    boolean likeIconEnabled() {
        return false;
    }

    boolean isIntroId(String id) {
        return false;
    }

    boolean isLikeId(String id) {
        return false;
    }

    /** 专属 ID 收集器（默认无），由规则文件实现。 */
    void collectIntros(View v, List<View> out, int depth) {
    }

    void collectLikeIcons(View v, List<View> out, int depth, int swDp) {
    }

    /** 位串工具：true→1，false→0。 */
    static String bits(boolean... v) {
        StringBuilder sb = new StringBuilder();
        for (boolean b : v) {
            sb.append(b ? '1' : '0');
        }
        return sb.toString();
    }

    /** 规则单一真源：四个拼音 Hook 各注册一份。 */
    static AppRules of(VideoApps.Kind k) {
        if (k == null) {
            return null;
        }
        switch (k) {
            case DOUYIN:
                return DouyinHook.RULES;
            case DRAMA:
                return HongguoHook.RULES;
            case KUAISHOU:
                return KuaishouHook.RULES;
            case BILIBILI:
                return BilibiliHook.RULES;
            default:
                return null;
        }
    }
}
