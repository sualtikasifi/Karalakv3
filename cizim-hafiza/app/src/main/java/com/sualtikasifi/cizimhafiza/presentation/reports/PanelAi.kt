package com.sualtikasifi.cizimhafiza.presentation.reports

import android.content.Context
import com.sualtikasifi.cizimhafiza.presentation.reports.console.AiAnswer
import com.sualtikasifi.cizimhafiza.presentation.reports.console.AssistantViewModel
import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.util.SecretStore

/**
 * The panel's AI on demand, for the tools that only need a few sentences written (a review reply, a translation): the
 * developer's own OpenRouter key and model from this phone (the Asistan tab, "API anahtarları"). Nothing runs on a
 * server and nothing is spent until the developer taps the button.
 */
object PanelAi {
    const val NO_KEY = "Önce Asistan sekmesinde (ya da API anahtarları'nda) OpenRouter anahtarını gir."

    private fun prefs(context: Context) = context.getSharedPreferences(AssistantViewModel.PREFS, Context.MODE_PRIVATE)

    fun hasKey(context: Context): Boolean = SecretStore.get(prefs(context), AssistantViewModel.KEY).isNotBlank()

    fun model(context: Context): String = prefs(context).getString(AssistantViewModel.MODEL, OpenRouterClient.DEFAULT_MODEL).orEmpty().trim()
        .let { if (it == OpenRouterClient.OLD_DEFAULT_MODEL) OpenRouterClient.DEFAULT_MODEL else it }
        .ifBlank { OpenRouterClient.DEFAULT_MODEL }

    suspend fun ask(
        context: Context,
        system: String,
        prompt: String,
        json: Boolean = false,
        temperature: Double = 0.7,
        maxTokens: Int = 1200
    ): Result<AiAnswer> {
        val key = SecretStore.get(prefs(context), AssistantViewModel.KEY)
        if (key.isBlank()) return Result.failure(IllegalStateException(NO_KEY))
        return OpenRouterClient(key).generate(system, prompt, model(context), webSearch = false, json = json, temperature = temperature, maxTokens = maxTokens)
    }

    /** A model's answer as plain text: no surrounding quotes or code fence, no "Yanıt:" label. */
    fun plain(text: String): String = text.trim()
        .removePrefix("```").removeSuffix("```").trim()
        .replace(Regex("^(?i)(yanıt|cevap|reply|answer)\\s*:\\s*"), "")
        .trim().removeSurrounding("\"").removeSurrounding("“", "”").trim()
}
