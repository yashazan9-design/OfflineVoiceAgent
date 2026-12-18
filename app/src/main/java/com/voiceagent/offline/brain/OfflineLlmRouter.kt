package com.voiceagent.offline.brain

/**
 * Pluggable interface for an on-device function-calling LLM (e.g., Google LiteRT-LM + FunctionGemma 270M).
 *
 * When a user speaks a complex Hinglish sentence that the fast deterministic parser does not match,
 * CommandParser delegates to this router.
 */
interface OfflineLlmRouter {
    fun isReady(): Boolean
    fun inferAction(utterance: String): AgentAction?
}

/**
 * Default stub implementation so the project builds and runs immediately without external .litertlm weights.
 * Replace this body with LiteRT-LM InferenceSession calls once you bundle FunctionGemma (.litertlm).
 */
class StubOfflineLlmRouter : OfflineLlmRouter {
    override fun isReady(): Boolean = false

    override fun inferAction(utterance: String): AgentAction? {
        // Integration point for LiteRT-LM + FunctionGemma:
        // 1. Load model from context.filesDir/models/functiongemma_270m.litertlm
        // 2. Pass utterance with tool schema (make_call, send_whatsapp, set_alarm, tap_on_screen, etc.)
        // 3. Parse returned tool call into an AgentAction instance.
        return null
    }
}
