package com.android.antiburn;

import com.android.antiburn.compat.callbacks.XC_LoadPackage;

/**
 * 红果短剧专属入口与规则（v3.7.8 文件拆分，v3.8.0 规则分离）。
 *
 * <p>红果的开关映射与诊断位串收在本文件；付费弹窗、剧集信息区、底部三锚导航等
 * 专属识别规则继续按 {@link AppRules} 契约逐步从 {@link VideoHideEngine} 迁来。</p>
 */
public final class HongguoHook {

    /** 红果规则：五个区域开关 + 「左滑查看详情」引导条，总闸沿用全局 enable_status。 */
    static final AppRules RULES = new AppRules(VideoApps.Kind.DRAMA) {
        @Override
        boolean master() {
            return Config.enableStatus;
        }

        @Override
        boolean anyEnabled() {
            return Config.enableDramaLike || Config.enableDramaTop
                    || Config.enableDramaBottom || Config.enableDramaRt
                    || Config.enableDramaLt || Config.enableDramaSwipe;
        }

        @Override
        boolean like() {
            return Config.enableDramaLike;
        }

        @Override
        boolean top() {
            return Config.enableDramaTop;
        }

        @Override
        boolean bottom() {
            return Config.enableDramaBottom;
        }

        @Override
        boolean corner() {
            return Config.enableDramaRt;
        }

        @Override
        boolean left() {
            return Config.enableDramaLt;
        }

        @Override
        boolean swipe() {
            return Config.enableDramaSwipe;
        }

        @Override
        String switchBits() {
            // 位序与旧 HOOK 诊断行一致：总闸 / 顶 / 赞 / 右 / 左 / 引导条
            return bits(Config.enableStatus, Config.enableDramaTop, Config.enableDramaLike,
                    Config.enableDramaRt, Config.enableDramaLt, Config.enableDramaSwipe);
        }
    };

    private HongguoHook() {
    }

    /** 由 XposedInit 的 VideoApps.Kind.DRAMA 分支单独调用。 */
    static void init(XC_LoadPackage.LoadPackageParam lpparam) {
        VideoHideEngine.init(lpparam);
    }
}
