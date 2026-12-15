package br.com.saqz.webapp.groups

import br.com.saqz.groups.port.GroupOnboardingMemoryPort
import br.com.saqz.webapp.interop.WebStorage

internal class WebGroupOnboardingMemory : GroupOnboardingMemoryPort {
    override fun isSheetSeen(sheetId: String, done: (Boolean) -> Unit) = done(WebStorage.read(sheetKey(sheetId)) != null)

    override fun markSheetSeen(sheetId: String, done: (Boolean) -> Unit) = done(WebStorage.write(sheetKey(sheetId), "1"))

    private fun sheetKey(sheetId: String) = "saqz.groups.sheetSeen.$sheetId"
}
