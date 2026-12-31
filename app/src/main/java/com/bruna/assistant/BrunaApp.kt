package com.bruna.assistant

import android.app.Application
import com.bruna.assistant.actions.AndroidActionExecutor
import com.bruna.assistant.ai.BrunaAgent
import com.bruna.assistant.ai.GeminiClient
import com.bruna.assistant.data.BrunaPreferences
import com.bruna.assistant.update.AppUpdater
import com.bruna.assistant.voice.BrunaVoicePlayer
import com.bruna.assistant.voice.VoiceRecognizer

class BrunaApp : Application() {
    lateinit var preferences: BrunaPreferences
        private set
    lateinit var geminiClient: GeminiClient
        private set
    lateinit var actionExecutor: AndroidActionExecutor
        private set
    lateinit var voiceRecognizer: VoiceRecognizer
        private set
    lateinit var voicePlayer: BrunaVoicePlayer
        private set
    lateinit var appUpdater: AppUpdater
        private set
    lateinit var agent: BrunaAgent
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = BrunaPreferences(this)
        geminiClient = GeminiClient()
        actionExecutor = AndroidActionExecutor(this)
        voiceRecognizer = VoiceRecognizer(this)
        voicePlayer = BrunaVoicePlayer(this, geminiClient)
        appUpdater = AppUpdater(this)
        agent = BrunaAgent(
            appContext = this,
            preferences = preferences,
            geminiClient = geminiClient,
            actionExecutor = actionExecutor,
            voiceRecognizer = voiceRecognizer,
            voicePlayer = voicePlayer,
            appUpdater = appUpdater
        )
    }
}
