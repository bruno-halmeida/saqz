package br.com.saqz.subscriptions.application

import br.com.saqz.sharedkernel.job.JobLog
import br.com.saqz.sharedkernel.subscription.TrialEndingNotice
import br.com.saqz.sharedkernel.subscription.TrialUsage
import br.com.saqz.sharedkernel.subscription.TrialUsageLookup
import br.com.saqz.subscriptions.domain.OrganizerTrial
import java.text.NumberFormat
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/**
 * Marcos do aviso, em dias de calendário que faltam para o fim do teste: faltam 3, o dia do fim e, depois
 * dele, -3 e -14 (3 e 14 dias depois, DEB-078). O mais apertado de uma rodada é sempre o menor.
 */
internal val TRIAL_ENDING_MILESTONES = listOf(3, 0, -3, -14)

/** Quantos dias depois do fim o teste ainda pode receber o último aviso (o marco -14 e um dia de folga). */
internal const val TRIAL_ENDED_WINDOW_DAYS = 15L

interface TrialEndingRepository {
    /** Testes que terminam em até [ahead] e os que terminaram há até [behind] (teste que já acabou também recebe aviso). */
    fun around(now: java.time.Instant, ahead: Duration, behind: Duration): List<OrganizerTrial>

    /**
     * Reserva todos os marcos de [due] que ainda não existem. Devolve true quando o mais apertado (o menor)
     * foi reservado por esta chamada: só então o aviso sai. Uma chamada repetida devolve false.
     */
    fun claim(ownerUserId: UUID, due: List<Int>): Boolean

    /** Desfaz a reserva de [milestone] quando o aviso não pôde ser publicado, para a próxima rodada tentar de novo. */
    fun release(ownerUserId: UUID, milestone: Int)
}

/** WhatsApp particular do dono, com botão web; não faz nada sem WhatsApp ligado ou sem telefone. */
fun interface TrialEndingWhatsApp {
    fun send(ownerUserId: UUID, message: ReminderWhatsAppMessage)
}

/** Link para assinar que vai no corpo da central; o push curto abre o app na tela de planos. No WhatsApp o link vai só no botão. */
const val SUBSCRIBE_URL = "https://saqz.app/assinar"

/** Destino do botão "Ver planos" / "Escolher plano" do WhatsApp: a escolha do plano no site. */
const val WHATSAPP_PLANS_URL = "https://saqz.app/assinar/"

/** Destino do botão "Abrir meus grupos" do WhatsApp (primeiro aviso de quem não teve jogo com lista automática). */
const val WHATSAPP_GROUPS_URL = "https://saqz.app/criar/lista/?gestao"

/** Texto da central ([body]), o push curto ([push]) e o WhatsApp com botão ([whatsApp], sem URL no texto) de um marco. */
data class TrialEndingMessage(val body: String, val push: String, val whatsApp: ReminderWhatsAppMessage)

/**
 * Job diário: a 3 dias, no dia do fim do teste e 3 e 14 dias depois, quem ainda não assinou recebe, uma vez
 * por marco, o aviso na central, no push e no WhatsApp. Número e horário calculados aqui, no backend.
 */
class TrialEndingReminders(
    private val trials: TrialEndingRepository,
    private val paid: SubscriptionPlanLookup,
    private val usage: TrialUsageLookup,
    private val notice: TrialEndingNotice,
    private val whatsApp: TrialEndingWhatsApp,
    private val clock: Clock,
    private val zone: ZoneId = TRIAL_ZONE,
    private val prompts: TrialPromptStore? = null,
) {
    /** Devolve quantos avisos saíram nesta rodada. */
    fun run(): Int {
        val now = clock.instant()
        var sent = 0
        trials.around(now, Duration.ofDays(TRIAL_ENDING_MILESTONES.max() + 1L), Duration.ofDays(TRIAL_ENDED_WINDOW_DAYS + 1)).forEach { trial ->
            val daysLeft = trialDaysLeft(now, trial.endsAt, zone)
            if (daysLeft < -TRIAL_ENDED_WINDOW_DAYS) return@forEach
            // Depois do fim só valem os marcos de depois do fim: "termina hoje" não sai com o teste já acabado.
            val due = TRIAL_ENDING_MILESTONES.filter { daysLeft <= it && (it < 0 || trial.endsAt > now) }
            if (due.isEmpty() || paid.findEntitlingPlan(trial.ownerUserId) != null) return@forEach
            if (daysLeft == 1 || prompts?.schedule(trial.ownerUserId) != null ||
                prompts?.offerDate(trial.ownerUserId) == now.atZone(zone).toLocalDate()
            ) return@forEach
            val stats = usage.usageOf(trial.ownerUserId, trial.startedAt, now)
            if (!trials.claim(trial.ownerUserId, due)) return@forEach
            val milestone = due.min()
            val message = trialEndingMessage(milestone, daysLeft, trial.endsAt, stats, zone)
            val published = runCatching { notice.publish(trial.ownerUserId, message.body, message.push) }.getOrDefault(false)
            if (!published) {
                trials.release(trial.ownerUserId, milestone)
                JobLog.itemFailed("trial_ending", "reminder_not_published", "NOT_PUBLISHED", "userId" to trial.ownerUserId, "milestone" to milestone)
                return@forEach
            }
            runCatching { whatsApp.send(trial.ownerUserId, message.whatsApp) }
            JobLog.item("trial_ending", "reminder_sent", "userId" to trial.ownerUserId, "milestone" to milestone)
            sent++
        }
        return sent
    }
}

