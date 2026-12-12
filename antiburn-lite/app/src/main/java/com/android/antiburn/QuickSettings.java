package com.android.antiburn;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.KeyEvent;

import com.android.antiburn.compat.XC_MethodHook;
import com.android.antiburn.compat.XposedHelpers;
import com.android.antiburn.compat.callbacks.XC_LoadPackage;

/**
 * v3.8.1「快捷设置」：进入应用后音量加 / 减同时按下，唤出模块的 COUI 快捷设置面板。
 *
 * <p>本版按用户要求<b>只用快手做测试</b>，故只在 {@link KuaishouHook#init} 里挂一次，
 * 其它三个 App 的 {@code dispatchKeyEvent} 完全不受影响。功能页「快手 › 快捷设置」
 * 开关（{@code enable_ks_quick_settings}）是唯一门控：关掉就只剩一个空钩子，
 * 不读配置、不抢按键、不弹窗。</p>
 *
 * <p>按键判定用「两个键都处于 DOWN 状态」而不是「两次事件时间差」：单键长按会连发
 * ACTION_DOWN（repeatCount>0）被忽略，抬起立刻清状态；一次组合触发后把两个状态清零，
 * 必须松开重按才能再触发，配合 1.2s 冷却避免刷屏。触发那一下 {@code setResult(true)}
 * 消费掉，宿主不会弹音量条。</p>
 *
 * <p><b>v3.8.2 修复</b>：v3.8.1 在宿主进程里塞 ComposeView + Dialog，组合帧抛异常
 * 逃逸 try/catch 直接杀掉快手主线程（日志只有 QSET shown、没有 FATAL）。现在本文件
 * 只负责「什么时候弹」—— 用一个显式 Intent 拉起本 App 进程的 {@link QuickPanelActivity}，
 * 宿主进程不再加载任何 Compose / COUI / Dialog 代码。</p>
 */
public final class QuickSettings {

    /** 一次组合键触发后的冷却，防止连按刷出一串对话框 */
    private static final long COOLDOWN_MS = 1200L;

    private static volatile boolean volUpDown = false;
    private static volatile boolean volDownDown = false;
    private static volatile long lastShownAt = 0L;

    private QuickSettings() {
    }

    /** 由快手分支单独调用；重复调用由 XposedBridge 的句柄表兜底，不会双钩。 */
    static void init(XC_LoadPackage.LoadPackageParam lpparam) {
        // v3.8.2：只在快手主进程挂钩。真机日志里 :push_v3 / :push_mini /
        // :kwv_sandboxed_p0 等子进程也会走到 init，但它们没有 Activity，钩子纯属浪费。
        if (lpparam.processName != null && !lpparam.processName.equals(lpparam.packageName)) {
            return;
        }
        try {
            XposedHelpers.findAndHookMethod("android.app.Activity", lpparam.classLoader,
                    "dispatchKeyEvent", KeyEvent.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                onKey(param);
                            } catch (Throwable t) {
                                // 按键回调绝不能把宿主带走
                                XposedInit.diagForce("QSET hook err: " + t);
                            }
                        }
                    });
            XposedInit.diagForce("QSET armed pkg=" + lpparam.packageName);
        } catch (Throwable t) {
            XposedInit.diagForce("QSET arm FAILED " + lpparam.packageName + ": " + t);
        }
    }

    private static void onKey(XC_MethodHook.MethodHookParam param) {
        if (param.args == null || param.args.length == 0
                || !(param.args[0] instanceof KeyEvent)) {
            return;
        }
        KeyEvent e = (KeyEvent) param.args[0];
        int code = e.getKeyCode();
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return;
        }
        // 音量键按下时顺带刷一次配置（Config.reload 自带 1.2s 节流）：
        // 引擎的 tick 只在区域命中时才起周期，不能指望它把「刚打开的快捷设置」读到本进程。
        if (e.getAction() == KeyEvent.ACTION_DOWN && param.thisObject instanceof Activity) {
            try {
                Config.attach((Context) param.thisObject);
                Config.reload();
            } catch (Throwable ignored) {
            }
        }
        if (!Config.enableKsQuickSettings) {
            return;
        }
        boolean up = code == KeyEvent.KEYCODE_VOLUME_UP;
        if (e.getAction() == KeyEvent.ACTION_UP) {
            if (up) {
                volUpDown = false;
            } else {
                volDownDown = false;
            }
            return;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() != 0) {
            return;
        }
        if (up) {
            volUpDown = true;
        } else {
            volDownDown = true;
        }
        if (!volUpDown || !volDownDown) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastShownAt < COOLDOWN_MS) {
            return;
        }
        lastShownAt = now;
        volUpDown = false;
        volDownDown = false;
        // 消费这次按下：不让宿主弹音量条、不改音量
        param.setResult(Boolean.TRUE);
        XposedInit.diagForce("QSET trigger both-volume");
        if (param.thisObject instanceof Activity) {
            try {
                // dispatchKeyEvent 一定在主线程；startActivity 是同步 Binder 调用，
                // 真正的 Activity 启动与组合由系统下一轮消息泵执行，不在按键栈里。
                launch((Activity) param.thisObject);
            } catch (Throwable t) {
                XposedInit.diagForce("QSET launch FAILED: " + android.util.Log.getStackTraceString(t));
            }
        }
    }

    /** 热重载退役：只清按键状态。面板在 App 进程，不受宿主热重载影响，不需要也不该去关它。 */
    static void shutdownForReload() {
        volUpDown = false;
        volDownDown = false;
    }

    /**
     * 用显式 Intent 拉起本 App 的快捷设置浮层。
     *
     * <p>必须写死包名 + 类名：模块代码跑在快手进程里，{@code new Intent(ctx, Xxx.class)}
     * 会被解析成「快手 com.smile.gifmaker 包下的 XxxActivity」，直接 ActivityNotFoundException。
     * 不加 FLAG_ACTIVITY_NEW_TASK，让面板跟随调用者 task，返回键 / 「完成」直接回快手；
     * CLEAR_TOP 保证连按不会叠出好几层。</p>
     */
    private static void launch(Activity a) {
        Intent i = new Intent();
        i.setPackage("com.android.antiburn");
        i.setComponent(new ComponentName("com.android.antiburn",
                "com.android.antiburn.QuickPanelActivity"));
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        a.startActivity(i);
        XposedInit.diagForce("QSET launch ok");
    }
}
