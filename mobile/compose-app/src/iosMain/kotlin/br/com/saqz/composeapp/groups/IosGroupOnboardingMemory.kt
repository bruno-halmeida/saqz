package br.com.saqz.composeapp.groups

import br.com.saqz.groups.port.GroupOnboardingMemoryPort
import platform.Foundation.NSUserDefaults

/** Memória local do onboarding em NSUserDefaults: leitura e escrita síncronas, callback imediato. */
class IosGroupOnboardingMemory(private val defaults: NSUserDefaults) : GroupOnboardingMemoryPort {
    constructor() : this(NSUserDefaults.standardUserDefaults)

    override fun isSheetSeen(sheetId: String, done: (Boolean) -> Unit) {
        done(defaults.boolForKey(sheetKey(sheetId)))
    }

    override fun markSheetSeen(sheetId: String, done: (Boolean) -> Unit) {
        defaults.setBool(true, forKey = sheetKey(sheetId))
        done(true)
    }

    private fun sheetKey(sheetId: String) = "$PREFIX.sheet.$sheetId"

    private companion object {
        const val PREFIX = "saqz.onboarding"
    }
}
