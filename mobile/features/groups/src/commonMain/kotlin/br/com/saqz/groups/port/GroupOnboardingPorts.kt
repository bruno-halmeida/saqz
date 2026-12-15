package br.com.saqz.groups.port

/** Lembra neste aparelho quais ofertas e explicações a pessoa já viu. */
interface GroupOnboardingMemoryPort {
    fun isSheetSeen(sheetId: String, done: (Boolean) -> Unit)

    fun markSheetSeen(sheetId: String, done: (Boolean) -> Unit)
}
