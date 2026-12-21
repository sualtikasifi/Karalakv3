package com.sualtikasifi.cizimhafiza.presentation.reports.studio.real

/**
 * The two prompts the developer can read and change on the phone ("Prompt" buttons of the hook card and of the comment
 * step): the role the assistant is given and the prompt body, with `{{name}}` places that are filled with the real
 * facts when the prompt is sent. What the answer must look like (the JSON and its fields) is not part of the body: it is
 * always added after it, so an edit cannot make the answer unreadable.
 */
enum class PromptKind(val key: String, val title: String, val placeholders: List<Pair<String, String>>) {
    Hook(
        "hook", "Kanca promptu",
        listOf(
            "bilinenler" to "kelime, süre, tür, boyut, yer",
            "klipte_olan" to "klipte olan (varsa)",
            "fikir" to "senin “fikrim” yazın (varsa)",
            "onceki" to "daha önce yazılan kancalar",
            "craft" to "stüdyonun yazım kuralları",
            "kanca_sayisi" to "kaç kanca seçilecek",
            "kelime_siniri" to "en fazla kelime",
            "sure_kurali" to "süre cümlesi"
        )
    ),
    Comments(
        "comments", "Yorum promptu",
        listOf(
            "bilinenler" to "kelime, süre, tür, yer, üstteki yazı",
            "yorumcu_tipleri" to "yorumcu tipleri listesi",
            "craft" to "stüdyonun yazım kuralları",
            "zevk_ornekleri" to "★ ile beğendiklerin ve eski videolar",
            "begenilmeyenler" to "✕ ile attıkların",
            "onceki" to "daha önce yazılan yorumlar",
            "aday_sayisi" to "aday sayısı",
            "yorum_sayisi" to "yorum sayısı",
            "en_fazla_kelime" to "bir yorumun en fazla kelimesi"
        )
    );

    val defaultSystem: String get() = if (this == Hook) PromptTemplates.HOOK_SYSTEM else CommentIdeaRules.SYSTEM
    val defaultBody: String get() = if (this == Hook) PromptTemplates.HOOK_BODY else CommentIdeaRules.BODY
}

object PromptTemplates {
    /** `{{name}}` places of [body] filled from [values]; places with no value are left as written, and the blank runs the empty ones leave are closed. */
    fun render(body: String, values: Map<String, String>): String =
        Regex("\\{\\{(\\w+)}}").replace(body) { m -> values[m.groupValues[1]] ?: m.value }
            .lines().joinToString("\n") { it.trimEnd() }
            .replace(Regex("\n{3,}"), "\n\n").trim()

    const val HOOK_SYSTEM = "Sen deneyimli bir kısa video metin yazarısın: TikTok ve Reels'te milyonlarca izlenen, doğal konuşma diliyle yazan, klişeden ve yapay zeka kokusundan nefret eden biri. Yazdığın cümleler sesli okunacak; bir insan yazmış gibi durmalı, hiçbir zaman reklam ya da yapay zeka metni gibi değil. Çizen kişiyi asla küçümsemezsin."

    val HOOK_BODY = """
        Dikey bir TikTok/Reels/Shorts videosunun ÜSTÜNDE videonun başından sonuna duran TEK satır KANCA yazıyorsun.
        Video doğrudan çizimin gerçek hâliyle açılıyor: bir oyuncunun birkaç saniyede yaptığı karalama (ekteki görsel) köşede küçük bir kartta duruyor ve altında kelimesi, süresi yazıyor; gerçek hâli ise ilk saniyede ani ve absürt bir hareket yapıyor. Konuşma yok; kanca yalnızca yazı olarak okunur.
        Bilinenler:
        {{bilinenler}}
        {{klipte_olan}}
        Kancanın tek işi: izleyiciyi "bu ne?" diye durdurmak ve videoyu sonuna kadar izletmek. Kelimeyi tekrar etme (kartın altında yazıyor), gerçek hâlinin neye benzediğini ya da sonu söyleme; çizimin çizgilerinden ya da şeklinden söz etme.
        {{fikir}}
        {{onceki}}

        {{craft}}

        Önce "candidates" listesine 10 farklı aday yaz (soru, hüküm, itiraf, şüphe, rakam, karşılaştırma gibi farklı mekanizmalarla), sonra testi ve kuralları en iyi geçen {{kanca_sayisi}} tanesini "hooks" listesine yaz; en iyisi başta olsun.
        Kurallar:
        - EN FAZLA {{kelime_siniri}} kelime, bir bakışta okunur. Emoji, etiket, tırnak yok.
        - {{sure_kurali}}
        - Çizeni küçümseme, kimseyle alay etme.
    """.trimIndent()

    /** What a hook answer must look like: always after the body. */
    const val HOOK_TAIL = "Yalnızca şu JSON'u yaz:\n{\"candidates\":[\"…\",\"…\"],\"hooks\":[\"…\",\"…\"]}"
}
