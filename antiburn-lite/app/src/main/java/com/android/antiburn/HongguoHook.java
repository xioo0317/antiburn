package com.android.antiburn;

import com.android.antiburn.compat.callbacks.XC_LoadPackage;

/**
 * 红果短剧专属入口（v3.7.8 文件拆分，「App 拼音 + Hook.java」命名）。
 *
 * <p>红果的付费弹窗、剧集信息区、底部三锚导航等专属规则后续逐步从
 * {@link VideoHideEngine} 迁到本文件；共用引擎仍只有一份。</p>
 */
public final class HongguoHook {

    private HongguoHook() {
    }

    /** 由 XposedInit 的 VideoApps.Kind.DRAMA 分支单独调用。 */
    static void init(XC_LoadPackage.LoadPackageParam lpparam) {
        VideoHideEngine.init(lpparam);
    }
}
