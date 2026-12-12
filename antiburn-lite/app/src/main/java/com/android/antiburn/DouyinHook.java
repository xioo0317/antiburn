package com.android.antiburn;

import com.android.antiburn.compat.callbacks.XC_LoadPackage;

/**
 * 抖音专属入口与规则（v3.7.8 文件拆分，v3.8.0 规则分离）。
 *
 * <p>命名沿用「App 拼音 + Hook.java」：抖音 DouyinHook、红果 HongguoHook、
 * 快手 KuaishouHook、B站 BilibiliHook。四个 App 各自被 {@link XposedInit} 单独注入。</p>
 *
 * <p>v3.8.0：本文件是抖音「开关映射 / 诊断位串」的唯一归属地，经 {@link AppRules}
 * 交给 {@link VideoHideEngine}。引擎只保留隐藏原语与相位，不再写 isXxx ? A : B 的
 * 抖音专属分支；后续升级引擎或单独调抖音规则，两边互不干扰。</p>
 */
public final class DouyinHook {

    /** 抖音规则：五个区域开关 + 直播三区，总闸沿用全局 enable_status。 */
    static final AppRules RULES = new AppRules(VideoApps.Kind.DOUYIN) {
        @Override
        boolean master() {
            return Config.enableStatus;
        }

        @Override
        boolean anyEnabled() {
            return Config.enableDouyinLike || Config.enableDouyinTop
                    || Config.enableDouyinBottom || Config.enableDouyinRt
                    || Config.enableDouyinLt;
        }

        @Override
        boolean like() {
            return Config.enableDouyinLike;
        }

        @Override
        boolean top() {
            return Config.enableDouyinTop;
        }

        @Override
        boolean bottom() {
            return Config.enableDouyinBottom;
        }

        @Override
        boolean corner() {
            return Config.enableDouyinRt;
        }

        @Override
        boolean left() {
            return Config.enableDouyinLt;
        }

        @Override
        String switchBits() {
            // 位序与旧 HOOK 诊断行一致：总闸 / 顶 / 底 / 赞 / 右 / 左 / 直播
            return bits(Config.enableStatus, Config.enableDouyinTop, Config.enableDouyinBottom,
                    Config.enableDouyinLike, Config.enableDouyinRt, Config.enableDouyinLt,
                    Config.enableLive);
        }
    };

    private DouyinHook() {
    }

    /** 由 XposedInit 的 VideoApps.Kind.DOUYIN 分支单独调用。 */
    static void init(XC_LoadPackage.LoadPackageParam lpparam) {
        VideoHideEngine.init(lpparam);
    }
}
