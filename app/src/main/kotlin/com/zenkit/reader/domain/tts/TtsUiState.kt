package com.zenkit.reader.domain.tts

enum class TtsPlaybackStatus {
    Idle,
    Preparing,
    Speaking,
    Paused,
    Unavailable,
}

enum class TtsPauseReason {
    NONE,
    USER,
    BACKGROUND,
    AUDIO_FOCUS,
}

/** 听书面板与设置页共用的可观察状态；[message] 在引擎不可用或朗读出错时保存明确的中文提示。 */
data class TtsUiState(
    val status: TtsPlaybackStatus = TtsPlaybackStatus.Idle,
    val pauseReason: TtsPauseReason = TtsPauseReason.NONE,
    val segmentIndex: Int = 0,
    val segmentCount: Int = 0,
    val currentText: String = "",
    val chapterTitle: String = "",
    val message: String? = null,
    val voices: List<TtsVoiceOption> = emptyList(),
    val selectedVoice: String? = null,
    val speed: TtsSpeed = TtsSpeed.NORMAL,
    /** 系统语音引擎是否已成功初始化；null 语义由 [status] 表达，未初始化时为 false。 */
    val engineReady: Boolean = false,
    /** 是否正在初始化或重新检测系统语音引擎，用于设置页与听书面板展示「检测中」。 */
    val engineChecking: Boolean = false,
) {
    val sessionActive: Boolean
        get() = status == TtsPlaybackStatus.Speaking || status == TtsPlaybackStatus.Paused ||
            (status == TtsPlaybackStatus.Preparing && segmentCount > 0)
}
