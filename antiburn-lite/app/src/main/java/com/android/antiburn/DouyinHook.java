package com.android.antiburn;

import com.android.antiburn.compat.callbacks.XC_LoadPackage;

/**
 * 抖音专属入口（v3.7.8 文件拆分）。
 *
 * <p>命名沿用「App 拼音 + Hook.java」：抖音 DouyinHook、红果 HongguoHook、
 * 快手 KuaishouHook、B站 BilibiliHook。四个 App 各自被 {@link XposedInit} 单独注入，
 * 不再由一个类里的 isXxx 布尔标志到处分流入口。</p>
 *
 * <p>共用的几何识别 / 周期相位 / 悬浮球 / 诊断 / 隐藏施加全部收在
 * {@link VideoHideEngine} 一个文件里，四份入口只负责「本 App 是谁 + 本 App 的专属规则」，
 * 引擎只有一份，共用 bug 只改一处。</p>
 */
public final class DouyinHook {

    private DouyinHook() {
    }

    /** 由 XposedInit 的 VideoApps.Kind.DOUYIN 分支单独调用。 */
    static void init(XC_LoadPackage.LoadPackageParam lpparam) {
        VideoHideEngine.init(lpparam);
    }
}
