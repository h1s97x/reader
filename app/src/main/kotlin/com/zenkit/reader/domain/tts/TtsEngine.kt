package com.zenkit.reader.domain.tts

/** 系统语音引擎事件；[AndroidTtsEngine] 把框架回调转换为这些事件，单测可用 Fake 引擎直接驱动。 */
sealed interface TtsEngineEvent {
    /** 引擎初始化成功，携带可用的中文音色列表（可能为空，此时使用系统默认中文语音）。 */
    data class Ready(val voices: List<TtsVoiceOption>) : TtsEngineEvent

    /** 引擎初始化失败（未安装、连接失败或缺少中文语音数据），[message] 为面向用户的中文降级说明。 */
    data class Failed(val message: String) : TtsEngineEvent

    /** 单个朗读片段播放完毕。 */
    data class Done(val utteranceId: String) : TtsEngineEvent

    /** 朗读出错（合成失败、服务异常等）。 */
    data class Error(val utteranceId: String?, val message: String) : TtsEngineEvent

    /** 朗读进入 [start] 位置（当前片段内的字符偏移）。 */
    data class RangeStart(val utteranceId: String, val start: Int, val end: Int) : TtsEngineEvent

    /** 音频焦点被系统收回（来电、其他应用播放音频等），应立即暂停朗读。 */
    data object AudioFocusLost : TtsEngineEvent
}

/** 对系统 TextToSpeech 的最小抽象：只负责绑定引擎、朗读单段文本与停止，分段与状态机由 [TtsController] 管理。 */
interface TtsEngine {
    fun initialize(listener: (TtsEngineEvent) -> Unit)

    /** 朗读一段文本；[utteranceId] 用于与回调对应，新的朗读会替换掉正在播放的内容。 */
    fun speak(text: String, utteranceId: String, rate: Float, voiceName: String?)

    fun stopSpeaking()

    fun shutdown()
}
