package com.android.antiburn;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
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
 * <p>UI 全部由 {@link QuickSettingsUi} 用 COUI-Kit Compose 组件绘制，本文件只管
 * 「什么时候弹」和「面板改了开关之后怎么落盘」，不含任何 View / 布局代码。</p>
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
            final Activity a = (Activity) param.thisObject;
            try {
                // dispatchKeyEvent 一定在主线程，直接 show 不用 post
                QuickSettingsUi.show(a);
            } catch (Throwable t) {
                XposedInit.diagForce("QSET show FAILED: " + android.util.Log.getStackTraceString(t));
            }
        }
    }

    /** 热重载退役：关掉可能还挂在宿主 Activity 上的面板（旧一代静态引用只有这里能碰到）。 */
    static void shutdownForReload() {
        try {
            QuickSettingsUi.shutdown();
        } catch (Throwable ignored) {
        }
        volUpDown = false;
        volDownDown = false;
    }

    /**
     * 面板里改一个开关：本进程 {@link Config} 字段由 UI 侧即时改掉（下一次 tick 就生效），
     * 这里把同一键值交回 App 进程的 ConfigProvider 落盘，保证 App 内界面与下次冷启动一致。
     * 走独立线程，绝不阻塞宿主主线程；失败只写诊断，不影响面板当前状态。
     */
    static void writeKey(final Context ctx, final String key, final boolean on) {
        final String value = on ? "1" : "0";
        new Thread(() -> {
            try {
                if (ctx == null) {
                    return;
                }
                Bundle b = new Bundle();
                b.putString(ConfigProvider.KEY_TOKEN, ConfigProvider.TOKEN);
                b.putString(ConfigProvider.KEY_NAME, key);
                b.putString(ConfigProvider.KEY_VALUE, value);
                ctx.getContentResolver().call(
                        android.net.Uri.parse("content://" + ConfigProvider.AUTHORITY),
                        ConfigProvider.METHOD_PUT_KEY, null, b);
                XposedInit.diagForce("QSET write " + key + "=" + value);
            } catch (Throwable t) {
                XposedInit.diagForce("QSET write FAILED " + key + ": " + t);
            }
        }, "ab-qset-write").start();
    }
}
