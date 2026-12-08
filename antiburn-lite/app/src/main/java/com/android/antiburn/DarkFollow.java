package com.android.antiburn;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.webkit.WebSettings;
import android.webkit.WebView;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

import com.android.antiburn.compat.XC_MethodHook;
import com.android.antiburn.compat.XposedBridge;
import com.android.antiburn.compat.XposedHelpers;
import com.android.antiburn.compat.callbacks.XC_LoadPackage;

/**
 * v3.5.9 深色跟随：把白底 App 换成深色主题，图片保持原色。
 *
 * <p><b>为什么不能用覆盖层</b>：往上叠一层黑色只会让整屏发灰、字一起暗下去，
 * 「白底变黑底」只能在目标 App 进程里换主题，所以这条通道必须由 LSPosed 注入
 * 到目标 App（作用域没勾的 App 一定不生效，界面要如实说明）。</p>
 *
 * <p><b>跟随系统</b>：不做定时器。每轮判定一次系统当前是不是深色 ——
 * 是深色就把 App 强制到深色，是浅色就交还给系统（{@code FOLLOW_SYSTEM}），
 * 用户切系统深色时 App 自己也会收到配置变更。</p>
 *
 * <p><b>两档手段</b>：
 * <ol>
 * <li>AppCompat 的 {@code setDefaultNightMode} —— 覆盖大多数用 AppCompat 的 App，
 * 走它自己的深色主题，图片不动；</li>
 * <li>WebView 的算法变暗 —— 覆盖内置浏览器与网页版文档。</li>
 * </ol>
 * 配置资源层面的 night 切换（纯 Compose / 自绘）留到下一版，那一档要处理
 * {@code Resources.updateConfiguration} 的重入，风险明显更高。</p>
 *
 * <p><b>安全边界</b>：所有反射与 hook 一律 try/catch 吞掉异常。深色失败最坏的结果
 * 是「这个 App 还是白底」，绝不能让目标 App 起不来。AppCompat 不存在时只置一次
 * 结论，之后不再反复 Class.forName。</p>
 */
final class DarkFollow {

    private static final String TAG = "AntiBurnDark";

    /** AppCompatDelegate 的常量，不依赖 App 侧类是否可见。 */
    private static final int NIGHT_FOLLOW_SYSTEM = -1;
    private static final int NIGHT_YES = 2;

    private static ClassLoader cl;
    private static String pkg = "";

    /** AppCompat 探测结论：null 未探测 / true 可用 / false 不存在。只探一次。 */
    private static volatile Boolean hasAppCompat = null;
    /** 上一次实际下发的模式，避免每轮重复 invoke 引起 AppCompatActivity 无谓重建。 */
    private static volatile int lastApplied = Integer.MIN_VALUE;
    /** WebView 打点 5 秒一条，页面里几十个 WebView 不会刷屏。 */
    private static long lastWebLog = 0L;

    private DarkFollow() {
    }

