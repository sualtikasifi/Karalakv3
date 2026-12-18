package com.sualtikasifi.cizimhafiza.presentation.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ChartPoint
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleIconButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleNotice
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSection
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSkeleton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleTextField
import com.sualtikasifi.cizimhafiza.presentation.reports.console.LineChart
import com.sualtikasifi.cizimhafiza.presentation.reports.console.NoticeKind
import com.sualtikasifi.cizimhafiza.presentation.reports.console.StatTile
import com.sualtikasifi.cizimhafiza.presentation.reports.console.humanize
import com.sualtikasifi.cizimhafiza.presentation.reports.console.noticeKindOf
import com.sualtikasifi.cizimhafiza.util.PlayerAdmin
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class InstallDay(val d: String, val installs: Long, val uninstalls: Long, val active: Long)
data class CampaignRow(val campaign: String, val source: String, val acquisitions: Long, val visitors: Long)
data class UsersDay(val d: String, val active: Long, val newUsers: Long, val android: Long, val web: Long)
data class ChannelRow(val source: String, val medium: String, val campaign: String, val newUsers: Long)

data class GrowthHalf(val on: Boolean = false, val setupNeeded: Boolean = false, val setupError: String = "", val error: String = "", val at: Long = 0)

data class GrowthSummary(
    val lastRunAt: Long = 0,
    val account: String = "",
    val play: GrowthHalf = GrowthHalf(),
    val installs: List<InstallDay> = emptyList(),
    val campaigns: List<CampaignRow> = emptyList(),
    val sources: List<CampaignRow> = emptyList(),
    val ga4: GrowthHalf = GrowthHalf(),
    val users: List<UsersDay> = emptyList(),
    val channels: List<ChannelRow> = emptyList()
)

/** Reading growth/summary and growth/config (functions/src/playGrowth.ts). */
object GrowthModel {
    const val SUMMARY = "growth/summary"
    const val CONFIG = "growth/config"

    private fun Any?.long(): Long = (this as? Number)?.toLong() ?: 0L
    private fun Any?.text(): String = this as? String ?: ""
    private fun Any?.list(): List<Map<*, *>> = (this as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }

    private fun half(m: Map<*, *>?): GrowthHalf {
        if (m == null) return GrowthHalf()
        val setup = m["setup"] as? Map<*, *>
        return GrowthHalf(on = true, setupNeeded = setup?.get("needed") == true, setupError = setup?.get("error").text(), error = m["error"].text(), at = m["at"].long())
    }

    fun summary(d: Map<String, Any?>?): GrowthSummary {
        if (d == null) return GrowthSummary()
        val play = d["play"] as? Map<*, *>
        val ga4 = d["ga4"] as? Map<*, *>
        return GrowthSummary(
            lastRunAt = d["lastRunAt"].long(), account = d["account"].text(),
            play = half(play),
            installs = play?.get("days").list().map { InstallDay(it["d"].text(), it["installs"].long(), it["uninstalls"].long(), it["active"].long()) },
            campaigns = play?.get("campaigns").list().map { CampaignRow(it["campaign"].text(), it["source"].text(), it["acquisitions"].long(), it["visitors"].long()) },
            sources = play?.get("sources").list().map { CampaignRow("", it["source"].text(), it["acquisitions"].long(), it["visitors"].long()) },
            ga4 = half(ga4),
            users = ga4?.get("days").list().map { UsersDay(it["d"].text(), it["active"].long(), it["newUsers"].long(), it["android"].long(), it["web"].long()) },
            channels = ga4?.get("channels").list().map { ChannelRow(it["source"].text(), it["medium"].text(), it["campaign"].text(), it["newUsers"].long()) }
        )
    }

    /** What the developer pastes (the gs:// address Play Console copies, or the bare name) → the bucket's name; "" when it is not Play's. */
    fun bucketOf(input: String): String =
        Regex("^(?:gs://)?(pubsite_prod_[A-Za-z0-9_]{1,80})(?:/.*)?$").find(input.trim())?.groupValues?.get(1).orEmpty()

