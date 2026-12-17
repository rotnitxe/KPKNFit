package com.example.kpkn.services.workout

import java.text.Normalizer
import java.util.Locale

/**
 * Closed-list instant commands detectable from partial ASR results
 * only in CONFIRM_WAIT or while a rest timer is active.
 */
object WorkoutVoiceInstantCommands {

    private val CONFIRM = listOf("si", "sí", "confirmar", "confirmado", "dale", "ok", "listo", "correcto")
    private val CANCEL_PARTIAL = listOf("cancelar", "corregir", "borrar", "descartar")
    private val SKIP_REST = listOf(
        "saltar descanso", "saltar timer", "listo", "ya estoy", "continuar",
    )
    private val USE_ADAPTIVE = listOf(
        "usar sugerido", "descanso dinamico", "descanso dinámico", "usar adaptativo",
    )
    private val UNDO = listOf("corregir", "deshacer", "borra eso")
    private val STOP = listOf("para", "calla")

    fun match(
        partial: String,
        confirmWait: Boolean,
        restActive: Boolean,
    ): VoiceSessionCommand? {
        val tokens = tokenize(partial)
        if (tokens.isEmpty()) return null

        if (STOP.any { tokens == tokenize(it) }) {
            return VoiceSessionCommand.StopSpeaking
        }

        if (confirmWait) {
            if (matchesTokenPhrase(tokens, CONFIRM)) return VoiceSessionCommand.Confirm
            // Do not instant-cancel on lone partial "no": wait for final so "no, era 70" reaches correction.
            if (matchesTokenPhrase(tokens, CANCEL_PARTIAL)) return VoiceSessionCommand.Cancel
            return null
        }

        if (restActive) {
            if (matchesTokenPhrase(tokens, USE_ADAPTIVE)) {
                return VoiceSessionCommand.UseAdaptiveRest
            }
            if (matchesTokenPhrase(tokens, SKIP_REST)) {
                return VoiceSessionCommand.SkipRest
            }
            if (matchesTokenPhrase(tokens, UNDO)) {
                return VoiceSessionCommand.UndoLastSet
            }
        }

        return null
    }

    private fun matchesTokenPhrase(tokens: List<String>, keywords: List<String>): Boolean {
        if (tokens.isEmpty()) return false
        return keywords.any { kw ->
            val kwTokens = tokenize(kw)
            if (kwTokens.isEmpty() || kwTokens.size > tokens.size) return@any false
            (0..(tokens.size - kwTokens.size)).any { offset ->
                tokens.subList(offset, offset + kwTokens.size) == kwTokens
            }
        }
    }

    private fun tokenize(text: String): List<String> =
        normalize(text).replace(Regex("[^a-z0-9 ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

    private fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{Mn}+"), "").trim()
    }
}