/**
 * Aviso do [milestone] (o menor marco devido). [daysLeft] só entra no "faltam N dias" do primeiro, para a rodada perdida
 * não dizer 3 quando faltam 2. Central e push seguem o resumo por uso do teste; o WhatsApp é o desenho com botão ([trialWhatsApp]).
 */
fun trialEndingMessage(milestone: Int, daysLeft: Int, endsAt: Instant, usage: TrialUsage, zone: ZoneId = TRIAL_ZONE): TrialEndingMessage {
    val whatsApp = trialWhatsApp(milestone, daysLeft, endsAt, usage, zone)
    if (milestone == -3) return afterTheEnd("Sua galera está esperando: seus grupos estão congelados. Assine para voltar de onde parou.", whatsApp)
    if (milestone < 0) return afterTheEnd("Seus grupos e o histórico seguem guardados. Quando quiser voltar, é só assinar.", whatsApp)
    val end = when (daysLeft) {
        0 -> "Seu teste termina hoje às ${formatClock(endsAt, zone)}."
        1 -> "Seu teste termina amanhã."
        else -> "Faltam $daysLeft dias do seu teste do Saqz."
    }
    val action = when (usage.automaticGames) {
        0 -> "Confira a conexão com o WhatsApp e envie sua primeira lista."
        1 -> "Sua primeira lista já funcionou. Confira o próximo jogo do grupo."
        else -> "${usage.automaticGames} jogos com lista automática e ${usage.automaticConfirmations} presenças. Veja os planos."
    }
    val text = "$end $action"
    return TrialEndingMessage(if (usage.automaticGames >= 2) "$text $SUBSCRIBE_URL" else text, text, whatsApp)
}

/** DEB-078: o push é o próprio texto, sem o link (o toque abre a tela de planos). */
private fun afterTheEnd(text: String, whatsApp: ReminderWhatsAppMessage) =
    TrialEndingMessage("$text Assinar agora: $SUBSCRIBE_URL", text, whatsApp)

/**
 * WhatsApp do [milestone], conforme o desenho aprovado: título em negrito, texto sem URL e um botão web (nunca a URL no texto).
 * Falta 3 (ou 2, na rodada perdida), último dia, 3 e 14 dias depois do fim. O uso vem do [usage] e nada é inventado:
 * "jogos com lista automática" e "presenças" (confirmações por jogo, nunca atletas únicos) do grupo com mais jogos assim.
 * Sem jogo com lista automática o texto ajuda a enviar a primeira lista e, no primeiro aviso, o botão abre os grupos.
 */
