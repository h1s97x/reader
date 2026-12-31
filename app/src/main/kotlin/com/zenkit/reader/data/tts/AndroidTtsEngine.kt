package com.zenkit.reader.data.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.zenkit.reader.domain.tts.TtsEngine
import com.zenkit.reader.domain.tts.TtsEngineEvent
import com.zenkit.reader.domain.tts.TtsVoiceOption
import java.util.Locale

/**
 * 基于系统自带 TextToSpeech 的朗读引擎：不新增依赖、不内置语音包。
 * 负责绑定系统引擎、筛选中文音色、申请音频焦点（来电或其他应用占用音频时回调焦点丢失）并把框架回调转换为 [TtsEngineEvent]。
 */
class AndroidTtsEngine(context: Context) : TtsEngine {
    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var listener: ((TtsEngineEvent) -> Unit)? = null
    private var tts: TextToSpeech? = null
    private var voicesByName: Map<String, Voice> = emptyMap()
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
            -> {
                hasAudioFocus = false
                dispatch(TtsEngineEvent.AudioFocusLost)
            }
        }
    }

    override fun initialize(listener: (TtsEngineEvent) -> Unit) {
        this.listener = listener
        val created = runCatching {
            TextToSpeech(appContext) { status -> onInit(status) }
        }.getOrElse { error ->
            dispatch(TtsEngineEvent.Failed("未找到可用的系统语音引擎：${error.message ?: "初始化失败"}"))
            return
        }
        tts = created
    }

    private fun onInit(status: Int) {
        val engine = tts
        if (status != TextToSpeech.SUCCESS || engine == null) {
            dispatch(TtsEngineEvent.Failed("系统语音引擎初始化失败，请确认已安装并启用文字转语音服务"))
            return
        }
        engine.setOnUtteranceProgressListener(createProgressListener())
        val voices = runCatching { collectChineseVoices(engine) }.getOrElse { error ->
            dispatch(TtsEngineEvent.Failed("读取系统语音引擎失败：${error.message ?: "未知错误"}"))
            return
        }
        voicesByName = runCatching { engine.voices.orEmpty().associateBy { it.name } }.getOrDefault(emptyMap())
        val chineseAvailable = runCatching {
            CHINESE_LOCALES.any { engine.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE }
        }.getOrDefault(false)
        if (voices.isEmpty() && !chineseAvailable) {
            dispatch(
                TtsEngineEvent.Failed(
                    "系统语音引擎缺少中文语音数据，请到系统设置 → 辅助功能 → 文字转语音（TTS）中安装或启用中文语音后重试",
                ),
            )
            return
        }
        dispatch(TtsEngineEvent.Ready(voices))
    }

    private fun createProgressListener(): UtteranceProgressListener =
        object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                if (utteranceId != null) dispatch(TtsEngineEvent.Done(utteranceId))
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                dispatch(TtsEngineEvent.Error(utteranceId, "语音引擎发生未知错误"))
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                dispatch(TtsEngineEvent.Error(utteranceId, errorMessage(errorCode)))
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (utteranceId != null) dispatch(TtsEngineEvent.RangeStart(utteranceId, start, end))
            }
        }

    private fun collectChineseVoices(engine: TextToSpeech): List<TtsVoiceOption> {
        val all = engine.voices?.toList().orEmpty()
        if (all.isEmpty()) return emptyList()
        val defaultVoice = runCatching { engine.defaultVoice }.getOrNull()
        return all
            .filter { voice -> voice.locale?.language.equals("zh", ignoreCase = true) }
            .distinctBy { it.name }
            .sortedWith(
                compareByDescending<Voice> { it.name == defaultVoice?.name }
                    .thenBy { if (it.locale?.country.equals("CN", ignoreCase = true)) 0 else 1 }
                    .thenBy { it.locale?.toLanguageTag().orEmpty() }
                    .thenBy { it.name },
            )
            .map { voice ->
                TtsVoiceOption(name = voice.name, label = voiceLabel(voice, isDefault = voice.name == defaultVoice?.name))
            }
    }

    private fun voiceLabel(voice: Voice, isDefault: Boolean): String {
        val locale = voice.locale ?: Locale.getDefault()
        val region = when {
            locale.country.equals("CN", ignoreCase = true) -> "中国"
            locale.country.equals("TW", ignoreCase = true) -> "台湾"
            locale.country.equals("HK", ignoreCase = true) -> "香港"
            locale.country.isNotBlank() -> locale.displayCountry
            else -> locale.toLanguageTag()
        }
        val defaultMark = if (isDefault) " · 当前默认" else ""
        val networkMark = if (voice.isNetworkConnectionRequired) " · 在线" else ""
        return "中文（$region） · ${voice.name}$defaultMark$networkMark"
    }

    override fun speak(text: String, utteranceId: String, rate: Float, voiceName: String?) {
        val engine = tts
        if (engine == null) {
            dispatch(TtsEngineEvent.Error(utteranceId, "系统语音引擎尚未就绪"))
            return
        }
        if (!requestAudioFocus()) {
            dispatch(TtsEngineEvent.AudioFocusLost)
            return
        }
        val result = runCatching {
            val voice = voiceName?.let { voicesByName[it] }
            if (voice != null) {
                engine.voice = voice
            } else {
                val languageResult = engine.setLanguage(Locale.SIMPLIFIED_CHINESE)
                if (languageResult < TextToSpeech.LANG_AVAILABLE) {
                    engine.setLanguage(Locale.CHINESE)
                }
            }
            engine.setSpeechRate(rate.coerceIn(0.1f, 3.0f))
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }.getOrElse { error ->
            dispatch(TtsEngineEvent.Error(utteranceId, error.message ?: "无法开始朗读"))
            return
        }
        if (result == TextToSpeech.ERROR) {
            dispatch(TtsEngineEvent.Error(utteranceId, "系统语音引擎未能开始朗读"))
        }
    }

    override fun stopSpeaking() {
        runCatching { tts?.stop() }
        abandonAudioFocus()
    }

    override fun shutdown() {
        listener = null
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        voicesByName = emptyMap()
        abandonAudioFocus()
    }

    private fun requestAudioFocus(): Boolean {
        val manager = audioManager ?: return true
        if (hasAudioFocus) return true
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
            .build()
        audioFocusRequest = request
        val granted = runCatching {
            manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }.getOrDefault(false)
        hasAudioFocus = granted
        return granted
    }

    private fun abandonAudioFocus() {
        val request = audioFocusRequest
        audioFocusRequest = null
        if (hasAudioFocus && request != null) {
            runCatching { audioManager?.abandonAudioFocusRequest(request) }
        }
        hasAudioFocus = false
    }

    private fun dispatch(event: TtsEngineEvent) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listener?.invoke(event)
        } else {
            mainHandler.post { listener?.invoke(event) }
        }
    }

    private fun errorMessage(code: Int): String = when (code) {
        TextToSpeech.ERROR_SYNTHESIS -> "语音合成失败"
        TextToSpeech.ERROR_SERVICE -> "语音服务异常"
        TextToSpeech.ERROR_OUTPUT -> "音频输出失败"
        TextToSpeech.ERROR_NETWORK -> "网络语音不可用"
        TextToSpeech.ERROR_NETWORK_TIMEOUT -> "网络语音超时"
        TextToSpeech.ERROR_INVALID_REQUEST -> "语音请求无效"
        TextToSpeech.ERROR_NOT_INSTALLED_YET -> "语音数据尚未安装完成"
        else -> "语音引擎错误（代码 $code）"
    }

    private companion object {
        val CHINESE_LOCALES = listOf(
            Locale.SIMPLIFIED_CHINESE,
            Locale.TRADITIONAL_CHINESE,
            Locale.CHINESE,
        )
    }
}