    /** "properties/123456789" or "123456789" → "123456789"; "" otherwise (a G-... measurement id is not it). */
    fun propertyOf(input: String): String = Regex("^(?:properties/)?(\\d{4,15})$").find(input.trim())?.groupValues?.get(1).orEmpty()

    /** "2026-12-15" → "15 Ara". */
    fun shortDay(d: String): String = runCatching {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(d) ?: return d
        SimpleDateFormat("d MMM", Locale("tr")).format(date)
    }.getOrDefault(d)

    fun conversion(acquisitions: Long, visitors: Long): String =
        if (visitors <= 0) "—" else "%" + (acquisitions * 100 / visitors)
}

data class GrowthState(
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val summary: GrowthSummary = GrowthSummary(),
    val bucket: String = "",
    val property: String = "",
    val saving: Boolean = false,
    val message: String? = null,
    val error: String? = null
)

@HiltViewModel
class GrowthViewModel @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val admin: PlayerAdmin
) : ViewModel() {
    private val _state = MutableStateFlow(GrowthState())
    val state: StateFlow<GrowthState> = _state.asStateFlow()

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching {
                coroutineScope {
                    val summary = async { firestore.document(GrowthModel.SUMMARY).get(Source.SERVER).await() }
                    val config = async { firestore.document(GrowthModel.CONFIG).get(Source.SERVER).await() }
                    summary.await() to config.await()
                }
            }.onSuccess { (summary, config) ->
                _state.update {
                    it.copy(
                        loaded = true, loading = false, summary = GrowthModel.summary(summary.data),
                        bucket = config.getString("playBucket").orEmpty(), property = config.getString("ga4Property").orEmpty()
                    )
                }
            }.onFailure { e -> _state.update { it.copy(loaded = true, loading = false, error = e.message ?: "Okunamadı") } }
        }
    }

    fun save(bucketInput: String, propertyInput: String) {
        val bucket = GrowthModel.bucketOf(bucketInput)
        val property = GrowthModel.propertyOf(propertyInput)
        if (bucketInput.isNotBlank() && bucket.isEmpty()) {
            _state.update { it.copy(error = "Bu bir Play rapor klasörü değil: Play Console > Raporları indir > İstatistikler > \"Cloud Storage URI'sini kopyala\" ile gelen gs://pubsite_prod_... adresini yapıştır.") }
            return
        }
        if (propertyInput.isNotBlank() && property.isEmpty()) {
            _state.update { it.copy(error = "Mülk kimliği yalnız rakamlardır (Analytics > Yönetici > Mülk ayarları). G- ile başlayan ölçüm kimliği değil.") }
            return
        }
        _state.update { it.copy(saving = true, message = null, error = null) }
        viewModelScope.launch {
            runCatching {
                admin.audited("growth-config", "growth", listOf(bucket, property).filter { it.isNotBlank() }.joinToString(" · ")) { batch ->
                    batch.set(
                        firestore.document(GrowthModel.CONFIG),
                        mapOf("playBucket" to bucket, "ga4Property" to property, "updatedAt" to System.currentTimeMillis())
                    )
                }
            }.onSuccess {
                _state.update { it.copy(saving = false, bucket = bucket, property = property, message = "Kaydedildi: rakamlar bu gece okunur. Hemen görmek için GitHub > Actions > League scheduled tasks > Run workflow > play-growth.") }
            }.onFailure { e -> _state.update { it.copy(saving = false, error = e.message ?: "Kaydedilemedi") } }
        }
    }
}

private fun stamp(millis: Long): String =
    if (millis <= 0L) "—" else SimpleDateFormat("d MMM HH:mm", Locale("tr")).format(Date(millis))

