package com.bruna.assistant.actions

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.bruna.assistant.accessibility.BrunaAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ActionExecutionResult(
    val ok: Boolean,
    val badge: String,
    val responseJson: JSONObject
)

class AndroidActionExecutor(private val context: Context) {

    suspend fun execute(name: String, args: JSONObject): ActionExecutionResult = when (name) {
        "open_app" -> openApp(args.optString("app_name"))
        "list_installed_apps" -> listInstalledApps(args.optString("filter"))
        "open_whatsapp_chat" -> openWhatsAppChat(
            args.optString("contact_or_phone"),
            args.optString("message")
        )
        "make_phone_call" -> makePhoneCall(
            args.optString("contact_or_phone"),
            args.optBoolean("direct_call", false)
        )
        "send_sms" -> sendSms(
            args.optString("contact_or_phone"),
            args.optString("message")
        )
        "set_alarm" -> setAlarm(
            args.optInt("hour", 7),
            args.optInt("minute", 0),
            args.optString("label")
        )
        "set_timer" -> setTimer(
            args.optInt("seconds", 60),
            args.optString("label")
        )
        "open_url_or_search" -> openUrlOrSearch(args.optString("query_or_url"))
        "play_music_or_video" -> playMusicOrVideo(
            args.optString("query"),
            args.optString("app", "auto")
        )
        "toggle_flashlight" -> toggleFlashlight(args.optBoolean("enabled", true))
        "adjust_volume" -> adjustVolume(
            args.optString("stream", "media"),
            args.optString("action", "up"),
            if (args.has("percent")) args.optInt("percent") else null
        )
        "open_system_settings" -> openSystemSettings(args.optString("section", "main"))
        "get_device_status" -> getDeviceStatus()
        "copy_to_clipboard" -> copyToClipboard(args.optString("text"))

        // Accessibility screen agent tools
        "get_screen_content" -> getScreenContent()
        "tap_element" -> tapElement(
            if (args.has("element_id")) args.optInt("element_id") else null,
            args.optString("text_fallback").ifBlank { null }
        )
        "tap_coordinates" -> tapCoordinates(
            args.optInt("x", 0),
            args.optInt("y", 0)
        )
        "type_text" -> typeText(
            args.optString("text"),
            if (args.has("element_id")) args.optInt("element_id") else null,
            args.optBoolean("press_enter", false)
        )
        "scroll_screen" -> scrollScreen(args.optString("direction", "down"))
        "press_system_button" -> pressSystemButton(args.optString("button", "back"))
        "wait_seconds" -> waitSeconds(args.optInt("seconds", 2))

        else -> result(false, "Ação desconhecida", "Ferramenta não reconhecida: $name")
    }

    private fun openApp(appName: String): ActionExecutionResult {
        if (appName.isBlank()) return result(false, "Abrir app", "Nome do app não informado.")
        val normalizedQuery = resolveAlias(normalize(appName))
        val launcherApps = queryLauncherApps()

        val match = launcherApps.firstOrNull { normalize(it.first) == normalizedQuery }
            ?: launcherApps.firstOrNull { normalize(it.first).startsWith(normalizedQuery) }
            ?: launcherApps.firstOrNull { normalize(it.first).contains(normalizedQuery) }
            ?: launcherApps.firstOrNull { normalizedQuery.contains(normalize(it.first)) && it.first.length >= 3 }
            ?: launcherApps.firstOrNull { it.second.lowercase().contains(normalizedQuery) }

        if (match == null) {
            return result(
                false,
                "App não encontrado",
                "Não encontrei o aplicativo \"$appName\" instalado neste celular."
            )
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(match.second)
            ?: return result(false, "Abrir app", "Não foi possível abrir ${match.first}.")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return result(true, "Abriu ${match.first}", "Aplicativo ${match.first} (${match.second}) aberto com sucesso.")
    }

    private fun listInstalledApps(filter: String): ActionExecutionResult {
        val normFilter = normalize(filter)
        val apps = queryLauncherApps()
            .filter { normFilter.isBlank() || normalize(it.first).contains(normFilter) }
            .take(40)
            .map { "${it.first} (${it.second})" }

        return result(
            true,
            "Listou apps",
            if (apps.isEmpty()) "Nenhum app encontrado com esse filtro." else apps.joinToString(", ")
        )
    }

    private fun openWhatsAppChat(contactOrPhone: String, message: String): ActionExecutionResult {
        val phone = resolvePhoneNumber(contactOrPhone)
        if (phone != null) {
            val cleaned = normalizeBrazilianWhatsAppNumber(phone)
            val encodedMsg = URLEncoder.encode(message, "UTF-8")
            val uri = if (message.isNotBlank()) {
                Uri.parse("https://api.whatsapp.com/send?phone=$cleaned&text=$encodedMsg")
            } else {
                Uri.parse("https://api.whatsapp.com/send?phone=$cleaned")
            }
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (isPackageInstalled("com.whatsapp")) {
                    setPackage("com.whatsapp")
                } else if (isPackageInstalled("com.whatsapp.w4b")) {
                    setPackage("com.whatsapp.w4b")
                }
            }
            return try {
                context.startActivity(intent)
                result(
                    true,
                    "WhatsApp: $contactOrPhone",
                    "Conversa no WhatsApp aberta para $contactOrPhone ($cleaned)." +
                        if (message.isNotBlank()) " Mensagem preenchida; falta apenas tocar em Enviar." else ""
                )
            } catch (e: Exception) {
                result(false, "Erro no WhatsApp", "Não foi possível abrir o WhatsApp: ${e.message}")
            }
        }

        // If contact wasn't resolved to a phone number, open WhatsApp directly so Accessibility agent can search
        val opened = openApp("WhatsApp")
        return if (opened.ok) {
            result(
                true,
                "Abriu WhatsApp",
                "Não encontrei o número de \"$contactOrPhone\" nos contatos (verifique permissão de Contatos), mas abri o WhatsApp para você buscar pela tela."
            )
        } else {
            opened
        }
    }

