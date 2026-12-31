package com.zenkit.reader.domain.tts

/** 听书语速档位：UI 以胶囊选项呈现，数值映射到系统 TextToSpeech 的 speechRate。 */
enum class TtsSpeed(val label: String, val rate: Float) {
    SLOW("慢", 0.75f),
    NORMAL("标准", 1.0f),
    FASTER("稍快", 1.25f),
    FAST("快", 1.5f),
    FASTEST("很快", 2.0f),
}

/** 系统语音引擎暴露的一个中文音色；[name] 为引擎内部标识，用于持久化选择。 */
data class TtsVoiceOption(
    val name: String,
    val label: String,
)
