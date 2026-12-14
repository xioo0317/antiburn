package com.android.antiburn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * v3.2.30 沙盒：四大视频 App 的路由 / 区域开关 / 通用设置语义。
 *
 * <p>这里的每一条都直接调真实生产代码，不是 grep 源码。重点钉住两类容易「看着对、实际错」的东西：</p>
 * <ul>
 *   <li>包名路由：抖音 / 红果 / 快手 / B站 的渠道包与变体必须归到正确 Kind，否则
 *       {@code XposedInit} 会把 B站当抖音、把红果当抖音，用错开关；</li>
 *   <li>设置语义：v3.8.0 起名单 / 引擎门控已删，改测动态作用域与纯加性配置的旧键兼容。</li>
 * </ul>
 */
@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 36, application = android.app.Application.class)
public class VideoSettingsSandboxTest {

    private boolean oldStatus;
    private String oldMode;
    private String oldEngine;
    private Set<String> oldList;

    @Before
    public void saveConfig() {
        oldStatus = Config.enableStatus;
        oldMode = Config.listMode;
        oldEngine = Config.engine;
        oldList = new HashSet<>(Config.list);
    }

    @After
    public void restoreConfig() {
        Config.enableStatus = oldStatus;
        Config.listMode = oldMode;
        Config.engine = oldEngine;
        Config.list = new HashSet<>(oldList);
    }

    // ------------------------------------------------------------------ 四大视频路由

    @Test
    public void routesDouyinMainAndChannelVariants() {
        assertEquals(VideoApps.Kind.DOUYIN, VideoApps.of("com.ss.android.ugc.aweme"));
        assertEquals(VideoApps.Kind.DOUYIN, VideoApps.of("com.ss.android.ugc.aweme.mobile"));
        assertEquals(VideoApps.Kind.DOUYIN, VideoApps.of("com.ss.android.ugc.aweme.lite"));
        assertEquals("douyin", VideoApps.label(VideoApps.Kind.DOUYIN));
    }

    @Test
    public void routesHongguoDomesticAndOversea() {
        assertEquals(VideoApps.Kind.DRAMA, VideoApps.of("com.phoenix.read"));
        assertEquals(VideoApps.Kind.DRAMA, VideoApps.of("com.phoenix.read.oversea.gp"));
        assertEquals("drama", VideoApps.label(VideoApps.Kind.DRAMA));
    }

    @Test
    public void routesKuaishouMainAndNebula() {
        assertEquals(VideoApps.Kind.KUAISHOU, VideoApps.of("com.smile.gifmaker"));
        assertEquals(VideoApps.Kind.KUAISHOU, VideoApps.of("com.kuaishou.nebula"));
        assertEquals("kuaishou", VideoApps.label(VideoApps.Kind.KUAISHOU));
    }

    @Test
    public void routesBilibiliAllKnownVariants() {
        assertEquals(VideoApps.Kind.BILIBILI, VideoApps.of("tv.danmaku.bili"));
        assertEquals(VideoApps.Kind.BILIBILI, VideoApps.of("tv.danmaku.bilibilihd"));
        assertEquals(VideoApps.Kind.BILIBILI, VideoApps.of("com.bilibili.app.in"));
        assertEquals(VideoApps.Kind.BILIBILI, VideoApps.of("com.bilibili.app.blue"));
        assertEquals(VideoApps.Kind.BILIBILI, VideoApps.of("com.bilibili.intl"));
        assertEquals("bilibili", VideoApps.label(VideoApps.Kind.BILIBILI));
    }

    @Test
    public void rejectsNonTargetPackagesAndEmptyNames() {
        assertEquals(VideoApps.Kind.NONE, VideoApps.of(null));
        assertEquals(VideoApps.Kind.NONE, VideoApps.of(""));
        assertEquals(VideoApps.Kind.NONE, VideoApps.of("com.tencent.mm"));
        assertEquals(VideoApps.Kind.NONE, VideoApps.of("com.android.systemui"));
        assertFalse(VideoApps.isTarget("com.tencent.mm"));
        assertTrue(VideoApps.isTarget("tv.danmaku.bili"));
        assertEquals("unknown", VideoApps.label(VideoApps.Kind.NONE));
    }