    private fun makePhoneCall(contactOrPhone: String, directCall: Boolean): ActionExecutionResult {
        val phone = resolvePhoneNumber(contactOrPhone)
            ?: return result(
                false,
                "Contato não encontrado",
                "Não encontrei o número de telefone para \"$contactOrPhone\". Peça o número ou verifique a permissão de Contatos."
            )

        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val action = if (directCall && hasCallPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(phone)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        val badge = if (action == Intent.ACTION_CALL) "Ligando: $contactOrPhone" else "Discador: $contactOrPhone"
        val detail = if (action == Intent.ACTION_CALL) {
            "Ligação iniciada para $contactOrPhone ($phone)."
        } else {
            "Discador aberto com o número de $contactOrPhone ($phone)."
        }
        return result(true, badge, detail)
    }

    private fun sendSms(contactOrPhone: String, message: String): ActionExecutionResult {
        val phone = resolvePhoneNumber(contactOrPhone) ?: contactOrPhone
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phone)}")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            result(true, "SMS para $contactOrPhone", "App de SMS aberto com a mensagem pronta para $contactOrPhone.")
        } catch (e: Exception) {
            result(false, "Erro no SMS", "Não foi possível abrir o app de SMS: ${e.message}")
        }
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): ActionExecutionResult {
        val safeHour = hour.coerceIn(0, 23)
        val safeMin = minute.coerceIn(0, 59)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, safeHour)
            putExtra(AlarmClock.EXTRA_MINUTES, safeMin)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            val timeStr = String.format(Locale.ROOT, "%02d:%02d", safeHour, safeMin)
            result(true, "Alarme $timeStr", "Alarme configurado para $timeStr" + if (label.isNotBlank()) " ($label)." else ".")
        } catch (e: Exception) {
            result(false, "Erro no alarme", "Não foi possível criar o alarme: ${e.message}")
        }
    }

    private fun setTimer(seconds: Int, label: String): ActionExecutionResult {
        val safeSeconds = seconds.coerceIn(1, 86400)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            result(true, "Timer ${safeSeconds}s", "Timer de $safeSeconds segundos iniciado.")
        } catch (e: Exception) {
            result(false, "Erro no timer", "Não foi possível criar o timer: ${e.message}")
        }
    }

    private fun openUrlOrSearch(queryOrUrl: String): ActionExecutionResult {
        val trimmed = queryOrUrl.trim()
        if (trimmed.isBlank()) return result(false, "Pesquisa vazia", "Informe o que pesquisar ou qual site abrir.")
        val url = when {
            trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${URLEncoder.encode(trimmed, "UTF-8")}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return result(true, "Pesquisou: ${trimmed.take(24)}", "Aberto no navegador: $url")
    }

    private fun playMusicOrVideo(query: String, app: String): ActionExecutionResult {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val target = app.lowercase(Locale.ROOT)

        val intent = when {
            target == "spotify" || (target == "auto" && isPackageInstalled("com.spotify.music") && !query.contains("vídeo", true)) -> {
                Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:$encoded")).apply {
                    setPackage("com.spotify.music")
                }
            }
            target == "youtube_music" && isPackageInstalled("com.google.android.apps.youtube.music") -> {
                Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=$encoded")).apply {
                    setPackage("com.google.android.apps.youtube.music")
                }
            }
            else -> {
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
                    if (isPackageInstalled("com.google.android.youtube")) {
                        setPackage("com.google.android.youtube")
                    }
                }
            }
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            result(true, "Tocar: ${query.take(22)}", "Busca aberta para \"$query\". Se quiser, posso usar o agente de tela para tocar o primeiro resultado.")
        } catch (e: Exception) {
            openUrlOrSearch("youtube $query")
        }
    }

    private fun toggleFlashlight(enabled: Boolean): ActionExecutionResult {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }

            if (cameraId == null) {
                return result(false, "Lanterna indisponível", "Este aparelho não possui flash disponível.")
            }

            cameraManager.setTorchMode(cameraId, enabled)
            val label = if (enabled) "Lanterna ligada" else "Lanterna desligada"
            result(true, label, "$label com sucesso.")
        } catch (e: Exception) {
            result(false, "Erro na lanterna", "Não foi possível alterar a lanterna: ${e.message}")
        }
    }

    private fun adjustVolume(stream: String, action: String, percent: Int?): ActionExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val streamType = when (stream.lowercase()) {
            "ring", "toque" -> AudioManager.STREAM_RING
            "alarm", "alarme" -> AudioManager.STREAM_ALARM
            else -> AudioManager.STREAM_MUSIC
        }
        val maxVol = am.getStreamMaxVolume(streamType).coerceAtLeast(1)

        when (action.lowercase()) {
            "up", "aumentar" -> am.adjustStreamVolume(streamType, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "down", "diminuir" -> am.adjustStreamVolume(streamType, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "mute", "silenciar" -> am.setStreamVolume(streamType, 0, AudioManager.FLAG_SHOW_UI)
            "max", "maximo" -> am.setStreamVolume(streamType, maxVol, AudioManager.FLAG_SHOW_UI)
            "set" -> {
                val pct = (percent ?: 50).coerceIn(0, 100)
                val target = (maxVol * pct / 100f).toInt().coerceIn(0, maxVol)
                am.setStreamVolume(streamType, target, AudioManager.FLAG_SHOW_UI)
            }
            else -> am.adjustStreamVolume(streamType, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
        }

        val current = am.getStreamVolume(streamType)
        val pctNow = (current * 100 / maxVol)
        return result(true, "Volume: $pctNow%", "Volume ($stream) ajustado para aproximadamente $pctNow%.")
    }

    private fun openSystemSettings(section: String): ActionExecutionResult {
        val action = when (section.lowercase()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "sound", "som" -> Settings.ACTION_SOUND_SETTINGS
            "display", "tela", "brilho" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery", "bateria" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "accessibility", "acessibilidade" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "location", "gps", "localizacao" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "airplane", "aviao" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
        return result(true, "Ajustes: $section", "Configurações ($section) abertas.")
    }

    private fun getDeviceStatus(): ActionExecutionResult {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val batteryPct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        val now = Date()
        val timeFmt = SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(now)
        val dateFmt = SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", Locale("pt", "BR")).format(now)
        val activePkg = BrunaAccessibilityService.currentPackage.value.ifBlank { "desconhecido" }
        val info = "Hora: $timeFmt | Data: $dateFmt | Bateria: $batteryPct% (${if (charging) "carregando" else "fora da tomada"}) | App atual: $activePkg"
        return result(true, "Status: $timeFmt • $batteryPct%", info)
    }

    private fun copyToClipboard(text: String): ActionExecutionResult {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Bruna", text))
        return result(true, "Texto copiado", "Texto copiado para a área de transferência.")
    }

    // --- Accessibility Screen Agent Actions ---

    private fun getScreenContent(): ActionExecutionResult {
        val svc = BrunaAccessibilityService.instance
            ?: return result(
                false,
                "Acessibilidade desativada",
                "O serviço 'Bruna — Agente de Tela' não está ativo nas Configurações de Acessibilidade do Android."
            )
        val snapshot = svc.captureScreen()
        return result(true, "Leu a tela", snapshot.toPromptText())
    }

    private suspend fun tapElement(elementId: Int?, textFallback: String?): ActionExecutionResult {
        val svc = BrunaAccessibilityService.instance
            ?: return result(false, "Acessibilidade desativada", "Ative o serviço 'Bruna — Agente de Tela' em Acessibilidade.")
        val (ok, msg) = svc.tapElement(elementId, textFallback)
        return result(ok, if (ok) "Tocou na tela" else "Falha ao tocar", msg)
    }

    private suspend fun tapCoordinates(x: Int, y: Int): ActionExecutionResult {
        val svc = BrunaAccessibilityService.instance
            ?: return result(false, "Acessibilidade desativada", "Ative o serviço 'Bruna — Agente de Tela' em Acessibilidade.")
        val ok = svc.tapCoordinates(x, y)
        return result(ok, "Toque ($x,$y)", if (ok) "Toque realizado em ($x, $y)." else "Não consegui tocar em ($x, $y).")
    }

    private suspend fun typeText(text: String, elementId: Int?, pressEnter: Boolean): ActionExecutionResult {
        val svc = BrunaAccessibilityService.instance
            ?: return result(false, "Acessibilidade desativada", "Ative o serviço 'Bruna — Agente de Tela' em Acessibilidade.")
        val (ok, msg) = svc.typeText(text, elementId, pressEnter)
        return result(ok, if (ok) "Digitou texto" else "Falha ao digitar", msg)
    }

    private suspend fun scrollScreen(direction: String): ActionExecutionResult {
        val svc = BrunaAccessibilityService.instance
            ?: return result(false, "Acessibilidade desativada", "Ative o serviço 'Bruna — Agente de Tela' em Acessibilidade.")
        val (ok, msg) = svc.scrollScreen(direction)
        return result(ok, "Rolou tela", msg)
    }

    private fun pressSystemButton(button: String): ActionExecutionResult {
        val svc = BrunaAccessibilityService.instance
            ?: return result(false, "Acessibilidade desativada", "Ative o serviço 'Bruna — Agente de Tela' em Acessibilidade.")
        val (ok, msg) = svc.pressGlobalButton(button)
        return result(ok, "Botão: $button", msg)
    }

    private suspend fun waitSeconds(seconds: Int): ActionExecutionResult {
        val clamped = seconds.coerceIn(1, 5)
        withContext(Dispatchers.Default) {
            delay(clamped * 1000L)
        }
        return result(true, "Aguardou ${clamped}s", "Aguardou $clamped segundos.")
    }

    // --- Helpers ---

    private fun queryLauncherApps(): List<Pair<String, String>> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val infos = pm.queryIntentActivities(mainIntent, 0)
        return infos.map { ri ->
            val label = ri.loadLabel(pm)?.toString().orEmpty()
            val pkg = ri.activityInfo.packageName
            label to pkg
        }.distinctBy { it.second }
    }

    private fun isPackageInstalled(pkg: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun resolvePhoneNumber(contactOrPhone: String): String? {
        val digitsOnly = contactOrPhone.filter { it.isDigit() || it == '+' }
        if (digitsOnly.count { it.isDigit() } >= 8) {
            return digitsOnly
        }

        val hasContactsPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContactsPerm) return null

        val normTarget = normalize(contactOrPhone)
        var bestPhone: String? = null
        var partialPhone: String? = null

        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null,
            null,
            null
        )

        cursor?.use { c ->
            val nameIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (c.moveToNext()) {
                val displayName = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else ""
                val number = if (numIdx >= 0) c.getString(numIdx).orEmpty() else ""
                if (number.isBlank()) continue
                val normName = normalize(displayName)
                if (normName == normTarget) {
                    bestPhone = number
                    break
                } else if (partialPhone == null && (normName.contains(normTarget) || normTarget.contains(normName))) {
                    partialPhone = number
                }
            }
        }
        return bestPhone ?: partialPhone
    }

    private fun result(ok: Boolean, badge: String, message: String): ActionExecutionResult {
        val json = JSONObject()
            .put("ok", ok)
            .put("message", message)
        return ActionExecutionResult(ok = ok, badge = badge, responseJson = json)
    }

    companion object {
        internal fun normalize(value: String): String {
            val decomposed = Normalizer.normalize(value.lowercase(Locale.ROOT).trim(), Normalizer.Form.NFD)
            return decomposed.replace(Regex("\\p{Mn}+"), "")
        }

        internal fun resolveAlias(normalized: String): String = when (normalized) {
            "zap", "zapzap", "whats", "wpp" -> "whatsapp"
            "insta", "ig" -> "instagram"
            "face", "fb" -> "facebook"
            "yt" -> "youtube"
            "ajustes", "config" -> "configuracoes"
            "fotos" -> "galeria"
            else -> normalized
        }

        internal fun normalizeBrazilianWhatsAppNumber(rawPhone: String): String {
            val digits = rawPhone.filter { it.isDigit() }
            return when {
                digits.startsWith("55") && digits.length >= 12 -> digits
                digits.length in 10..11 -> "55$digits"
                else -> digits
            }
        }
    }
}
