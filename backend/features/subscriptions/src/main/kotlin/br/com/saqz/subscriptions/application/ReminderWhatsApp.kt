package br.com.saqz.subscriptions.application

import java.net.URI
import java.time.Instant
import java.time.ZoneId

/** Botão de WhatsApp que abre uma página web: o rótulo é o que a pessoa lê e [url] vai só no botão, nunca no texto. */
data class ReminderWhatsAppButton(val label: String, val url: String)

/**
 * WhatsApp particular de um aviso do dono (fim do teste e atraso). O [text] nunca traz URL: o destino web vai no [button], que
 * fica de fora quando não há destino válido e seguro (o aviso sai só em texto).
 */
data class ReminderWhatsAppMessage(val text: String, val button: ReminderWhatsAppButton? = null)

private const val NAME_LIMIT = 60
private val URL_IN_NAME = Regex("""(?i)(https?://|www\.)\S*""")
private val FORMATTING = Regex("""[*_~`]""")
private val BLANKS = Regex("""\s+""")

/**
 * Nome de grupo seguro para entrar no texto: sem marcação de negrito/itálico do WhatsApp (que quebraria o destaque da frase), sem
 * quebra de linha e sem endereço web (a URL nunca vai no texto). Nulo quando não sobra nada.
 */
internal fun whatsAppName(raw: String?): String? {
    val clean = raw.orEmpty().replace(URL_IN_NAME, " ").replace(FORMATTING, "").replace(BLANKS, " ").trim()
    if (clean.isEmpty()) return null
    if (clean.length <= NAME_LIMIT) return clean
    val cut = if (Character.isHighSurrogate(clean[NAME_LIMIT - 1])) NAME_LIMIT - 1 else NAME_LIMIT
    return clean.substring(0, cut).trimEnd()
}

/**
 * Link de fatura que pode ir num botão: https do próprio Asaas (`asaas.com` ou subdomínio), sem credenciais na URL, sem porta
 * estranha, sem espaço nem caractere de controle. Qualquer outra coisa vira nulo. Mesma regra dos recebimentos.
 */
internal fun safeInvoiceUrl(url: String?): String? {
    val value = url?.trim()?.takeIf { it.isNotEmpty() && it.length <= 2048 && it.none { c -> c.isWhitespace() || c.isISOControl() } }
        ?: return null
    val uri = runCatching { URI(value) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    val official = host == "asaas.com" || host.endsWith(".asaas.com")
    return value.takeIf { official && uri.scheme.equals("https", ignoreCase = true) && uri.userInfo == null && (uri.port == -1 || uri.port == 443) }
}

/** "às" (ou "à", para a 1h) antes do horário de [at] no fuso [zone]: "às 18h", "à 1h". */
internal fun clockPreposition(at: Instant, zone: ZoneId): String = if (at.atZone(zone).hour == 1) "à" else "às"

/** "as" (ou "a", para a 1h) depois de "até": "até as 18h", "até a 1h". */
internal fun untilArticle(at: Instant, zone: ZoneId): String = if (at.atZone(zone).hour == 1) "a" else "as"
