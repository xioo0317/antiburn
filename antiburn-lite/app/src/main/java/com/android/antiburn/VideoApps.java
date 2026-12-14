package com.android.antiburn;

/**
 * 视频类应用包名识别：全项目唯一真源。
 *
 * <p>背景（v2.8.0 真机实锤）：旧实现把包名硬编码成「精确 equals」散落在三处 ——
 * {@code res/values/arrays.xml} 的 xposed_scope、{@link XposedInit#handleLoadPackage}、
 * {@link DouyinHook#init} 的 isVideoApp 判定。用户 OPPO ColorOS 设备上抖音包名是
 * {@code com.ss.android.ugc.aweme.mobile}（渠道包，带 .mobile 后缀）、B站是
 * {@code com.bilibili.app.in}，两者既不在作用域清单、也不等于任何硬编码常量，
 * 于是 LSPosed 根本不把模块注入这两个进程，{@code DouyinHook} 一行都跑不到，
 * 表现就是「抖音基本盘失效、B站标题/底部导航无效」，而日志里连一条
 * {@code INJECTED Douyin} 都看不到。</p>
 *
 * <p>和「识别逻辑只写一份」同一条原则：识别逻辑只写一份，分发处与 Hook 处共用，
 * 避免「作用域加了变体、分发没加」或「分发认了、Hook 却按抖音开关处理 B站」
 * 这类两处各写一份 if 必然出现的反向 bug。用前缀匹配覆盖渠道包 / 极速版 / HD /
 * 概念版 / 国际版，新增变体只改这里一处。</p>
 *
 * <p><b>v3.8.8 扩展点</b>：{@code com.android.systemui}（OPPO 系统界面）、
 * {@code com.kylin.read}（红果免费漫剧）、{@code com.tencent.kairos}（火龙免费漫剧）
 * 只加进了推荐作用域与设置页，<b>故意不进 {@link #of}</b> —— 它们还没有自己的
 * 隐藏规则，若在这里认成已有 Kind，{@link XposedInit} 会把红果/快手等现成规则
 * 套到结构完全不同的 App 上，属于误伤。后续适配新规则时按三步走：
 * ① 在本枚举加新 Kind + {@link #of} 前缀分支；② {@link XposedInit} 加一条分派；
 * ③ 新建「拼音 + Hook.java」并在 {@link AppRules#of} 注册。</p>
 */
public final class VideoApps {

    public enum Kind { NONE, DOUYIN, DRAMA, KUAISHOU, BILIBILI }

    private VideoApps() {
    }

    /**
     * 把安装包的真实包名归到四个目标应用之一；非目标返回 {@link Kind#NONE}。
     * 前缀匹配而非 equals：国内渠道包常在主包名后加后缀（.mobile / .lite / .oversea.gp）。
     */
    public static Kind of(String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return Kind.NONE;
        }
        // 抖音：主包 com.ss.android.ugc.aweme，渠道/极速变体带后缀（.mobile / .lite 等）
        if (pkg.startsWith("com.ss.android.ugc.aweme")) {
            return Kind.DOUYIN;
        }
        // 红果短剧：国内版 com.phoenix.read，谷歌版 com.phoenix.read.oversea.gp
        if (pkg.startsWith("com.phoenix.read")) {
            return Kind.DRAMA;
        }
        // 快手：主包 com.smile.gifmaker，极速版 com.kuaishou.nebula
        if (pkg.startsWith("com.smile.gifmaker") || pkg.startsWith("com.kuaishou.nebula")) {
            return Kind.KUAISHOU;
        }
        // 哔哩哔哩：主包 tv.danmaku.bili，HD tv.danmaku.bilibilihd，
        // 概念版/渠道版 com.bilibili.app.*（含真机实证的 com.bilibili.app.in），国际版 com.bilibili.intl
        if (pkg.startsWith("tv.danmaku.bili") || pkg.startsWith("com.bilibili.app.")
                || pkg.startsWith("com.bilibili.intl")) {
            return Kind.BILIBILI;
        }
        return Kind.NONE;
    }

    /** 是否为本模块要注入并处理的目标应用 */
    public static boolean isTarget(String pkg) {
        return of(pkg) != Kind.NONE;
    }

    /** 供诊断日志 / VideoAppProbe 的 label 使用，避免再各处硬编码字符串 */
    public static String label(Kind k) {
        switch (k) {
            case DOUYIN: return "douyin";
            case DRAMA: return "drama";
            case KUAISHOU: return "kuaishou";
            case BILIBILI: return "bilibili";
            default: return "unknown";
        }
    }

    /**
     * v3.8.17：节点树 dump 的日志文件名（应用拼名），覆盖全部 6 个目标 App。
     *
     * <p>与 {@link #of} 刻意分开：{@code of()} 只认进隐藏规则链路的四个 App，
     * 火龙漫剧 / 红果免费漫剧目前「只加作用域 + 抓树、不写隐藏规则」，不能混进
     * {@link Kind}，否则会被 {@code AppRules.of()} 误套现成规则。这里单独给一份
     * 「包名 → 拼名」映射，供 {@code ViewTreeDumper} 决定写哪个 {@code <拼名>.log}。</p>
     *
     * <p>包名前缀匹配与 {@link #of} 保持同一口径（渠道 / 变体包自动覆盖）。</p>
     */
    public static String treeLogName(String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return null;
        }
        // 抖音
        if (pkg.startsWith("com.ss.android.ugc.aweme")) {
            return "douyin";
        }
        // 红果短剧（com.phoenix.read，含谷歌版）
        if (pkg.startsWith("com.phoenix.read")) {
            return "hongguoduanju";
        }
        // 快手（含极速版）
        if (pkg.startsWith("com.smile.gifmaker") || pkg.startsWith("com.kuaishou.nebula")) {
            return "kuaishou";
        }
        // 哔哩哔哩（含 HD / 概念版 / 国际版）
        if (pkg.startsWith("tv.danmaku.bili") || pkg.startsWith("com.bilibili.app.")
                || pkg.startsWith("com.bilibili.intl")) {
            return "bilibili";
        }
        // 火龙漫剧（com.tencent.kairos，单开设置页）
        if (pkg.startsWith("com.tencent.kairos")) {
            return "huolong";
        }
        // 红果免费漫剧（com.kylin.read，归红果短剧设置页）
        if (pkg.startsWith("com.kylin.read")) {
            return "hongguomianju";
        }
        return null;
    }
}