    // --------------------------------------------------- v3.8.17 节点树 dump 拼名映射（6 App）

    @Test
    public void treeLogNameCoversAllSixAppsAndVariants() {
        assertEquals("douyin", VideoApps.treeLogName("com.ss.android.ugc.aweme.mobile"));
        assertEquals("hongguoduanju", VideoApps.treeLogName("com.phoenix.read.oversea.gp"));
        assertEquals("kuaishou", VideoApps.treeLogName("com.kuaishou.nebula"));
        assertEquals("bilibili", VideoApps.treeLogName("com.bilibili.app.in"));
        // 火龙 / 红果免费漫剧：抓树目标但不进隐藏规则 Kind
        assertEquals("huolong", VideoApps.treeLogName("com.tencent.kairos"));
        assertEquals("hongguomianju", VideoApps.treeLogName("com.kylin.read"));
        assertEquals(VideoApps.Kind.NONE, VideoApps.of("com.tencent.kairos"));
        assertEquals(VideoApps.Kind.NONE, VideoApps.of("com.kylin.read"));
    }

    @Test
    public void treeLogNameRejectsNonDumpTargets() {
        assertEquals(null, VideoApps.treeLogName(null));
        assertEquals(null, VideoApps.treeLogName(""));
        assertEquals(null, VideoApps.treeLogName("com.android.systemui"));
        assertEquals(null, VideoApps.treeLogName("com.tencent.mm"));
    }

    // ------------------------------------------------------------------ 通用设置语义







    @Test
    public void listModeNormalizationCoversLegacyAliases() {
        assertEquals(ConfStore.MODE_WHITE, ConfStore.normMode(null));
        assertEquals(ConfStore.MODE_WHITE, ConfStore.normMode("white"));
        assertEquals(ConfStore.MODE_BLACK, ConfStore.normMode("blacklist"));
        assertEquals(ConfStore.MODE_BLACK, ConfStore.normMode(" 黑名单 "));
        assertEquals(ConfStore.MODE_OFF, ConfStore.normMode("关闭"));
        assertEquals(ConfStore.MODE_WHITE, ConfStore.normMode("unknown"));
    }

    @Test
    public void engineNormalizationCoversLegacyAliases() {
        assertEquals(ConfStore.ENGINE_LSPOSED, ConfStore.normEngine(null));
        assertEquals(ConfStore.ENGINE_LSPOSED, ConfStore.normEngine("unknown"));
        assertEquals(ConfStore.ENGINE_OVERLAY, ConfStore.normEngine("overlay"));
        assertEquals(ConfStore.ENGINE_OVERLAY, ConfStore.normEngine("a11y"));
        assertEquals(ConfStore.ENGINE_OVERLAY, ConfStore.normEngine("遮盖"));
    }

    @Test
    public void readListsMigratesOldBlacklistOnlyConfigToWhite() {
        ConfStore.Lists old = ConfStore.readLists("blacklist=com.foo.com,com.bar.com\n");
        assertEquals(ConfStore.MODE_WHITE, old.mode);
        assertEquals(set("com.foo.com", "com.bar.com"), old.white);
        assertTrue(old.black.isEmpty());
        assertEquals(old.white, old.active());
    }

    @Test
    public void readListsKeepsExplicitBlackModeAndActiveList() {
        ConfStore.Lists lists = ConfStore.readLists(
                "list_mode=black\nwhitelist=com.white\nblacklist=com.black.com\n");
        assertEquals(ConfStore.MODE_BLACK, lists.mode);
        assertEquals(set("com.white"), lists.white);
        assertEquals(set("com.black.com"), lists.black);
        assertEquals(lists.black, lists.active());
    }

    @Test
    public void whitelistParserAcceptsChineseAndAsciiSeparators() {
        assertEquals(set("com.a", "com.b", "com.c", "com.d"),
                ConfStore.parseWhitelist("com.a,com.b，com.c；com.d;"));
        assertTrue(ConfStore.parseWhitelist("   \n , ， ").isEmpty());
    }

