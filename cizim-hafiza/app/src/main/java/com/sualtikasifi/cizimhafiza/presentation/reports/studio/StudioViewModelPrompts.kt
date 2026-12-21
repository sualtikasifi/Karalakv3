package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PromptKind

// The prompts the developer may change on the phone ("Prompt" buttons): kept in the app's preferences, so a new try needs no new APK.

private fun PromptKind.systemPref() = "prompt_${key}_system"
private fun PromptKind.bodyPref() = "prompt_${key}_body"

/** The developer's own role text for [kind], or null when it is the studio's. */
fun StudioViewModel.customPromptSystem(kind: PromptKind): String? = prefs().getString(kind.systemPref(), null)?.takeIf { it.isNotBlank() }

/** The developer's own prompt body for [kind], or null when it is the studio's. */
fun StudioViewModel.customPromptBody(kind: PromptKind): String? = prefs().getString(kind.bodyPref(), null)?.takeIf { it.isNotBlank() }

/** Keeps the texts; one equal to the studio's own (or empty) is not kept, so later improvements of the studio's prompt still reach the phone. */
fun StudioViewModel.savePrompt(kind: PromptKind, system: String, body: String) {
    val e = prefs().edit()
    if (system.isBlank() || system.trim() == kind.defaultSystem.trim()) e.remove(kind.systemPref()) else e.putString(kind.systemPref(), system)
    if (body.isBlank() || body.trim() == kind.defaultBody.trim()) e.remove(kind.bodyPref()) else e.putString(kind.bodyPref(), body)
    e.apply()
}
