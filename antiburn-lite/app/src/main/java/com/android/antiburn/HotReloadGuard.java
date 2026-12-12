package com.android.antiburn;

/**
 * 热重载退役总闸（v3.2.27）。
 *
 * <p>libxposed 的 {@code onHotReloading()} 跑在**旧一代**代码里，只有在这里才能
 * 碰得到旧一代的静态字段和视图引用；等进到 {@code onHotReloaded()} 已经是新类加载器，
 * 旧对象一只都摸不到。</p>
 *
 * <p>框架只负责 unhook 方法钩子，**不会**：
 * 撤掉排进主线程的周期任务、还原 alpha=0 的控件、移除挂在视频 App 上的浮层与悬浮球、
 * 停掉配置预取与日志写线程。v3.8.0 起 SystemUI 引擎已整体移除，这里只收视频 App 这一代。</p>
 */
final class HotReloadGuard {

    private HotReloadGuard() {
    }

    /** 只由 LibXposedEntry.onHotReloading 在旧一代里调用；任何一步失败都不能阻断热重载。 */
    static void shutdown() {
        try {
            QuickSettings.shutdownForReload();
        } catch (Throwable ignored) {
        }
        try {
            VideoHideEngine.shutdownForReload();
        } catch (Throwable ignored) {
        }
        try {
            Config.stopForReload();
        } catch (Throwable ignored) {
        }
        try {
            LivePause.stopForReload();
        } catch (Throwable ignored) {
        }
        try {
            XposedInit.stopForReload();
        } catch (Throwable ignored) {
        }
    }
}
