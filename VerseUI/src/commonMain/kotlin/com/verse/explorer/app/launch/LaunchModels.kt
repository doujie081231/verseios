package com.verse.explorer.app.launch

/**
 * 启动流程的单个步骤（纯数据，供两端 UI 共用）。
 */
data class LaunchStep(
    val name: String,
    val status: String,
    val icon: String
)

enum class LaunchPhase {
    IDLE, PREPARING, ACCOUNT_CHECK, VERSION_CHECK,
    JAVA_CHECK, FILE_CHECK, BUILD_ARGS, LAUNCHING, FAILED
}

data class LaunchState(
    val phase: LaunchPhase = LaunchPhase.IDLE,
    val steps: List<LaunchStep> = emptyList(),
    val currentStepIndex: Int = -1,
    val message: String = "点击启动开始游戏",
    val isLaunching: Boolean = false,
    val errors: List<String> = emptyList()
)