    @Test
    public void defaultConfigDeclaresAllFourVideoAppsAndKeepsThemOff() {
        String d = ConfStore.defaultContent();
        for (String key : Arrays.asList(
                "enable_douyin_top", "enable_douyin_bottom", "enable_douyin_like",
                "enable_douyin_right_top", "enable_douyin_left_top",
                "enable_drama_top", "enable_drama_bottom", "enable_drama_like",
                "enable_drama_right_top", "enable_drama_left_top", "enable_drama_swipe",
                "enable_kuaishou", "enable_bilibili",
                "enable_ks_right", "enable_ks_top", "enable_ks_bottom", "enable_ks_corner",
                "enable_bili_right", "enable_bili_top", "enable_bili_bottom", "enable_bili_corner")) {
            assertTrue("默认配置缺键 " + key, d.contains(key + "="));
        }
        assertTrue(d.contains("enable_kuaishou=0"));
        assertTrue(d.contains("enable_bilibili=0"));
    }



    // ------------------------------------------------------------------ v3.8.x 现行语义

    @Test
    public void dynamicScopeNeedsNoListGate() {
        // v3.8.0：生效名单与运行引擎整条链路已删，由 LSPosed 动态作用域决定注不注入；
        // 旧字段只为兼容旧 conf 保留，Config 不再有 shouldIntervene 门控。
        String d = ConfStore.defaultContent();
        assertTrue(d.contains("ui_style=coloros"));
        assertEquals(ConfStore.ENGINE_LSPOSED, ConfStore.normEngine(null));
    }

    @Test
    public void quickSettingsKeyIsAdditiveAndOffByDefault() {
        // v3.8.1：功能页「快手 › 快捷设置」开关，默认关，纯加性不碰任何旧键。
        assertTrue(ConfStore.defaultContent().contains("enable_ks_quick_settings=0"));
        assertFalse(Config.enableKsQuickSettings);
    }

    @Test
    public void v3818KeysAreAdditiveAndOffByDefault() {
        // v3.8.18：红包隐藏开关默认关、抓树目标默认空，纯加性不碰任何旧键。
        String d = ConfStore.defaultContent();
        assertTrue(d.contains("enable_ks_hide_red_packet=0"));
        assertTrue(d.contains("tree_dump_target="));
        assertFalse(Config.enableKsHideRedPacket);
        assertEquals("", Config.treeDumpTarget);
        // 六应用拼名映射完整，且与隐藏规则 Kind 刻意分离。
        assertEquals("douyin", VideoApps.treeLogName("com.ss.android.ugc.aweme"));
        assertEquals("kuaishou", VideoApps.treeLogName("com.smile.gifmaker"));
        assertEquals("bilibili", VideoApps.treeLogName("tv.danmaku.bili"));
        assertEquals("hongguoduanju", VideoApps.treeLogName("com.phoenix.read"));
        assertEquals("huolong", VideoApps.treeLogName("com.tencent.kairos"));
        assertEquals("hongguomianju", VideoApps.treeLogName("com.kylin.read"));
    }

    @Test
    public void v3819ShareKeyIsAdditiveAndOffByDefault() {
        // v3.8.19/v3.8.20：快手右侧互动栏隐藏开关默认关，纯加性不碰任何旧键。
        String d = ConfStore.defaultContent();
        assertTrue(d.contains("enable_ks_hide_share=0"));
        assertFalse(Config.enableKsHideShare);
        // v3.8.20：目标改为右侧操作栏根容器 group_right_action_bar_root_layout，整条 GONE。
        assertTrue(d.contains("tree_dump_target="));   // 证明新增键未挤掉相邻键
    }

    @Test
    public void v3822TopBarKeyIsAdditiveAndOffByDefault() {
        // v3.8.22：快手精选顶栏隐藏开关默认关，纯加性不碰任何旧键。
        String d = ConfStore.defaultContent();
        assertTrue(d.contains("enable_ks_hide_top_bar=0"));
        assertFalse(Config.enableKsHideTopBar);
        assertTrue(d.contains("tree_dump_target="));   // 证明新增键未挤掉相邻键
    }

    private static Set<String> set(String... items) {
        return new HashSet<>(Arrays.asList(items));
    }
}
