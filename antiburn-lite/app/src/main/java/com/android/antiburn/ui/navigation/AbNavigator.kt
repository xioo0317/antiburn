package com.android.antiburn.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavBackStack
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack

/**
 * 路由 key —— 与 KernelSU v3.3.2 的 `Route : NavKey` 同构。
 *
 * KSU 给每个页面一个类型；本项目页面虽多，但都是「同一个二级页分发函数 + 不同 page key」，
 * 因此收敛成两个类型：
 * - [Main]：主容器（首页 / 功能 / 设置 三个 tab 在同一个路由里切换）；
 * - [Sub]：所有二级页，[page] 传 [com.android.antiburn.ui.AbPage] 的 key，由 AbSubPage 再分发。
 *
 * 这样既拿到 KSU 的 NavDisplay / 滑动返回 / 回退栈能力，又不必为十几个页面各写一个 data class。
 */
// 每一层都必须标 @Serializable：Miuix 的 rememberNavBackStack 会把整条栈序列化进
// rememberSaveable，内部的 serializer<AbRoute>() 需要为 sealed 父类型与所有子类型
// 都生成 serializer。漏标任一处，首帧就会抛
// "Serializer for class 'AbRoute' is not found" —— 表现为进入应用立刻闪退。
// 与 KSU v3.3.2 的 Route : NavKey 写法一致（KSU 每个 Route 都带 @Serializable）。
@Serializable
sealed interface AbRoute : NavKey {
    @Serializable
    data object Main : AbRoute

    @Serializable
    data class Sub(val page: String) : AbRoute
}

/**
 * 回退栈封装（照 KSU `Navigator.kt`）。push 幂等：同一个 page 不会被重复压栈，
 * 避免双重点击导致 NavDisplay 出现重复 contentKey。
 */
class AbNavigator(val backStack: NavBackStack) {
    fun push(key: NavKey) {
        if (key !in backStack) backStack.add(key)
    }

    fun pop() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }

    fun current(): NavKey? = backStack.lastOrNull()

    val canGoBack: Boolean get() = backStack.size > 1
}

@Composable
fun rememberAbNavigator(start: AbRoute = AbRoute.Main): AbNavigator {
    val backStack = rememberNavBackStack<AbRoute>(start)
    return androidx.compose.runtime.remember(backStack) { AbNavigator(backStack) }
}

val LocalAbNavigator = staticCompositionLocalOf<AbNavigator> {
    error("LocalAbNavigator not provided")
}
