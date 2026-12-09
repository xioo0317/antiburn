package com.android.antiburn

import android.content.Context
import android.os.Handler
import android.os.Looper
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.resume

/**
 * v3.7.0：LSPosed 官方「作用域请求」桥接（libxposed/service，API 102）。
 *
 * <p>这是功能层能力，UI 层不感知。它做三件事：
 * 1. 进程启动时通过 [XposedServiceHelper.registerListener] 绑定框架 service；
 * 2. [currentScope] 用官方 [XposedService.getScope] 读取「已授权作用域」——
 *    数据来自 LSPosed 框架自身，不读取本机应用列表，也不需要 QUERY_ALL_PACKAGES；
 * 3. [requestScope] 调 [XposedService.requestScope] 让框架弹官方的
 *    「作用域请求 / 允许·拒绝·不再询问」确认（即参考图一顶部那张通知）。
 *
 * <p>若框架不是 API 102（旧版 LSPosed）、模块未启用或 service 尚未绑定，
 * [available] 为 false，功能层据此回退到「打开 LSPosed 模块页」的旧路径，
 * 保证任何环境都不会卡死在无响应状态。
 */
object LspServiceBridge {

    /** 已绑定的框架 service；null 表示尚未绑定或框架不支持。 */
    @Volatile
    private var service: XposedService? = null

    /** 框架名称/版本，供 UI 显示「LSPosed · vX」用，全部来自官方 API。 */
    @Volatile
    private var frameworkName: String? = null
    @Volatile
    private var frameworkVersion: String? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val waiters = CopyOnWriteArrayList<(XposedService?) -> Unit>()

    private val listener = object : XposedServiceHelper.OnServiceListener {
        override fun onServiceBind(s: XposedService) {
            service = s
            try {
                frameworkName = s.frameworkName
                frameworkVersion = s.frameworkVersion
            } catch (_: Throwable) {
            }
            // 唤醒所有等待 service 的调用方
            waiters.forEach { it(s) }
            waiters.clear()
        }

        override fun onServiceDied(s: XposedService) {
            if (service === s) {
                service = null
                frameworkName = null
                frameworkVersion = null
            }
        }
    }

    /** 必须在进程早期（Application.onCreate）调用一次，注册框架 service 监听。 */
    fun init() {
        try {
            XposedServiceHelper.registerListener(listener)
        } catch (_: Throwable) {
            // 框架不提供该 API 时静默降级：available=false，走回退路径
        }
    }

    val available: Boolean
        get() = service != null

    fun frameworkLabel(): String {
        val s = service ?: return ""
        val n = frameworkName ?: try { s.frameworkName } catch (_: Throwable) { null }
        val v = frameworkVersion ?: try { s.frameworkVersion } catch (_: Throwable) { null }
        return buildString {
            if (!n.isNullOrEmpty()) append(n)
            if (!v.isNullOrEmpty()) {
                if (isNotEmpty()) append(' ')
                append(v)
            }
        }
    }

    /**
     * 读取框架侧当前已授权作用域（官方渠道）。
     * 返回 null 表示 service 不可用 / 读取失败，调用方应回退到本地自检。
     */
    fun currentScope(): List<String>? {
        val s = service ?: return null
        return try {
            s.scope?.map { it.trim() }?.filter { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * 等待 service 绑定（框架异步回传 binder）。超时返回 null，走回退路径。
     * 只在主线程回调，避免 UI 线程问题。
     */
    suspend fun awaitService(timeoutMs: Long = 1500L): XposedService? {
        service?.let { return it }
        return suspendCancellableCoroutine { cont ->
            val callback: (XposedService?) -> Unit = { s ->
                if (cont.isActive) cont.resume(s)
            }
            waiters.add(callback)
            mainHandler.postDelayed({
                if (waiters.remove(callback) && cont.isActive) cont.resume(null)
            }, timeoutMs)
            cont.invokeOnCancellation { waiters.remove(callback) }
        }
    }

    /**
     * 请求框架把 [packages] 加入作用域，弹官方「允许/拒绝/不再询问」确认。
     *
     * @return true=请求已成功提交给框架（不代表用户已同意）；false=service 不可用/框架不支持。
     *         用户最终是否同意通过 [onApproved] / [onFailed] 回调。
     */
    fun requestScope(
        packages: List<String>,
        onApproved: (List<String>) -> Unit,
        onFailed: (String) -> Unit,
    ): Boolean {
        val s = service ?: return false
        if (packages.isEmpty()) return false
        return try {
            s.requestScope(packages, object : XposedService.OnScopeEventListener {
                override fun onScopeRequestApproved(pkgs: List<String>) {
                    mainHandler.post { onApproved(pkgs) }
                }

                override fun onScopeRequestFailed(message: String) {
                    mainHandler.post { onFailed(message) }
                }
            })
            true
        } catch (t: Throwable) {
            mainHandler.post { onFailed(t.message ?: "框架不支持作用域请求") }
            false
        }
    }
}
