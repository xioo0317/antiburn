package com.android.antiburn;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Process;
import android.util.Base64;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * LSPosed 作用域自检（只读，不改配置）。
 *
 * <p><b>为什么需要它</b>：真机日志里 {@code inject=douyin:0 drama:0 kuaishou:0
 * bilibili:0 hookdiag:0} 连续多版成立，而 {@code INJECTED SystemUI} 一直都在。
 * 模块自己的 {@code SCOPE targets=…} 只是 arrays.xml 里声明过的包名，<b>不等于</b>
 * LSPosed 的实际作用域；LSPosed 只往「管理器里给本模块勾选过」的包里注入。
 * 作用域没勾，{@link DouyinHook} 一行都跑不到，位置微移自然无从谈起 ——
 * 用户看到的就是「不管怎么改都没反应」。</p>
 *
 * <p><b>v2.8.5 的关键修正</b>：v2.8.4 用 {@code sqlite3} 命令行读配置库，而绝大多数
 * Android 设备（含真机 OPPO）根本没有 sqlite3 二进制，于是自检永远停在
 * {@code sqlite3=missing}，作用域内容一次都没读出来过。这里改成 --root 复制配置库
 * 到应用私有目录，再用系统自带的 {@code SQLiteDatabase} 打开查询，不依赖任何外部命令。</p>
 *
 * <p><b>为什么只读不写</b>：直接往 {@code modules_config.db} 里 INSERT 看似省事，
 * 但 LSPosed 的服务端在启动时把作用域读进内存、并与 WAL 共用同一份文件，外部写入
 * 既要处理属主 / SELinux / WAL 一致性，又可能让管理器下次启动时判定配置损坏。
 * 勾选作用域在管理器里只需几步，风险却全在用户设备上，不值得代劳。这里只负责
 * <b>把真相读出来并说清楚缺哪几个</b>。</p>
 */
final class LspScope {

    static final String MODULE = "com.android.antiburn";

    /** 各版本 LSPosed 的配置库位置，按存在性取第一个。 */
    private static final String[] DBS = {
            "/data/adb/lspd/config/modules_config.db",
            "/data/adb/modules/lsposed/config/modules_config.db",
            "/data/adb/modules/zygisk_lsposed/config/modules_config.db",
    };

    /**
     * v3.0.23：目标包名（含常见渠道包），用于从 LSPosed 日志里判断注入命中。
     *
     * <p>v3.8.8：这里只放四类已适配 Hook 的视频 App。系统界面与两个漫剧 App 只是
     * 推荐作用域条目、暂无隐藏规则，若加进来 {@link #notInjected} 会把「日志里
     * 永远没有加载记录」误判成注入失败，属于规则未适配而非框架问题。</p>
     */
    private static final String[] VIDEO_PKGS = {
            // v3.5.2：补全四家的渠道包。少一个包名，LSPosed 日志里明明有注入记录也认不出来，
            // 首页就会显示「未检测到注入」—— 这正是 id 104（vivo，B站 国际版 com.bilibili.app.in）
            // 反馈「LSP 没识别到」的直接原因。
            "com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme.lite",
            "com.ss.android.ugc.aweme.mobile",
            "com.phoenix.read", "com.phoenix.read.oversea.gp",
            "com.smile.gifmaker", "com.kuaishou.nebula",
            "tv.danmaku.bili", "tv.danmaku.bilibilihd",
            "com.bilibili.app", "com.bilibili.intl",
    };

    /**
     * v3.0.23：LSPosed 日志里的注入命中缓存。
     *
     * <p>为什么不能只信 {@code ENTER}：{@code ENTER} 是 {@code diagForce} 往
     * {@code /storage/emulated/0} 下的共享日志追加，需要 root；SystemUI 是 system uid
     * 写得进去，抖音/红果这些普通应用 uid 的进程写不进去。于是共享日志里永远只有
     * {@code sysui,sys,self}，自检却据此断言「四个 App 一个都没命中、LSPosed 没加载模块」——
     * 这是证据缺失，不是注入失败。LSPosed 自己的 modules.log 由 root 服务写，
     * 应用侧 su 读得到，才是可信口径。</p>
     */
    private static volatile Set<String> logHits;
    private static volatile long logHitsAt;

    /** 预热只跑一次 su，别在 UI 线程等。 */
    private static final java.util.concurrent.ExecutorService LOG_EXEC =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    private LspScope() {
    }

    /** v3.0.23：后台预热 LSPosed 日志命中；可重复调用，5 分钟内直接命中缓存。 */
    static void warmLogHits(Context ctx) {
        LOG_EXEC.execute(() -> lspdLogHits(ctx, false));
    }

    /** UI 线程可用的只读版本：只取缓存，绝不跑 su。 */
    static Set<String> logHitsCached() {
        Set<String> s = logHits;
        return s == null ? java.util.Collections.emptySet() : s;
    }