internal fun trialWhatsApp(milestone: Int, daysLeft: Int, endsAt: Instant, usage: TrialUsage, zone: ZoneId = TRIAL_ZONE): ReminderWhatsAppMessage {
    val games = usage.automaticGames.coerceAtLeast(0)
    val presences = usage.automaticConfirmations.coerceAtLeast(0)
    val group = whatsAppName(usage.automaticGroup)
    val hour = formatClock(endsAt, zone)
    val seeGroup = group?.let { "*$it*" } ?: "seu grupo"
    fun message(title: String, body: String, label: String, url: String) =
        ReminderWhatsAppMessage("*$title*\n\n$body", ReminderWhatsAppButton(label, url))
    return when {
        milestone > 0 -> {
            val title = if (daysLeft == 1) "⏳ Falta 1 dia de teste" else "⏳ Faltam $daysLeft dias de teste"
            if (games == 0) message(
                title,
                "Que tal deixar o Saqz cuidar da próxima lista?\n\n" +
                    "Abra seu grupo, confira a conexão com o WhatsApp e envie a lista. A turma responde pelos botões.\n\n" +
                    "📅 Seu teste vai até *${formatDay(endsAt, zone)}, ${clockPreposition(endsAt, zone)} $hour*.",
                "Abrir meus grupos", WHATSAPP_GROUPS_URL,
            ) else {
                val stats = buildList {
                    group?.let { add("🏐 *$it*") }
                    add("📋 *${gamesLabel(games)}* com lista automática")
                    if (presences > 0) add("✅ *${presencesLabel(presences)}* ${if (presences == 1) "confirmada" else "confirmadas"}")
                }.joinToString("\n")
                val invite = if (games == 1) "Quer que o Saqz cuide da lista do próximo jogo também? Veja os planos para o seu grupo."
                else "Deixe a próxima lista por conta do Saqz. Escolha um plano para continuar com os envios automáticos no WhatsApp."
                message(
                    title,
                    "$stats\n\n📅 Seu teste termina em *${formatDay(endsAt, zone)}, ${clockPreposition(endsAt, zone)} $hour*.\n\n$invite",
                    "Ver planos", WHATSAPP_PLANS_URL,
                )
            }
        }
        milestone == 0 -> message(
            "⏰ Seu teste termina hoje ${clockPreposition(endsAt, zone)} $hour",
            if (games == 0) "Com o Saqz, você envia a lista no WhatsApp e a turma responde nos botões.\n\n" +
                "Escolha um plano para continuar organizando seus jogos depois do teste."
            else {
                val subject = group?.let { "O *$it*" } ?: "Seu grupo"
                val result = when {
                    presences == 0 -> "já teve *${gamesLabel(games)}* com lista automática"
                    games == 1 -> "já registrou *${presencesLabel(presences)} no primeiro jogo*"
                    else -> "já registrou *${presencesLabel(presences)} em $games jogos*"
                }
                "$subject $result.\n\nSem um plano, os envios automáticos ficam pausados ao fim do teste.\n\n" +
                    "Para continuar, escolha um plano até ${untilArticle(endsAt, zone)} $hour."
            },
            "Escolher plano", WHATSAPP_PLANS_URL,
        )
        milestone == -3 -> message(
            "🏐 Bora marcar o próximo jogo?",
            if (games == 0) "Seu teste terminou. Seus grupos estão pausados, mas os dados continuam salvos.\n\n" +
                "Escolha um plano para organizar os próximos jogos no Saqz."
            else "Seu teste terminou e as listas automáticas do $seeGroup estão pausadas.\n\n" +
                "A turma continua cadastrada. Assine para voltar a enviar as listas no WhatsApp.",
            "Escolher plano", WHATSAPP_PLANS_URL,
        )
        else -> message(
            "🏐 Seu grupo continua salvo",
            if (games == 0) "Quer voltar a organizar seus jogos no Saqz?\n\n" +
                "Escolha um plano para usar os grupos que você já criou."
            else "Vai ter jogo do $seeGroup?\n\nSeu histórico continua no Saqz. Escolha um plano para voltar a mandar as listas " +
                "pelo WhatsApp sem cadastrar a turma de novo.",
            "Ver planos", WHATSAPP_PLANS_URL,
        )
    }
}

private fun gamesLabel(count: Int) = if (count == 1) "1 jogo" else "$count jogos"

private fun presencesLabel(count: Int) = if (count == 1) "1 presença" else "$count presenças"

/** "3 jogos organizados, 12 atletas confirmados e R$ 450,00 no caixa". */
fun trialUsageSummary(usage: TrialUsage): String {
    val games = if (usage.games == 1) "1 jogo organizado" else "${usage.games} jogos organizados"
    val athletes = if (usage.confirmedAthletes == 1) "1 atleta confirmado" else "${usage.confirmedAthletes} atletas confirmados"
    return "$games, $athletes e ${formatBrl(usage.cashCents)} no caixa"
}

/** "12h" ou "12h30", no fuso de São Paulo. */
internal fun formatClock(at: Instant, zone: ZoneId): String {
    val time = at.atZone(zone)
    return if (time.minute == 0) "${time.hour}h" else "%dh%02d".format(time.hour, time.minute)
}

/** "15/10". */
internal fun formatDay(at: Instant, zone: ZoneId): String = at.atZone(zone).let { "%02d/%02d".format(it.dayOfMonth, it.monthValue) }

internal fun formatBrl(cents: Long): String =
    NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(cents / 100.0).replace('\u00a0', ' ')
