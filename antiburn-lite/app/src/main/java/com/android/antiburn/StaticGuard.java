package com.android.antiburn;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 通用静态区判定（护屏 v2 阶段二的核心，纯逻辑，不碰 Android 运行时）。
 *
 * <p>为什么不再逐 App 写规则：烧屏的成因只有一条——同一块区域长时间高亮且几乎不动。
 * 按"某 App 的某个节点"写规则，改版就失效，维护成本线性增长；按成因判定，
 * 短视频、阅读、地图、车机 HUD、输入法候选栏走的是同一套代码。</p>
 *
 * <p>输入是一帧帧的候选矩形（调用方从无障碍节点树 / 窗口布局取，本类不负责采样），
 * 输出是每个区域的处置建议：微移 → 降亮 → 隐藏。三档递进，默认从最轻的开始；
 * 用户说过"这块别动"的区域进 {@link #suppress} 抑制表，之后所有帧直接给 NONE。</p>
 *
 * <h3>判定口径（{@link Limits} 可调）</h3>
 * <list format="bullet">
 *   <item>位置与尺寸都没变，连续 {@code shiftMs}（默认 90s）→ 建议微移；</item>
 *   <item>连续 {@code dimMs}（默认 10min）→ 建议降亮；</item>
 *   <item>连续 {@code maskMs}（默认 30min）→ 建议隐藏。</item>
 * </list>
 *
 * <p>为什么先微移、再降亮、最后才隐藏：隐藏是破坏性的，用户一被挡住按钮就会卸载模块；
 * 微移只动 1~2px，人眼几乎无感，却能把轮廓磨平——这是收益/风险比最高的一档。</p>
 *
 * <p>抗抖动：区域签名按 {@code grid}（默认 8px）量化，1~2px 的布局抖动不会重置计时；
 * 真正的位移（比如换页、转屏）会换签名，计时从头开始，避免"其实已经换了内容还在计时"。</p>
 *
 * <p>断电与切换：两帧间隔超过 {@code gapMs}（默认 12s，含息屏、切后台）或包名变化，
 * 所有区域计时归零——后台 App 不渲染像素，不能算进烧屏时长。</p>
 */
public final class StaticGuard {

    /** 不做任何处置。 */
    public static final int NONE = 0;
    /** 周期平移 1~2px，不改布局。 */
    public static final int SHIFT = 1;
    /** 降低该区域亮度（压到约 85%），不动位置。 */
    public static final int DIM = 2;
    /** 遮盖 / 隐藏该区域。 */
    public static final int MASK = 3;

    /** 判定阈值。默认值按 OLED 常见烧屏时间尺度反推：90s 静止就开始微移，30min 才允许隐藏。 */
    public static final class Limits {
        public long shiftMs = 90_000L;
        public long dimMs = 600_000L;
        public long maskMs = 1_800_000L;
        /** 两帧间隔超过它算断档（息屏、切后台、采样被系统掐掉）。 */
        public long gapMs = 12_000L;
        /** 连续缺席几帧后丢弃该区域，避免退出 App 后旧计时一直挂着。 */
        public int missTicks = 2;
        /** 区域签名量化网格（px）。 */
        public int grid = 8;
        /** 小于这个面积的区域忽略（角标、小图标不值得为它加压）。 */
        public int minAreaPx = 400;
    }

    /**
     * 轻量矩形。
     *
     * <p>不用 {@code android.graphics.Rect}：那是 android.jar 里的空实现，纯 JVM 跑会直接抛
     * "Stub!"，判定逻辑就没法在测试里穷举边界。这里只要四个 int，几行方法，零依赖。</p>
     */
    public static final class Box {
        public int left;
        public int top;
        public int right;
        public int bottom;

        public Box(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public int width() {
            return Math.max(0, right - left);
        }

        public int height() {
            return Math.max(0, bottom - top);
        }

        public boolean isEmpty() {
            return width() <= 0 || height() <= 0;
        }

        public Box copy() {
            return new Box(left, top, right, bottom);
        }

        /** 并入另一个矩形（取并集）。 */
        public void union(Box o) {
            left = Math.min(left, o.left);
            top = Math.min(top, o.top);
            right = Math.max(right, o.right);
            bottom = Math.max(bottom, o.bottom);
        }

        /** 严格相交（不包含"只挨着"）。 */
        public boolean intersects(Box o) {
            return left < o.right && o.left < right && top < o.bottom && o.top < bottom;
        }

        public String toShortString() {
            return "[" + left + "," + top + "][" + right + "," + bottom + "]";
        }

        @Override
        public String toString() {
            return toShortString();
        }
    }

    /** 单个区域的判定结果。 */
    public static final class Decision {
        public final String key;
        public final String pkg;
        public final Box bounds;
        public final int action;
        public final long stableMs;

        Decision(String key, String pkg, Box bounds, int action, long stableMs) {
            this.key = key;
            this.pkg = pkg;
            this.bounds = new Box(bounds.left, bounds.top, bounds.right, bounds.bottom);
            this.action = action;
            this.stableMs = stableMs;
        }

        @Override
        public String toString() {
            return pkg + " " + bounds.toShortString() + " action=" + action + " stable=" + stableMs + "ms";
        }
    }

    /** 单个区域的计时状态。 */
    private static final class Track {
        long sinceMs;
        long lastSeenMs;
        int miss;
    }

    private final Limits limits;
    private final Map<String, Track> tracks = new LinkedHashMap<>();
    private final Set<String> suppressed = new HashSet<>();
    private String lastPkg;
    private long lastTickMs = -1L;

    public StaticGuard() {
        this(new Limits());
    }

    public StaticGuard(Limits limits) {
        this.limits = limits;
    }

    /**
     * 喂一帧采样。
     *
     * @param pkg   当前前台包名；为空时不参与判定（返回空表）
     * @param rects 本帧候选矩形（调用方从节点树/窗口布局取，允许重叠）
     * @param nowMs 单调时钟（{@code SystemClock.elapsedRealtime()}，不要用墙钟，改时间会跳）
     * @return 每个区域的处置建议，顺序与合并后的区域一致
     */
    public List<Decision> onSample(String pkg, List<Box> rects, long nowMs) {
        List<Decision> out = new ArrayList<>();
        if (pkg == null || pkg.isEmpty()) {
            return out;
        }
        List<Box> merged = merge(rects == null ? new ArrayList<>() : rects);

        boolean broken = lastTickMs < 0
                || nowMs - lastTickMs > limits.gapMs
                || (lastPkg != null && !lastPkg.equals(pkg));
        if (broken) {
            for (Track t : tracks.values()) {
                t.sinceMs = nowMs;
                t.miss = 0;
            }
        }
        lastPkg = pkg;
        lastTickMs = nowMs;

        Set<String> seen = new HashSet<>();
        for (Box r : merged) {
            if ((long) r.width() * r.height() < limits.minAreaPx) continue;
            String key = signature(pkg, r, limits.grid);
            seen.add(key);
            Track t = tracks.get(key);
            if (t == null) {
                t = new Track();
                t.sinceMs = nowMs;
                tracks.put(key, t);
            }
            t.lastSeenMs = nowMs;
            t.miss = 0;
        }

        Iterator<Map.Entry<String, Track>> it = tracks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Track> e = it.next();
            if (seen.contains(e.getKey())) continue;
            Track t = e.getValue();
            t.miss++;
            if (t.miss >= limits.missTicks) {
                it.remove();
            }
        }

        for (Box r : merged) {
            if ((long) r.width() * r.height() < limits.minAreaPx) continue;
            String key = signature(pkg, r, limits.grid);
            Track t = tracks.get(key);
            if (t == null) continue;
            long stable = nowMs - t.sinceMs;
            int action = actionFor(stable);
            if (action != NONE && suppressed.contains(key)) {
                action = NONE;
            }
            out.add(new Decision(key, pkg, r.copy(), action, stable));
        }
        return out;
    }

    /** 用户点了"这块别动"：之后该签名永远给 NONE。签名见 {@link #signature}。 */
    public void suppress(String key) {
        if (key != null && !key.isEmpty()) {
            suppressed.add(key);
        }
    }

    public boolean isSuppressed(String key) {
        return key != null && suppressed.contains(key);
    }

    public Set<String> suppressedKeys() {
        return new HashSet<>(suppressed);
    }

    public void clear() {
        tracks.clear();
        suppressed.clear();
        lastPkg = null;
        lastTickMs = -1L;
    }

    public int trackCount() {
        return tracks.size();
    }

    /** 当前会走到哪一档。纯函数，测试直接钉住边界。 */
    public int actionFor(long stableMs) {
        if (stableMs >= limits.maskMs) return MASK;
        if (stableMs >= limits.dimMs) return DIM;
        if (stableMs >= limits.shiftMs) return SHIFT;
        return NONE;
    }

    /**
     * 合并重叠 / 相接的矩形。
     *
     * <p>节点树里一块静态区域常被拆成几层（容器 + 文字 + 图标），不合并会得到七八个
     * 互相覆盖的小区域，各自计时、各自微移，视觉上反而乱。</p>
     */
    public static List<Box> merge(List<Box> src) {
        List<Box> out = new ArrayList<>();
        if (src == null) return out;
        for (Box r : src) {
            if (r == null || r.isEmpty()) continue;
            Box add = r.copy();
            boolean absorbed = false;
            for (Box o : out) {
                if (o.intersects(add) || touches(o, add)) {
                    o.union(add);
                    absorbed = true;
                    break;
                }
            }
            if (!absorbed) out.add(add);
        }
        // 一轮并完可能产生新的重叠，跑到稳定为止（区域数量是个位数，O(n²) 无所谓）
        boolean changed = true;
        while (changed && out.size() > 1) {
            changed = false;
            for (int i = 0; i < out.size() && !changed; i++) {
                for (int j = i + 1; j < out.size(); j++) {
                    Box a = out.get(i);
                    Box b = out.get(j);
                    if (a.intersects(b) || touches(a, b)) {
                        a.union(b);
                        out.remove(j);
                        changed = true;
                        break;
                    }
                }
            }
        }
        return out;
    }

    /**
     * 区域签名：包名 + 量化后的左/上/宽/高。
     *
     * <p>量化的作用是把 1~2px 的布局抖动吸收掉；真正换内容（换页、转屏、窗口高度变化）
     * 一定会换网格，计时因此重置。</p>
     */
    public static String signature(String pkg, Box r, int grid) {
        int g = Math.max(1, grid);
        int l = r.left / g;
        int t = r.top / g;
        int w = r.width() / g;
        int h = r.height() / g;
        return pkg + "@" + l + "," + t + "," + w + "," + h;
    }

    private static boolean touches(Box a, Box b) {
        // 含 1px 间隙的"相接"也算同一块
        return a.left <= b.right + 1 && b.left <= a.right + 1
                && a.top <= b.bottom + 1 && b.top <= a.bottom + 1;
    }
}
