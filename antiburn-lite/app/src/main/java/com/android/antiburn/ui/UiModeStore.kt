package com.android.antiburn.ui

import android.content.Context

/**
 * 界面风格的持久化。
 *
 * 与 KernelSU 的 `SettingsRepository.uiMode` 同思路：只存字符串值（"coui" / "miuix"），
 * 用 [UiMode.fromValue] 归一，避免枚举序号变化导致升级后串风格。
 * 不写进 antiburn.conf —— 该 conf 由 Hook 侧 Config.parse 读取，加键会牵动作用域与落盘审计；
 * 界面风格只影响本 App 的 Compose 树，属于应用设置，落在私有 SharedPreferences 即可。
 */
object UiModeStore {
    private const val PREF = "antiburn_ui"
    private const val KEY_UI_MODE = "ui_mode"

    fun get(context: Context): UiMode =
        UiMode.fromValue(context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY_UI_MODE, UiMode.DEFAULT_VALUE) ?: UiMode.DEFAULT_VALUE)

    fun set(context: Context, mode: UiMode) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY_UI_MODE, mode.value).apply()
    }
}