    static void init(XC_LoadPackage.LoadPackageParam lp) {
        if (lp == null) {
            return;
        }
        cl = lp.classLoader;
        pkg = lp.packageName;

        // Application 拿到 Context 的最早时机。AppCompat 允许在 Application.onCreate 之前
        // 设默认夜间模式，晚于 Activity.onCreate 就会先闪一下白底。
        try {
            XposedHelpers.findAndHookMethod(Application.class, "attachBaseContext",
                    Context.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            Object a = param.args == null || param.args.length == 0 ? null : param.args[0];
                            if (a instanceof Context) {
                                apply((Context) a, "app");
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log("DARK hook attachBaseContext failed: " + t);
        }

        hookWebView();

        // attachBaseContext 有时早于 AppCompat 的初始化，800ms 后再补一次；
        // 幂等：模式没变就不重复下发。
        try {
            android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        Context c = AppContextHolder.currentApplication();
                        if (c != null) {
                            apply(c, "late");
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }, 800L);
        } catch (Throwable ignored) {
        }

        XposedInit.diagForce("DARK arm pkg=" + pkg);
    }

    /**
     * 按系统当前明暗把目标 App 推进对应模式。
     *
     * @param where 触发点，只用于日志定位（app / late / web）
     */
    private static void apply(Context ctx, String where) {
        try {
            Config.attach(ctx);
            Config.reload();
            if (!Config.eyeDarkFollow) {
                // 开关关掉：交还系统。已经下发过 YES 的必须改回来，否则关开关不生效。
                if (lastApplied == NIGHT_YES) {
                    setAppCompat(NIGHT_FOLLOW_SYSTEM);
                }
                return;
            }
            boolean night = isNight(ctx);
            int mode = night ? NIGHT_YES : NIGHT_FOLLOW_SYSTEM;
            setAppCompat(mode);
            if (mode != lastApplied) {
                lastApplied = mode;
                XposedInit.diag("DARK pkg=" + pkg + " where=" + where
                        + " night=" + (night ? 1 : 0)
                        + " ac=" + (Boolean.FALSE.equals(hasAppCompat) ? "none" : "ok"));
            }
        } catch (Throwable t) {
            XposedInit.diag("DARK fail pkg=" + pkg + " e=" + t);
        }
    }

    /** 系统是不是深色。 */
    private static boolean isNight(Context ctx) {
        try {
            Configuration c = ctx.getResources().getConfiguration();
            return (c.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 反射调用 AppCompat 的默认夜间模式。
     *
     * <p>用目标 App 自己的 ClassLoader 找类：AppCompat 是打包在宿主 APK 里的，
     * 用模块的加载器一定找不到。找不到就记一次 none，不再重试。</p>
     */
    private static void setAppCompat(int mode) {
        if (Boolean.FALSE.equals(hasAppCompat)) {
            return;
        }
        try {
            Class<?> c = Class.forName("androidx.appcompat.app.AppCompatDelegate", false, cl);
            Method m = c.getMethod("setDefaultNightMode", int.class);
            m.invoke(null, mode);
            hasAppCompat = Boolean.TRUE;
        } catch (Throwable t) {
            hasAppCompat = Boolean.FALSE;
            if (lastApplied != mode) {
                XposedInit.diag("DARK appcompat-absent pkg=" + pkg);
            }
        }
    }

    /**
     * 给进程内每个 WebView 打开算法变暗。
     *
     * <p>API 33+ 用 {@code setAlgorithmicDarkeningAllowed}，更老的 ROM 退到
     * {@code setForceDark(FORCE_DARK_ON)}。两者都不改变图片本身的像素，
     * 只把浅色页面元素压暗 —— 这正是「看网页文档不刺眼」要的效果。</p>
     */
    private static void hookWebView() {
        try {
            Class<?> wz = Class.forName("android.webkit.WebView", false, cl);
            Constructor<?>[] cs = wz.getDeclaredConstructors();
            for (Constructor<?> c : cs) {
                try {
                    XposedBridge.hookMethod(c, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.thisObject instanceof WebView) {
                                applyWeb((WebView) param.thisObject);
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            XposedBridge.log("DARK hook webview failed: " + t);
        }
    }

    private static void applyWeb(WebView w) {
        try {
            if (!Config.eyeDarkFollow) {
                return;
            }
            boolean night = isNight(w.getContext());
            if (!night) {
                return;
            }
            WebSettings s = w.getSettings();
            if (s == null) {
                return;
            }
            boolean ok;
            try {
                WebSettings.class.getMethod("setAlgorithmicDarkeningAllowed", boolean.class)
                        .invoke(s, true);
                ok = true;
            } catch (NoSuchMethodException e) {
                // API 29~32：FORCE_DARK_ON = 2
                WebSettings.class.getMethod("setForceDark", int.class).invoke(s, 2);
                ok = true;
            }
            long now = System.currentTimeMillis();
            if (ok && now - lastWebLog > 5000L) {
                lastWebLog = now;
                XposedInit.diag("DARK web pkg=" + pkg + " on=1");
            }
        } catch (Throwable ignored) {
        }
    }
}
