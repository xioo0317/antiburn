import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.android.antiburn.StaticGuard;
import com.android.antiburn.StaticGuard.Box;
import com.android.antiburn.StaticGuard.Decision;

/**
 * 通用静态区判定（StaticGuard）的 JVM 回归测试。
 *
 * <p>这套判定是护屏 v2 的地基：它决定"什么时候该动、动到哪一档"。
 * 阈值算错一个边界，用户就会在刷视频 89 秒时被盖一块黑条，或者在静态 30 分钟后仍然什么都没发生。
 * 纯逻辑 + 纯 JVM，能穷举边界，不需要真机。</p>
 */
public class StaticGuardTest {

    private static int pass = 0;
    private static int fail = 0;

    private static void check(boolean cond, String name, String detail) {
        if (cond) {
            pass++;
            System.out.println("  PASS  " + name + (detail.isEmpty() ? "" : "  — " + detail));
        } else {
            fail++;
            System.out.println("  FAIL  " + name + "  — " + detail);
        }
    }

    public static void main(String[] args) {
        System.out.println("StaticGuardTest —— 通用静态区判定");

        // 1. 档位边界：89.999s 还不能动，90s 整点开始微移
        StaticGuard g0 = new StaticGuard();
        check(g0.actionFor(0L) == StaticGuard.NONE, "0ms -> NONE", "");
        check(g0.actionFor(89_999L) == StaticGuard.NONE, "89.999s -> NONE", "差 1ms 都不许动");
        check(g0.actionFor(90_000L) == StaticGuard.SHIFT, "90s -> SHIFT", "");
        check(g0.actionFor(599_999L) == StaticGuard.SHIFT, "599.999s -> SHIFT", "");
        check(g0.actionFor(600_000L) == StaticGuard.DIM, "10min -> DIM", "");
        check(g0.actionFor(1_799_999L) == StaticGuard.DIM, "1_799_999 -> DIM", "");
        check(g0.actionFor(1_800_000L) == StaticGuard.MASK, "30min -> MASK", "");

        // 2. 连续采样到 90s，必须给出 SHIFT
        StaticGuard g1 = new StaticGuard();
        Box bar = new Box(0, 0, 1080, 120);
        long t0 = 1_000L;
        List<Decision> last = null;
        for (long t = 0; t <= 90_000L; t += 5_000L) {
            last = g1.onSample("com.ss.android.ugc.aweme", Collections.singletonList(bar), t0 + t);
        }
        check(last != null && last.size() == 1 && last.get(0).action == StaticGuard.SHIFT,
                "90s 连续静止 -> SHIFT", last == null ? "no decision" : last.toString());

        // 3. 只停 30s，什么都不做
        StaticGuard g2 = new StaticGuard();
        List<Decision> d2 = null;
        for (long t = 0; t <= 30_000L; t += 5_000L) {
            d2 = g2.onSample("com.a", Collections.singletonList(bar), t0 + t);
        }
        check(d2 != null && d2.size() == 1 && d2.get(0).action == StaticGuard.NONE,
                "30s 静止 -> NONE", "");

        // 4. 位移后计时重置：位置换了，不能继续按旧计时算
        StaticGuard g3 = new StaticGuard();
        for (long t = 0; t <= 80_000L; t += 5_000L) {
            g3.onSample("com.a", Collections.singletonList(bar), t0 + t);
        }
        Box moved = new Box(200, 0, 1280, 120);
        List<Decision> afterMove = g3.onSample("com.a", Collections.singletonList(moved), t0 + 85_000L);
        check(afterMove.size() == 1 && afterMove.get(0).action == StaticGuard.NONE
                        && afterMove.get(0).stableMs == 0L,
                "位移 200px -> 计时归零", afterMove.isEmpty() ? "no decision" : afterMove.toString());

        // 5. 断档（息屏 20s）后计时重置
        StaticGuard g4 = new StaticGuard();
        for (long t = 0; t <= 60_000L; t += 5_000L) {
            g4.onSample("com.a", Collections.singletonList(bar), t0 + t);
        }
        List<Decision> gap = g4.onSample("com.a", Collections.singletonList(bar), t0 + 80_000L);
        check(gap.size() == 1 && gap.get(0).stableMs == 0L,
                "断档 20s -> 计时归零", gap.isEmpty() ? "no decision" : gap.toString());

        // 6. 切换 App 后计时重置（后台 App 不渲染，不能把时长算进去）
        StaticGuard g5 = new StaticGuard();
        for (long t = 0; t <= 60_000L; t += 5_000L) {
            g5.onSample("com.a", Collections.singletonList(bar), t0 + t);
        }
        List<Decision> sw = g5.onSample("com.b", Collections.singletonList(bar), t0 + 65_000L);
        check(sw.size() == 1 && sw.get(0).stableMs == 0L, "切 App -> 计时归零", "");

        // 7. 连续缺席 2 帧后把 track 丢掉，退出 App 不残留
        StaticGuard g6 = new StaticGuard();
        for (long t = 0; t <= 90_000L; t += 5_000L) {
            g6.onSample("com.a", Collections.singletonList(bar), t0 + t);
        }
        check(g6.trackCount() == 1, "在场时 track=1", "count=" + g6.trackCount());
        g6.onSample("com.a", Collections.emptyList(), t0 + 95_000L);
        check(g6.trackCount() == 1, "缺席 1 帧仍保留", "count=" + g6.trackCount());
        g6.onSample("com.a", Collections.emptyList(), t0 + 100_000L);
        check(g6.trackCount() == 0, "缺席 2 帧后清除", "count=" + g6.trackCount());

        // 8. 用户说过"这块别动"的区域永远 NONE
        StaticGuard g7 = new StaticGuard();
        String key = StaticGuard.signature("com.a", bar, 8);
        g7.suppress(key);
        List<Decision> d7 = null;
        for (long t = 0; t <= 90_000L; t += 5_000L) {
            d7 = g7.onSample("com.a", Collections.singletonList(bar), t0 + t);
        }
        check(d7 != null && d7.size() == 1 && d7.get(0).action == StaticGuard.NONE,
                "抑制表命中 -> NONE", "");

        // 9. 区域合并：相接、包含、远离
        List<Box> merged = StaticGuard.merge(Arrays.asList(
                new Box(0, 0, 100, 50),
                new Box(0, 50, 100, 100)));
        check(merged.size() == 1 && merged.get(0).right == 100 && merged.get(0).bottom == 100,
                "上下相接 -> 合成一块", merged.toString());

        List<Box> nested = StaticGuard.merge(Arrays.asList(
                new Box(0, 0, 300, 300),
                new Box(50, 50, 100, 100)));
        check(nested.size() == 1, "包含关系 -> 合成一块", nested.toString());

        List<Box> apart = StaticGuard.merge(Arrays.asList(
                new Box(0, 0, 100, 100),
                new Box(400, 400, 500, 500)));
        check(apart.size() == 2, "互不相干 -> 保持两块", apart.toString());

        // 10. 面积过小的区域不参与判定（角标、小圆点）
        StaticGuard g8 = new StaticGuard();
        List<Decision> tiny = g8.onSample("com.a", Collections.singletonList(new Box(0, 0, 10, 10)), t0);
        check(tiny.isEmpty() && g8.trackCount() == 0, "10x10 忽略", "size=" + tiny.size());

        System.out.println();
        System.out.println("结果：PASS " + pass + " / FAIL " + fail);
        if (fail > 0) {
            System.exit(1);
        }
    }
}