    /** 日志一行用的简写：douyin,drama… ；没命中返回 none。 */
    static String logHitsShort() {
        Set<String> s = logHits;
        if (s == null || s.isEmpty()) {
            return "none";
        }
        StringBuilder sb = new StringBuilder();
        for (String p : s) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(zh(p));
        }
        return sb.toString();
    }

    /** 读 LSPosed 日志里的注入命中（含模块名与目标包名的行），缓存 5 分钟。 */
    static Set<String> lspdLogHits(Context ctx, boolean force) {
        long now = System.currentTimeMillis();
        Set<String> c = logHits;
        if (!force && c != null && now - logHitsAt < 5 * 60_000L) {
            return c;
        }
        Set<String> hits = new LinkedHashSet<>();
        String out = lspLogTail();
        if (!out.isEmpty()) {
            for (String line : out.split("\n")) {
                if (!(line.contains(MODULE) || line.contains("antiburn"))) {
                    continue;
                }
                for (String p : VIDEO_PKGS) {
                    if (line.contains(p)) {
                        hits.add(p);
                    }
                }
            }
        }
        logHits = hits;
        logHitsAt = now;
        return hits;
    }

    /** 一次自检的结论；字段全部为 null / 空时看 {@link #error}。 */
    static final class Report {
        String db;
        String error;
        boolean copied;
        boolean opened;
        /** 本模块是否已在 LSPosed 里登记并启用。 */
        boolean registered;
        /**
         * API 102（libxposed）静态作用域：作用域写在模块包里的
         * META-INF/xposed/scope.list，管理器里没有「勾选」这一步。
         * 此时 registered 直接按模块自声明成立，不再依赖配置库里有行。
         */
        boolean staticScope;
        /** 旧版 LSPosed 的 modules 主键，新版没有这一列，仅在 scope 用 mid 关联时启用。 */
        int mid = -1;
        final Set<String> scope = new LinkedHashSet<>();
        final Set<String> installed = new LinkedHashSet<>();
        final Set<String> missing = new LinkedHashSet<>();

        boolean ok() {
            return opened && registered && (error == null || error.isEmpty());
        }
    }

    private static String findDb() {
        for (String p : DBS) {
            String out = ConfStore.execSuCapture("test -f \"" + p + "\" && echo yes || echo no");
            if (out != null && out.trim().equals("yes")) {
                return p;
            }
        }
        return null;
    }

    /**
     * 把配置库（含 WAL / SHM）复制到应用私有目录。
     *
     * <p><b>v2.8.6 的关键修正</b>：v2.8.5 用 {@code cp} + {@code chown} + {@code restorecon}
     * 把文件搬进私有目录，真机上 {@code SQLiteDatabase.openDatabase} 抛
     * {@code SQLiteException}（日志里 {@code error=open:SQLiteException}）——
     * 属主改了、SELinux context 却没落到应用自己的标签上，进程依旧读不了。</p>
     *
     * <p>现在改成：root 端只做 {@code base64 -w0} 输出字节，<b>文件由应用进程自己创建</b>。
     * 自己创建的文件天然带 {@code app_data_file} 标签和本 uid，不再需要任何 chown/restorecon。
     * WAL 一并搬过来，SQLite 打开时会自动重放，避免漏掉「刚勾选、还没 checkpoint」的作用域。</p>
     */
    private static File stage(Context ctx, String db) {
        File dir = new File(ctx.getFilesDir(), "lspdb");
        if (!dir.exists() && !dir.mkdirs()) {
            return null;
        }
        File copy = new File(dir, "modules_config.db");
        if (!pull(db, copy)) {
            return null;
        }
        // WAL / SHM 是可选件：没有就跳过，有就必须同名放好，否则打开时读到旧快照
        pull(db + "-wal", new File(dir, "modules_config.db-wal"));
        pull(db + "-shm", new File(dir, "modules_config.db-shm"));
        return copy.exists() && copy.length() > 0 ? copy : null;
    }

    /**
     * 用 root 把 src 以 base64 读出来，再由本进程写进 dst。
     *
     * <p>不用 {@code cp} 是为了绕开 SELinux：私有目录里的文件必须由应用自己创建，
     * 否则即便 uid 对了，标签不对照样 {@code EACCES}。</p>
     */
    private static boolean pull(String src, File dst) {
        String b64 = ConfStore.execSuCapture(
                "base64 -w0 '" + src + "' 2>/dev/null", 20_000L);
        if (b64 == null) {
            return false;
        }
        b64 = b64.trim();
        if (b64.isEmpty()) {
            return false;
        }
        try {
            byte[] data = Base64.decode(b64, Base64.DEFAULT);
            if (data.length == 0) {
                return false;
            }
            try (FileOutputStream fos = new FileOutputStream(dst, false)) {
                fos.write(data);
                fos.flush();
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 打开副本数据库。
     *
     * <p><b>v2.8.8 的根因修正</b>：v2.8.5 / v2.8.6 都用 {@code OPEN_READONLY} 打开，
     * 而 LSPosed 的配置库是 <b>WAL 模式</b>。WAL 库在只读句柄下必须先建立
     * {@code <db>-shm} 共享内存索引，只读打开建不了这个文件，SQLite 直接返回
     * {@code SQLITE_CANTOPEN(14)}，Java 侧抛基类 {@code SQLiteException} ——
     * 日志里那句 {@code error=open:SQLiteException} 与 SELinux、属主、chcon 全都无关，
     * 前两版一直往权限方向查，方向错了。</p>
     *
     * <p>副本位于应用私有目录，改为 {@code OPEN_READWRITE} 打开：SQLite 能正常建 shm、
     * 重放 WAL，读到的也是「刚勾完还没 checkpoint」的最新作用域；原库在
     * {@code /data/adb/lspd/} 下，改的是副本，管理器那份不受任何影响。</p>
     *
     * <p>若 READWRITE 仍失败，多半是搬过来的 WAL/SHM 是被写了一半的快照，
     * 删掉让 SQLite 用主文件 + 新建 shm 再来一次。</p>
     */
    private static SQLiteDatabase open(File copy) {
        try {
            return SQLiteDatabase.openDatabase(copy.getAbsolutePath(), null,
                    SQLiteDatabase.OPEN_READWRITE);
        } catch (Throwable first) {
            new File(copy.getPath() + "-wal").delete();
            new File(copy.getPath() + "-shm").delete();
            return SQLiteDatabase.openDatabase(copy.getAbsolutePath(), null,
                    SQLiteDatabase.OPEN_READWRITE);
        }
    }

    /** {@code modules} 表里存包名的列；不同 LSPosed 版本列名有过变化，按 pragma 现查。 */
    /** 读一张表的全部列名。不同 LSPosed 版本表结构不一样，一律现查，不写死。 */
    private static List<String> columns(SQLiteDatabase d, String table) {
        List<String> cols = new ArrayList<>();
        try (Cursor c = d.rawQuery("pragma table_info(" + table + ")", null)) {
            while (c.moveToNext()) {
                String n = c.getString(c.getColumnIndexOrThrow("name"));
                if (n != null && !n.isEmpty()) {
                    cols.add(n);
                }
            }
        } catch (Throwable ignored) {
        }
        return cols;
    }

    /** 从列名里挑出「存模块包名」的那一列。 */
    private static String pickPkgColumn(List<String> cols) {
        if (cols.contains("module_pkg_name")) {
            return "module_pkg_name";
        }
        if (cols.contains("pkg_name")) {
            return "pkg_name";
        }
        for (String c : cols) {
            if (c.contains("pkg")) {
                return c;
            }
        }
        return null;
    }

    /** 把列名清单拼成 `(a,b,c)`，用于把真实表结构写进错误信息。 */
    private static String join(List<String> cols) {
        StringBuilder sb = new StringBuilder("(");
        for (String c : cols) {
            if (sb.length() > 1) {
                sb.append(',');
            }
            sb.append(c);
        }
        return sb.append(')').toString();
    }

    /** 按给定条件取作用域里的应用包名。 */
    private static void readScope(SQLiteDatabase d, Report r, String where, String[] args) {
        try (Cursor c = d.rawQuery("select app_pkg_name from scope where " + where, args)) {
            while (c.moveToNext()) {
                String s = c.getString(0);
                if (s != null && !s.trim().isEmpty()) {
                    r.scope.add(s.trim());
                }
            }
        }
    }

    /** modules 表里实际登记了哪些模块，用于「本模块没启用」时给出旁证。 */
    private static List<String> moduleNames(SQLiteDatabase d, String col) {
        List<String> out = new ArrayList<>();
        try (Cursor c = d.rawQuery("select " + col + " from modules limit 12", null)) {
            while (c.moveToNext()) {
                String s = c.getString(0);
                if (s != null && !s.trim().isEmpty()) {
                    out.add(s.trim());
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static boolean hasTable(SQLiteDatabase d, String table) {
        try (Cursor c = d.rawQuery(
                "select name from sqlite_master where type='table' and name=?", new String[]{table})) {
            return c.moveToFirst();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 设备上真实安装的目标应用包名（渠道包 / 海外版都算），用于精确比对作用域。 */
    private static Set<String> installedTargets(Context ctx) {
        Set<String> out = new LinkedHashSet<>();
        try {
            List<PackageInfo> list = ctx.getPackageManager().getInstalledPackages(0);
            if (list != null) {
                for (PackageInfo pi : list) {
                    if (pi != null && VideoApps.isTarget(pi.packageName)) {
                        out.add(pi.packageName);
                    }
                }
            }
        } catch (Throwable ignored) {
            // 部分 ROM 即便声明了 QUERY_ALL_PACKAGES 也只返回可见包，走下面的 su 兜底
        }
        // v3.5.2：getInstalledPackages 在国内 ROM 上常被「应用列表可见性」卡住，
        // 真机日志 id 104 只回了 1 个 B站 国际版，看起来像「用户只装了 B站」。
        // 少于 2 个就补一次 pm list（有 root 才成功，失败不影响已有结果）。
        if (out.size() < 2) {
            String pm = ConfStore.execSuCapture("pm list packages 2>/dev/null");
            if (pm != null) {
                for (String line : pm.split("\\n")) {
                    String p = line.trim();
                    if (p.startsWith("package:")) {
                        p = p.substring(8).trim();
                    }
                    if (VideoApps.isTarget(p)) {
                        out.add(p);
                    }
                }
            }
        }
        return out;
    }

    /** 读作用域并算出缺口；任何一步失败都写进 error，不抛异常。 */
    static Report probe(Context ctx) {
        Report r = new Report();
        try {
            r.db = findDb();
            if (r.db == null) {
                r.error = "no-db";
                return finish(ctx, r);
            }
            if (ctx == null) {
                r.error = "no-context";
                return finish(ctx, r);
            }
            File copy = stage(ctx, r.db);
            if (copy == null) {
                r.error = "su-denied";
                return finish(ctx, r);
            }
            r.copied = true;
            SQLiteDatabase d = null;
            try {
                d = open(copy);
                r.opened = true;

                // ---- modules：只确认本模块已登记，不再假设存在 mid 列 ----
                // v2.8.8 之前写死 `select mid from modules`，真机直接报
                // `no such column: mid` —— 新版 LSPosed 的 modules 表以
                // module_pkg_name 为主键，压根没有自增 mid。
                if (!hasTable(d, "modules")) {
                    r.error = "schema:no-modules";
                    return finish(ctx, r);
                }
                List<String> mcols = columns(d, "modules");
                String mcol = pickPkgColumn(mcols);
                if (mcol == null) {
                    r.error = "schema:modules" + join(mcols);
                    return finish(ctx, r);
                }
                try (Cursor c = d.rawQuery(
                        "select 1 from modules where " + mcol + "=? limit 1", new String[]{MODULE})) {
                    r.registered = c.moveToFirst();
                }
                if (!r.registered) {
                    // modules 里查不到本模块名时，把实际登记过的模块打出来 ——
                    // 常见于包名被改过、或用户在管理器里根本没启用。
                    r.error = "unregistered" + join(moduleNames(d, mcol));
                    return finish(ctx, r);
                }

                // ---- scope：新版按 module_pkg_name 关联，旧版按 mid ----
                if (!hasTable(d, "scope")) {
                    r.error = "schema:no-scope";
                    return finish(ctx, r);
                }
                List<String> scols = columns(d, "scope");
                if (scols.contains("module_pkg_name")) {
                    readScope(d, r, "module_pkg_name=?", new String[]{MODULE});
                } else if (scols.contains("mid") && mcols.contains("mid")) {
                    try (Cursor c = d.rawQuery(
                            "select mid from modules where " + mcol + "=? limit 1",
                            new String[]{MODULE})) {
                        if (c.moveToFirst()) {
                            r.mid = c.getInt(0);
                        }
                    }
                    if (r.mid <= 0) {
                        r.error = "schema:no-mid";
                        return finish(ctx, r);
                    }
                    readScope(d, r, "mid=?", new String[]{String.valueOf(r.mid)});
                } else {
                    // 两种关联方式都对不上：把真实列名带回去，下一版据此适配，
                    // 不要再靠猜。
                    r.error = "schema:scope" + join(scols);
                    return finish(ctx, r);
                }
            } catch (Throwable t) {
                // v2.8.8：只记异常类名会把 SQLITE_CANTOPEN(14)、文件损坏、schema 不符
                // 全糊成一句 SQLiteException，够不着根因。带上 message 与副本字节数。
                String msg = t.getMessage();
                if (msg == null) {
                    msg = "";
                }
                msg = msg.replace('\n', ' ').trim();
                if (msg.length() > 90) {
                    msg = msg.substring(0, 90);
                }
                r.error = "open:" + t.getClass().getSimpleName()
                        + ":" + msg + ":len=" + copy.length();
            } finally {
                if (d != null) {
                    try {
                        d.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
            r.installed.addAll(installedTargets(ctx));
            for (String p : r.installed) {
                if (!r.scope.contains(p)) {
                    r.missing.add(p);
                }
            }
            return finish(ctx, r);
        } catch (Throwable t) {
            r.error = "error:" + t.getClass().getSimpleName();
            return finish(ctx, r);
        }
    }

    /**
     * probe 的唯一出口：先看是不是 API 102 的静态作用域模块，再算「装了但没勾」的缺口。
     *
     * <p>libxposed 模块的作用域写在包里的 scope.list，管理器里没有可勾选的 scope 行，
     * 配置库也往往根本没有本模块记录 —— 旧口径会把它判成「没启用模块」，
     * 用户照着提示去 LSPosed 里找「勾选项」只会更迷路。这里以模块自声明为准。</p>
     */
    private static Report finish(Context ctx, Report r) {
        if (!r.registered) {
            applyStaticScope(ctx, r);
        }
        try {
            r.installed.addAll(installedTargets(ctx));
            for (String p : r.installed) {
                if (!r.scope.contains(p)) {
                    r.missing.add(p);
                }
            }
        } catch (Throwable ignored) {
            // 装了什么列不出来，不影响已读到的结论
        }
        return r;
    }

    /** 读本应用 APK 里的 META-INF/xposed/{module.prop,scope.list}，静态作用域才算数。 */
    private static void applyStaticScope(Context ctx, Report r) {
        if (ctx == null) {
            return;
        }
        try {
            java.io.File apk = new java.io.File(ctx.getApplicationInfo().sourceDir);
            java.util.zip.ZipFile zip = new java.util.zip.ZipFile(apk);
            try {
                java.util.zip.ZipEntry prop = zip.getEntry("META-INF/xposed/module.prop");
                java.util.zip.ZipEntry list = zip.getEntry("META-INF/xposed/scope.list");
                if (prop == null || list == null) {
                    return;
                }
                boolean isStatic = false;
                java.io.BufferedReader br = new java.io.BufferedReader(
                        new java.io.InputStreamReader(zip.getInputStream(prop), "UTF-8"));
                try {
                    String line;
                    while ((line = br.readLine()) != null) {
                        if (line.trim().equals("staticScope=true")) {
                            isStatic = true;
                        }
                    }
                } finally {
                    br.close();
                }
                if (!isStatic) {
                    return;
                }
                java.util.Set<String> declared = new LinkedHashSet<>();
                br = new java.io.BufferedReader(
                        new java.io.InputStreamReader(zip.getInputStream(list), "UTF-8"));
                try {
                    String line;
                    while ((line = br.readLine()) != null) {
                        String p = line.trim();
                        if (!p.isEmpty()) {
                            declared.add(p);
                        }
                    }
                } finally {
                    br.close();
                }
                if (declared.isEmpty()) {
                    return;
                }
                r.staticScope = true;
                r.registered = true;
                r.error = null;
                r.scope.addAll(declared);
            } finally {
                zip.close();
            }
        } catch (Throwable ignored) {
            // 读不到就维持旧口径，不要伪造「已启用」
        }
    }

    /**
     * v3.5.3：已勾选作用域里、但 LSPosed 日志中没有加载记录的目标包。
     *
     * <p>只对四个视频 App 生效（SystemUI 的加载记录不在 modules.log 的包名维度里，
     * 拿它判断会一直误报）。返回逗号分隔的包名；全部都有记录或没有可判定的包时返回 null。</p>
     */
    private static String notInjected(Set<String> scope, Set<String> hits) {
        if (scope == null || scope.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (String pkg : scope) {
            if (!VideoApps.isTarget(pkg)) {
                continue;
            }
            boolean seen = false;
            for (String h : hits) {
                // 互为前缀即可：证据表存的是 com.bilibili.app / com.bilibili.intl，
                // 作用域里写的是 com.bilibili.app.in，两边都不完整。
                if (h.equals(pkg) || h.startsWith(pkg + ".") || pkg.startsWith(h + ".")) {
                    seen = true;
                    break;
                }
            }
            if (!seen) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(pkg);
            }
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private static String zh(String pkg) {
        // v3.8.8：推荐作用域里的非视频 App 也要有中文名（诊断列表 / 日志命中摘要）。
        if ("com.android.systemui".equals(pkg)) return "系统界面";
        if (pkg != null && pkg.startsWith("com.kylin.read")) return "红果免费漫剧";
        if (pkg != null && pkg.startsWith("com.tencent.kairos")) return "火龙漫剧";
        switch (VideoApps.of(pkg)) {
            case DOUYIN: return "抖音";
            case DRAMA: return "红果";
            case KUAISHOU: return "快手";
            case BILIBILI: return "B站";
            default: return "其它";
        }
    }

    private static String join(Set<String> s) {
        StringBuilder sb = new StringBuilder();
        for (String x : s) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(x);
        }
        return sb.toString();
    }

    /**
     * v3.4.37：ensure 结果缓存窗口。
     *
     * <p>旧版每次调用（注入状态卡 15 秒一刷、功能页每次进入）都要：三次 su pull 把 LSPosed
     * 配置库复制到私有目录 → 打开 SQLite 走一遍 schema 探测 → 全量 getInstalledPackages
     * → 查不到再 fork 一次 `pm list packages`。单次几百毫秒、还要过 root 授权链，
     * 而作用域在用户手动勾选前根本不会变，15 秒重查一次纯属把电和 root fork 次数烧掉。</p>
     *
     * <p>成功缓存 {@link #ENSURE_OK_TTL}；失败（root 未授权 / 找不到库 / 未启用）缓存
     * {@link #ENSURE_ERR_TTL} —— 这类结论不会自己变好，用户改完一定会回来点
     * 「作用域自检」，那条路径先 {@link #invalidateEnsure()}。</p>
     */
    private static final long ENSURE_OK_TTL = 60_000L;
    private static final long ENSURE_ERR_TTL = 5 * 60_000L;
    private static volatile String ensureText;
    private static volatile long ensureAt = 0L;
    private static volatile boolean ensureErr;

    /** 让下一次 ensure 真的重新 probe（用户点自检 / 保存过 LSPosed 作用域后调用）。 */
    static void invalidateEnsure() {
        ensureAt = 0L;
        ensureText = null;
    }

    /** 单行日志版本：字段短、可 grep，便于用户把一行贴回来定位。 */
    static String ensure(Context ctx) {
        long now = System.currentTimeMillis();
        String cached = ensureText;
        if (cached != null && now - ensureAt < (ensureErr ? ENSURE_ERR_TTL : ENSURE_OK_TTL)) {
            return cached;
        }
        String text = buildEnsure(ctx);
        Report r = lastReport;   // buildEnsure 顺手留下的原始结论
        ensureText = text;
        ensureErr = r != null && r.error != null;
        ensureAt = now;
        return text;
    }

    /** v3.4.37：buildEnsure 的原始结论，只用于判断「该缓存多久」。 */
    private static volatile Report lastReport;

    /**
     * v3.5.3：最近一次自检读到的已勾选作用域（只读快照，UI 用来区分
     * 「作用域没勾」和「勾了但进程没重启」这两种完全不同的「未检测到」）。
     */
    static Set<String> scopedTargetsCached() {
        Report r = lastReport;
        if (r == null || r.scope == null || r.scope.isEmpty()) {
            return java.util.Collections.emptySet();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String p : r.scope) {
            if (VideoApps.isTarget(p)) {
                out.add(p);
            }
        }
        return out;
    }

    private static String buildEnsure(Context ctx) {
        Report r = probe(ctx);
        lastReport = r;
        StringBuilder sb = new StringBuilder("LSPDB db=").append(r.db == null ? "none" : r.db);
        if (r.error != null) {
            sb.append(" error=").append(r.error);
            switch (r.error) {
                case "no-db":
                    sb.append("（没找到 LSPosed 配置库：可能是 KernelSU 版路径不同，或框架不是 LSPosed）");
                    break;
                case "su-denied":
                    sb.append("（root 未授权，读不到作用域；请给本应用 root 权限后重开）");
                    break;
                case "unregistered":
                    sb.append("（LSPosed 里还没启用本模块：先启用模块并重启手机）");
                    break;
                case "schema":
                    sb.append("（配置库结构不认识，可能是很新/很旧的 LSPosed 版本）");
                    break;
                default:
                    break;
            }
            return sb.toString();
        }
        if (r.staticScope) {
            sb.append(" static=declared");
        }
        sb.append(" mid=").append(r.mid)
                .append(" scope=").append(r.scope.size()).append('[').append(join(r.scope)).append(']')
                .append(" installed=").append(r.installed.size()).append('[').append(join(r.installed)).append(']');
        if (r.missing.isEmpty()) {
            sb.append(" missing=0");
            // v3.5.3：作用域勾了 ≠ 进程真被注入过。
            // 真机 id 108（vivo，B站 国际版）作用域 missing=0，但整份日志一条
            // ENTER pkg=com.bilibili.app.in 都没有 —— 因为模块更新后只做了 am kill，
            // 而 am kill 对前台进程无效，用户当时正开着 B站，于是它一直跑着注入前的旧进程。
            // 用户看到的就是「LSP 还是检测不到」，而我们这边没有任何一句话解释。
            // 这里把「已勾选但 LSPosed 日志里从无加载记录」的目标包单独点出来。
            // 前置：LSPosed 日志至少认出了一个包，才说明「日志可读且格式认识」。
            // 一份都读不出来时是不能判定的（那是证据缺失，不是没注入），
            // 否则每台日志格式不同的机器都会误报 NOTINJECT。
            Set<String> hitsNow = lspdLogHits(ctx, false);
            String notInjected = hitsNow.isEmpty() ? null : notInjected(r.scope, hitsNow);
            if (notInjected != null) {
                sb.append(" NOTINJECT=").append(notInjected)
                        .append(" hint=作用域已勾但该进程从没被加载过：am kill 不会杀前台进程，")
                        .append("请在最近任务里划掉该 App 再重开；仍不行就重启手机");
            }
        } else {
            sb.append(" missing=").append(r.missing.size()).append('[').append(join(r.missing)).append(']')
                    .append(" next=在 LSPosed 里给本模块勾选缺失应用，保存后强行停止该应用再打开");
        }
        return sb.toString();
    }

    /** 多行可读版本：给设置页「作用域自检」弹窗用。 */
    static String diagnose(Context ctx) {
        invalidateEnsure();   // v3.4.37：用户主动点自检，必须拿最新结论，别回放缓存
        Report r = probe(ctx);
        StringBuilder sb = new StringBuilder();
        // v3.0.23：证据分两路。ENTER 共享日志只有 system uid 写得了；
        // LSPosed 自己的 modules.log 才是三方 App 注入的可信证据。
        String hits = ConfStore.enterHits();
        Set<String> logHitsNow = lspdLogHits(ctx, true);
        sb.append("注入证据（ENTER 命中的进程）：").append(hits.isEmpty() ? "（无）" : hits).append('\n');
        if (!logHitsNow.isEmpty()) {
            sb.append("注入证据（LSPosed 日志命中）：");
            int n = 0;
            for (String p : logHitsNow) {
                if (n++ > 0) {
                    sb.append("，");
                }
                sb.append(zh(p));
            }
            sb.append('\n');
        }
        if (!hits.contains("OK:")) {
            if (logHitsNow.isEmpty()) {
                sb.append("  → 暂未采到四个视频 App 的注入记录。\n")
                        .append("    三方 App 进程默认写不进共享日志，这更可能是「证据缺失」，\n")
                        .append("    不能据此断定 LSPosed 没加载模块。\n")
                        .append("    先强行停止对应 App 再打开；仍无效果就按下面的作用域清单逐个核对。\n");
            } else {
                sb.append("  → ENTER 共享日志没采到（三方 App 写盘受限），但 LSPosed 日志已见命中：注入是通的。\n");
            }
        }
        sb.append('\n');
        sb.append("配置库：").append(r.db == null ? "未找到" : r.db).append('\n');
        if (r.error != null) {
            // 前缀匹配：v2.8.9 起错误信息会带上真实表结构（如 schema:scope(...)），
            // 用 switch 精确匹配会全部掉进 default，反而丢了针对性提示。
            if (r.error.startsWith("no-db")) {
                sb.append("\n没找到 LSPosed 配置库。\n常见原因：框架不是 LSPosed（如 TaiChi / 旧版 EdXposed），或配置路径与已知版本不同。\n本模块只支持 LSPosed。");
            } else if (r.error.startsWith("su-denied")) {
                sb.append("\n读不到配置库：root 未授权，或 su 请求被拒绝。\n请在本应用弹出的 root 授权框点「允许」，然后重开本页。");
            } else if (r.error.startsWith("unregistered")) {
                sb.append("\nLSPosed 里没有启用本模块。\n处理：打开 LSPosed → 模块 → 勾选「抗烧屏」→ 重启手机。");
                int at = r.error.indexOf('(');
                if (at > 0) {
                    sb.append("\n\n配置库里登记过的模块：").append(r.error.substring(at));
                }
            } else if (r.error.startsWith("schema")) {
                sb.append("\n配置库结构无法识别，无法判断作用域。\n请手动确认：LSPosed → 模块 → 抗烧屏 → 作用域 里是否勾了抖音 / 红果 / 快手 / B站。");
                sb.append("\n\n结构信息（反馈时请一并附上）：").append(r.error);
            } else {
                sb.append("\n读取失败：").append(r.error);
            }
            // 即便读不到作用域，也把设备上装的目标 App 列出来 ——
            // 用户至少能照着名单去 LSPosed 里逐个勾，不必猜自己装的是哪个渠道包。
            Set<String> installed = installedTargets(ctx);
            if (!installed.isEmpty()) {
                sb.append("\n\n设备上已安装的目标应用（照此在 LSPosed 作用域里勾选）：\n");
                for (String p : installed) {
                    sb.append("  · ").append(zh(p)).append(' ').append(p).append('\n');
                }
            }
            return sb.toString();
        }
        sb.append("模块登记：已启用");
        if (r.staticScope) {
            sb.append("（API 102 静态作用域：作用域写在模块包内，管理器里没有勾选这一步）");
        }
        if (r.mid > 0) {
            sb.append("（mid=").append(r.mid).append("）");
        }
        sb.append('\n');
        sb.append(r.staticScope ? "模块声明的作用域：" : "已勾选作用域：").append(r.scope.size()).append(" 个");
        if (!r.scope.isEmpty()) {
            sb.append('\n');
            for (String p : r.scope) {
                sb.append("  ✓ ").append(p).append('\n');
            }
        } else {
            sb.append("（空，通常说明从没在 LSPosed 里勾过作用域）\n");
        }
        sb.append("\n设备上找到的目标应用：").append(r.installed.size()).append(" 个\n");
        for (String p : r.installed) {
            sb.append(r.scope.contains(p) ? "  ✓ " : "  ✗ ").append(zh(p)).append(' ').append(p).append('\n');
        }
        if (r.installed.isEmpty()) {
            sb.append("  （没找到抖音/红果/快手/B站，确认是否装在本机）\n");
        }
        sb.append('\n');
        if (r.missing.isEmpty()) {
            sb.append("结论：作用域已勾齐。\n若仍无效果，请强行停止对应 App 再打开，让新进程重新加载模块。\n")
                    .append("若是覆盖安装/更新了本模块：更新后第一次打开本应用会 am kill 清一遍后台，")
                    .append("但 am kill 不杀正在前台使用的 App —— 若当时正刷着该 App，它仍跑旧代码；")
                    .append("在最近任务里划掉它再重新打开即可，不用重启手机。");
        } else if (r.staticScope) {
            sb.append("结论：有 ").append(r.missing.size()).append(" 个已安装的包不在模块声明的静态作用域里，这些 App 内一定没效果。\n\n")
                    .append("处理：这是 API 102 静态作用域（写在模块包的 scope.list），管理器里没有可勾的项；\n")
                    .append("把上面打 ✗ 的包名反馈过来，下一版补进 scope.list 即可。");
        } else {
            sb.append("结论：有 ").append(r.missing.size()).append(" 个应用没勾选，模块不会被注入，这些 App 内一定没效果。\n\n")
                    .append("处理：LSPosed → 模块 → 抗烧屏 → 作用域 → 勾选上面打 ✗ 的应用 → 保存 → 强行停止该 App 再打开。");
        }
        String digest = lspLogDigest();
        if (!digest.isEmpty()) {
            sb.append("\n\n—— LSPosed 自己的日志（最近几条与本模块相关）——\n").append(digest);
        }
        return sb.toString();
    }

    /** v3.0.23：原始 LSPosed 日志（tail 600），供摘要与命中解析共用。 */
    private static String lspLogTail() {
        try {
            String out = ConfStore.execSuCapture(
                    "for f in /data/adb/lspd/log/modules.log /data/adb/lspd/log/verbose.log; do "
                            + "[ -f \"$f\" ] && echo \"==$f\" && tail -600 \"$f\"; done 2>/dev/null",
                    12_000L);
            return out == null ? "" : out.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    /**
     * 从 LSPosed 自己的日志里筛出与本模块相关的最近几行。
     *
     * <p>作用域勾齐了却仍没有 {@code INJECTED}，问题就不在模块里，而在 LSPosed 的加载环节
     * （框架版本与新系统不兼容、Zygisk 未生效、模块 dex 损坏等）。这些判断只有 LSPosed
     * 自己的日志写得清楚，所以直接把它读回来，不再让用户去猜。</p>
     */
    private static String lspLogDigest() {
        try {
            String out = lspLogTail();
            if (out.isEmpty()) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            int kept = 0;
            String[] lines = out.split("\n");
            for (int i = lines.length - 1; i >= 0 && kept < 10; i--) {
                String l = lines[i].trim();
                if (l.isEmpty()) {
                    continue;
                }
                if (!(l.contains("antiburn") || l.contains("wumisc.antiburn")
                        || l.contains("Zygisk") || l.contains("zygisk")
                        || l.contains("scope") || l.contains("Scope"))) {
                    continue;
                }
                sb.insert(0, l + "\n");
                kept++;
            }
            return sb.toString().trim();
        } catch (Throwable t) {
            return "";
        }
    }

    /**
     * v3.7.0：从 APK 读 META-INF/xposed/scope.list 声明的推荐作用域包名。
     * 这是模块自己声明的清单，读取它不需要任何「访问应用列表」权限。
     */
    public static java.util.List<String> declaredScope(Context ctx) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (ctx == null) return out;
        try {
            java.io.File apk = new java.io.File(ctx.getApplicationInfo().sourceDir);
            java.util.zip.ZipFile zip = new java.util.zip.ZipFile(apk);
            try {
                java.util.zip.ZipEntry e = zip.getEntry("META-INF/xposed/scope.list");
                if (e == null) return out;
                java.io.BufferedReader br = new java.io.BufferedReader(
                        new java.io.InputStreamReader(zip.getInputStream(e), "UTF-8"));
                try {
                    String line;
                    while ((line = br.readLine()) != null) {
                        String p = line.trim();
                        if (!p.isEmpty()) out.add(p);
                    }
                } finally {
                    br.close();
                }
            } finally {
                zip.close();
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /**
     * v3.7.1：判断某个「推荐作用域」包在本机是否安装。
     *
     * <p>只对模块自己声明的具体包名做存在性检查（getPackageInfo），
     * 不是 getInstalledPackages() 枚举全部应用，不需要 QUERY_ALL_PACKAGES。
     * v3.8.8：Manifest 的 queries 里按需声明具体包名（LSPosed 管理器、两个新增漫剧 App），
     * 保证 getPackageInfo 的包可见性；系统界面没有桌面图标但必然存在，直接视为已安装。</p>
     */
    public static boolean isScopeTargetInstalled(Context ctx, String pkg) {
        if (ctx == null || pkg == null) return false;
        String p = pkg.trim();
        if (p.isEmpty()) return false;
        // v3.8.8 恢复：OPPO / ColorOS 系统界面没有桌面图标，且设备上必然存在。
        if ("com.android.systemui".equals(p)) return true;
        try {
            ctx.getPackageManager().getPackageInfo(p, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v3.7.1：本机已安装的推荐作用域包（供卡片缺失计算与 requestScope 共用）。 */
    public static java.util.List<String> installedDeclaredScope(Context ctx) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String p : declaredScope(ctx)) {
            if (isScopeTargetInstalled(ctx, p)) out.add(p);
        }
        return out;
    }

    /**
     * v3.7.0：用 LSPosed 官方 getScope() 的结果算「推荐作用域」卡片三态。
     *
     * <p>已授权作用域来自框架（{@code officialScope}），推荐清单来自模块声明的 scope.list，
     * 两者都是官方渠道，全程不枚举本机应用列表、不需要 QUERY_ALL_PACKAGES。
     * v3.7.1：只把本机已安装的应用组算进推荐清单，未安装的不显示为缺失。
     * 目标 App 按应用组判定：抖音主包/渠道包任一被勾选即视为「抖音」已生效。</p>
     *
     * <p>返回 {@code {是否勾齐(1/0), 缺失应用中文名(顿号分隔), 连接状态行}}；
     * 当 {@code officialScope == null}（框架不支持 / service 未绑定）时返回 null，
     * 调用方据此回退到旧的数据库自检路径。</p>
     */
    public static String[] officialScopeCardInfo(
            Context ctx,
            java.util.List<String> officialScope,
            boolean rootOk,
            String version,
            String frameworkLabel) {
        if (officialScope == null) return null;
        java.util.Set<String> granted = new java.util.LinkedHashSet<>();
        for (String s : officialScope) {
            if (s != null && !s.trim().isEmpty()) granted.add(s.trim());
        }
        java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
        // v3.7.1：只统计本机已安装的推荐应用，未安装的不算「缺少作用域」
        for (String p : installedDeclaredScope(ctx)) {
            String n = zhCard(p);
            if (n != null) names.add(n);
        }
        boolean allGranted = true;
        StringBuilder miss = new StringBuilder();
        for (String name : names) {
            boolean hit = false;
            for (String g : granted) {
                if (name.equals(zhCard(g))) { hit = true; break; }
            }
            if (!hit) {
                allGranted = false;
                if (miss.length() > 0) miss.append('、');
                miss.append(name);
            }
        }
        if (miss.length() == 0) miss.append("推荐作用域已全部授权");
        String status = statusLine(ctx, allGranted, rootOk, version, frameworkLabel);
        return new String[]{allGranted ? "1" : "0", miss.toString(), status};
    }

    /**
     * v3.6.2：首页「推荐作用域」卡片的只读摘要。内部 probe 会跑 su，务必在 IO 线程调用。
     * 返回 {@code {是否勾齐(1/0), 缺失应用中文名(顿号分隔), 连接状态行}}，
     * 供功能层填进 AbUiState；UI 层不直接碰 root / 数据库。
     */
    public static String[] scopeCardInfo(Context ctx, boolean rootOk, String version) {
        Report r;
        try {
            // 启动自检已经跑过 ensure() 并缓存 lastReport；这里复用缓存，避免重复 probe 的多次 su。
            ensure(ctx);
            r = lastReport;
            if (r == null) r = probe(ctx);
        } catch (Throwable t) {
            r = null;
        }
        StringBuilder miss = new StringBuilder();
        java.util.LinkedHashSet<String> shown = new java.util.LinkedHashSet<>();
        if (r != null) {
            for (String p : r.missing) {
                // v3.7.1：只算「装了却没勾选」的应用，未安装的包不算缺失
                if (!isScopeTargetInstalled(ctx, p)) continue;
                String n = zhCard(p);
                if (n != null && shown.add(n)) {
                    if (miss.length() > 0) miss.append('、');
                    miss.append(n);
                }
            }
        }
        boolean granted = r != null && r.ok() && shown.isEmpty();
        if (miss.length() == 0) miss.append("推荐作用域未就绪，请在 LSPosed 里勾选本模块");
        String status = statusLine(ctx, granted, rootOk, version, null);
        return new String[]{granted ? "1" : "0", miss.toString(), status};
    }

    /** 卡片副标题用的中文名：系统界面与两个漫剧 App 单独点名，视频 App 走 VideoApps，渠道包不逐个铺开。 */
    private static String zhCard(String p) {
        // v3.8.8：恢复系统界面，新增两个漫剧 App。三者都不在 VideoApps 的四类里，
        // 但都是推荐作用域里的独立应用组，必须各自有中文名，卡片与 requestScope 才认得出。
        if ("com.android.systemui".equals(p)) return "系统界面";
        if (p != null && p.startsWith("com.kylin.read")) return "红果免费漫剧";
        if (p != null && p.startsWith("com.tencent.kairos")) return "火龙漫剧";
        switch (VideoApps.of(p)) {
            case DOUYIN: return "抖音";
            case DRAMA: return "红果短剧";
            case KUAISHOU: return "快手";
            case BILIBILI: return "哔哩哔哩";
            default: return null;
        }
    }

    /** 探测 root 实现（KernelSU / APatch / Magisk），探测不到时给中性名。 */
    private static String rootImpl() {
        String o = ConfStore.execSuCapture(
                "if [ -e /data/adb/ksud ] || [ -e /data/adb/ksu ]; then echo KernelSU; "
                        + "elif [ -e /data/adb/apd ] || [ -e /data/adb/ap ]; then echo APatch; "
                        + "elif command -v magisk >/dev/null 2>&1 || [ -e /data/adb/magisk ]; then echo Magisk; "
                        + "else echo Root; fi");
        return (o == null || o.trim().isEmpty()) ? "Root" : o.trim();
    }

    /**
     * v3.7.2：读 LSPosed 管理器的真实版本（如 2.3.1），不是框架 API 版本（2.2.2）。
     * 需在 Manifest <queries> 里声明包可见，否则 Android 11+ 会抛 NameNotFoundException。
     */
    public static String lspManagerVersion(Context ctx) {
        if (ctx == null) return null;
        String[] pkgs = {"org.lsposed.manager", "org.lsposed.manager.debug"};
        for (String p : pkgs) {
            try {
                android.content.pm.PackageInfo pi = ctx.getPackageManager().getPackageInfo(p, 0);
                if (pi != null && pi.versionName != null && !pi.versionName.trim().isEmpty()) {
                    return pi.versionName.trim();
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /**
     * v3.7.3：root 管理器全称（不再缩写）。用户要求原「KSU」改回「KernelSU」全称。
     * 返回 KernelSU / APatch / Magisk / Root；探测不到时给中性名 Root。
     */
    public static String rootManagerName() {
        String full = rootImpl();
        return (full == null || full.trim().isEmpty()) ? "Root" : full.trim();
    }

    private static String lastToken(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        String[] parts = s.trim().split("\\s+");
        return parts.length == 0 ? null : parts[parts.length - 1];
    }

    /**
     * v3.7.4：作用域卡片副标题按参考卡片（图一）格式重写。
     * 格式：LSPosed 已连接 · v{LSPosed 应用版本} · Root 权限 · {root 管理器全称}
     * 例：LSPosed 已连接 · v2.3.1 · Root 权限 · KernelSU
     *
     * <p>用户明确「v2.3.1 是应用的版本」——这里 v 后跟的是 LSPosed 管理器的真实
     * versionName，不再是本模块版本；「Root 权限」是固定标签，其后才是探测到的
     * root 管理器全称（KernelSU / APatch / Magisk / Root）。</p>
     */
    private static String statusLine(Context ctx, boolean allGranted, boolean rootOk,
                                     String version, String frameworkLabel) {
        String ver = lspManagerVersion(ctx);
        if (ver == null || ver.isEmpty()) ver = lastToken(frameworkLabel); // "LSPosed 2.2.2" → "2.2.2"
        if (ver == null || ver.isEmpty()) ver = "?";
        String root = rootOk ? rootManagerName() : "未授权 Root";
        return (allGranted ? "LSPosed 已连接" : "LSPosed 待勾选")
                + " · v" + ver
                + " · Root 权限 · " + root;
    }
}
