package com.android.antiburn.ui

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * ===================== 双 UI 架构：枚举分发 =====================
 *
 * 与 KernelSU 的 `me.weishu.kernelsu.ui.UiMode` 同构：KSU 是 `Miuix` / `Material`（原生 M3），
 * 本项目换成两套厂商系统 UI：
 *
 * - [Coui]：COUI-Kit 17.0.0（`io.github.itoseo:coui`），ColorOS / OPPO 系系统 UI 风格。
 * - [Miuix]：Miuix（`top.yukonga.miuix.kmp:*`），HyperOS / MIUI 系系统 UI 风格。
 *
 * 分发方式也照搬 KSU：入口用 [LocalUiMode] 提供当前枚举，二级页面各自
 * `when (LocalUiMode.current)` 派发到两个独立实现文件（见 ui/screen/ 与 ui/{coui,miuix}/）。
 * 功能层只持有与持久化一个枚举值，不感知任何 Compose 组件。
 */
enum class UiMode(val value: String) {
    Coui("coui"),
    Miuix("miuix");

    companion object {
        fun fromValue(value: String): UiMode = when (value) {
            Miuix.value -> Miuix
            else -> Coui
        }

        /** 默认沿用项目原有的 COUI 外观，老用户升级后界面不变。 */
        // 照 KSU v3.3.2：MIUI/Miuix 风格为默认（澎湃 4 观感）。
        val DEFAULT_VALUE = Miuix.value
    }
}

/** 与 KSU 的 `LocalUiMode` 一致：静态 CompositionLocal，切换时整棵树重组。 */
val LocalUiMode = staticCompositionLocalOf { UiMode.Coui }
