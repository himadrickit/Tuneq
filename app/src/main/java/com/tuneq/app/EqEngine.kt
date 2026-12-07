package com.tuneq.app

import com.tuneq.audio.EffectCapability
import com.tuneq.audio.EffectSession
import com.tuneq.eq.EngineConfig

/**
 * Process-wide audio session — single owner for UI, notification actions,
 * and background. Survives Activity death so EQ keeps working after the
 * app is closed while the keep-alive service runs.
 */
object EqEngine {
    private val lock = Any()
    private var session: EffectSession? = null
    private var attached = false

    /** Attach if needed and push [config] to the audio session. */
    fun apply(config: EngineConfig): EffectCapability? = synchronized(lock) {
        if (!attached) {
            session = EffectSession(0).attach()
            attached = true
        }
        session?.apply(config.eq, config.extras)
        session?.capability()
    }

    fun capability(): EffectCapability? = synchronized(lock) {
        session?.capability()
    }

    /** Full teardown — only when the keep-alive service stops with EQ off. */
    fun release() = synchronized(lock) {
        session?.release()
        session = null
        attached = false
    }
}
