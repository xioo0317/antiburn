package com.android.antiburn;

import com.android.antiburn.compat.callbacks.XC_LoadPackage;

/**
 * 哔哩哔哩专属入口与规则（v3.7.8 文件拆分，v3.8.0 规则分离）。
 *
 * <p>B站的四区开关映射收在本文件；资源 id 锚点（res/6R5.xml）、StoryTitleWidget
 * 标题等专属识别规则继续按 {@link AppRules} 契约逐步从 {@link VideoHideEngine} 迁来。</p>
 */
public final class BilibiliHook {

    /** B站规则：独立总开关 + 四区开关；直播页也允许区域隐藏。 */
    static final AppRules RULES = new AppRules(VideoApps.Kind.BILIBILI) {
        @Override
        boolean master() {
            return Config.enableBilibili;
        }

        @Override
        boolean anyEnabled() {
            return Config.enableBilibili && (Config.enableBiliRight || Config.enableBiliTop
                    || Config.enableBiliBottom || Config.enableBiliCorner);
        }

        @Override
        boolean like() {
            return Config.enableBiliRight;
        }

        @Override
        boolean top() {
            return Config.enableBiliTop;
        }

        @Override
        boolean bottom() {
            return Config.enableBiliBottom;
        }

        @Override
        boolean corner() {
            return Config.enableBiliCorner;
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
        String switchBits() {
            // 位序与旧 HOOK 诊断行一致：总开关 / 右 / 顶 / 底 / 角落
            return bits(Config.enableBilibili, Config.enableBiliRight, Config.enableBiliTop,
                    Config.enableBiliBottom, Config.enableBiliCorner);
        }
    };

    private BilibiliHook() {
    }

    /** 由 XposedInit 的 VideoApps.Kind.BILIBILI 分支单独调用。 */
    static void init(XC_LoadPackage.LoadPackageParam lpparam) {
        VideoHideEngine.init(lpparam);
    }
}
