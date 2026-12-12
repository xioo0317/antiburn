package com.android.antiburn;

import com.android.antiburn.compat.callbacks.XC_LoadPackage;

/**
 * 哔哩哔哩专属入口（v3.7.8 文件拆分，「App 拼音 + Hook.java」命名）。
 *
 * <p>B站的资源 id 锚点（res/6R5.xml）、StoryTitleWidget 标题等专属规则后续逐步从
 * {@link VideoHideEngine} 迁到本文件；共用引擎仍只有一份。</p>
 */
public final class BilibiliHook {

    private BilibiliHook() {
    }

    /** 由 XposedInit 的 VideoApps.Kind.BILIBILI 分支单独调用。 */
    static void init(XC_LoadPackage.LoadPackageParam lpparam) {
        VideoHideEngine.init(lpparam);
    }
}