@Composable
internal fun GrowthPanel(viewModel: GrowthViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }
    val s = state.summary

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(Console.Gap)
    ) {
        state.error?.let { ConsoleNotice(humanize(it), kind = NoticeKind.Error) }
        state.message?.let { ConsoleNotice(it, kind = noticeKindOf(it)) }
        if (!state.loaded) {
            ConsoleSkeleton(rows = 3, rowHeight = 100.dp)
            return@Column
        }

        // ---- Play
        if (s.play.setupNeeded) {
            PlaySetupCard(
                title = "Play raporları için kurulum",
                account = s.account,
                steps = listOf(
                    "Play Console > Kullanıcılar ve izinler'de servis hesabına \"Uygulama bilgilerini görüntüle ve toplu raporları indir\" iznini Hesap genelinde (tüm uygulamalar) ver.",
                    "İzin raporlara bir güne kadar yansıyabilir; ertesi gece rakamlar gelir."
                ),
                error = s.play.setupError
            )
        }
        if (s.play.error.isNotBlank()) ConsoleNotice("Play raporları okunamadı: ${s.play.error.take(200)}", kind = NoticeKind.Warning)
        if (s.installs.isNotEmpty()) {
            val last = s.installs.last()
            val week = s.installs.takeLast(7)
            Row(horizontalArrangement = Arrangement.spacedBy(Console.Gap)) {
                StatTile(
                    "Yükleme · ${GrowthModel.shortDay(last.d)}", Console.compact(last.installs.toDouble()), modifier = Modifier.weight(1f),
                    changeCaption = "7 gün: ${week.sumOf { it.installs }}", trend = s.installs.map { it.installs.toFloat() }, trendColor = Console.Good
                )
                StatTile(
                    "Kaldırma", Console.compact(last.uninstalls.toDouble()), modifier = Modifier.weight(1f),
                    changeCaption = "7 gün: ${week.sumOf { it.uninstalls }}", trend = s.installs.map { it.uninstalls.toFloat() }, trendColor = Console.Critical
                )
            }
            if (last.active > 0) {
                StatTile("Aktif cihazlardaki yükleme", Console.compact(last.active.toDouble()), modifier = Modifier.fillMaxWidth(), trend = s.installs.map { it.active.toFloat() })
            }
            ConsoleSection("Günlük yükleme (Play)", subtitle = "Son 30 gün · Play raporları 2-3 gün geriden gelir") {
                LineChart(s.installs.map { ChartPoint(GrowthModel.shortDay(it.d), it.installs.toDouble()) }, color = Console.Good, height = 150.dp)
            }
        }
        if (s.campaigns.isNotEmpty()) {
            ConsoleSection("Kampanyalar (UTM)", subtitle = "Mağaza sayfasına gelip yükleyenler, son 30 gün · video serileri burada") {
                TableHeader("Kampanya", "Yükleme", "Ziyaret", "Dönüşüm")
                s.campaigns.forEach { c ->
                    TableRow(c.campaign + if (c.source.isNotBlank()) " · ${c.source}" else "", c.acquisitions.toString(), c.visitors.toString(), GrowthModel.conversion(c.acquisitions, c.visitors))
                }
            }
        }
        if (s.sources.isNotEmpty()) {
            ConsoleSection("Trafik kaynakları", subtitle = "Mağaza sayfasının ziyaretçileri nereden geldi, son 30 gün") {
                TableHeader("Kaynak", "Yükleme", "Ziyaret", "Dönüşüm")
                s.sources.forEach { c -> TableRow(c.source, c.acquisitions.toString(), c.visitors.toString(), GrowthModel.conversion(c.acquisitions, c.visitors)) }
            }
        }

        // ---- Google Analytics
        if (s.ga4.setupNeeded) {
            PlaySetupCard(
                title = "Google Analytics için kurulum",
                account = s.account,
                steps = listOf(
                    "Google Cloud Console'da servis hesabının projesinde \"Google Analytics Data API\"yi etkinleştir.",
                    "Analytics > Yönetici > Mülk erişim yönetimi > + > servis hesabını \"Görüntüleyen\" olarak ekle.",
                    "Ertesi gece rakamlar gelir."
                ),
                error = s.ga4.setupError
            )
        }
        if (s.ga4.error.isNotBlank()) ConsoleNotice("Analytics okunamadı: ${s.ga4.error.take(200)}", kind = NoticeKind.Warning)
        if (s.users.isNotEmpty()) {
            val y = s.users.last()
            Row(horizontalArrangement = Arrangement.spacedBy(Console.Gap)) {
                StatTile(
                    "Aktif · ${GrowthModel.shortDay(y.d)}", Console.compact(y.active.toDouble()), modifier = Modifier.weight(1f),
                    changeCaption = if (y.web > 0) "Android ${y.android} · web ${y.web}" else null, trend = s.users.map { it.active.toFloat() }
                )
                StatTile(
                    "Yeni kullanıcı", Console.compact(y.newUsers.toDouble()), modifier = Modifier.weight(1f),
                    changeCaption = "7 gün: ${s.users.takeLast(7).sumOf { it.newUsers }}", trend = s.users.map { it.newUsers.toFloat() }, trendColor = Console.Blue
                )
            }
            ConsoleSection("Günlük aktif kullanıcı (Analytics)", subtitle = "Son 30 gün, uygulama ve web") {
                LineChart(s.users.map { ChartPoint(GrowthModel.shortDay(it.d), it.active.toDouble()) }, color = Console.Blue, height = 150.dp)
            }
        }
        if (s.channels.isNotEmpty()) {
            ConsoleSection("Yeni kullanıcılar nereden geldi", subtitle = "İlk geldikleri kaynak / ortam / kampanya, son 30 gün") {
                TableHeader("Kaynak", "Yeni", "", "")
                s.channels.forEach { c ->
                    TableRow(listOf(c.source, c.medium, c.campaign).filter { it.isNotBlank() && !it.startsWith("(") }.joinToString(" · ").ifBlank { "(doğrudan)" }, c.newUsers.toString(), "", "")
                }
            }
        }

        // ---- where the figures come from
        var bucket by rememberSaveable(state.bucket) { mutableStateOf(state.bucket) }
        var property by rememberSaveable(state.property) { mutableStateOf(state.property) }
        ConsoleSection(
            "Veri kaynakları",
            subtitle = if (s.lastRunAt > 0) "Son okuma ${stamp(s.lastRunAt)} · her gece" else "Henüz okunmadı · her gece 03:53",
            trailing = { ConsoleIconButton(Icons.Filled.Refresh, contentDescription = "Yenile", onClick = viewModel::load, enabled = !state.loading) }
        ) {
            ConsoleTextField(
                value = bucket, onValueChange = { bucket = it.trim() }, modifier = Modifier.fillMaxWidth(),
                label = "Play rapor klasörü",
                placeholder = "gs://pubsite_prod_rev_…",
                supporting = "Play Console > Raporları indir > İstatistikler > \"Cloud Storage URI'sini kopyala\""
            )
            Spacer(Modifier.height(8.dp))
            ConsoleTextField(
                value = property, onValueChange = { property = it.trim() }, modifier = Modifier.fillMaxWidth(),
                label = "Google Analytics mülk kimliği",
                placeholder = "123456789",
                supporting = "Analytics > Yönetici > Mülk ayarları > Mülk kimliği (yalnız rakamlar)"
            )
            Spacer(Modifier.height(10.dp))
            ConsoleButton(
                "Kaydet", onClick = { viewModel.save(bucket, property) }, modifier = Modifier.fillMaxWidth(),
                enabled = !state.saving && (bucket != state.bucket || property != state.property), loading = state.saving, icon = Icons.Filled.Save
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "İkisi de ücretsiz okunur; servis hesabına yalnız okuma izni verilir. Biri boş kalırsa o yarı gösterilmez.",
                style = Console.Small
            )
        }
    }
}

@Composable
private fun TableHeader(a: String, b: String, c: String, d: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(a, style = Console.Label, modifier = Modifier.weight(1f))
        listOf(b, c, d).forEach { Text(it, style = Console.Label, modifier = Modifier.width(58.dp), textAlign = TextAlign.End) }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Console.Grid))
}

@Composable
private fun TableRow(a: String, b: String, c: String, d: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(a, style = Console.Small.copy(color = Console.Ink, fontSize = 12.5.sp), modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        listOf(b, c, d).forEach { Text(it, style = Console.Small.copy(color = Console.Ink), modifier = Modifier.width(58.dp), textAlign = TextAlign.End) }
    }
}
