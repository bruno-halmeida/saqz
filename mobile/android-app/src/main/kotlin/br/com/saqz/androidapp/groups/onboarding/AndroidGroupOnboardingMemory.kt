package br.com.saqz.androidapp.groups.onboarding

import android.content.Context
import android.content.SharedPreferences
import br.com.saqz.groups.port.GroupOnboardingMemoryPort

/** Memória local do onboarding em SharedPreferences: leitura e escrita síncronas, callback imediato. */
class AndroidGroupOnboardingMemory(context: Context) : GroupOnboardingMemoryPort {
    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun isSheetSeen(sheetId: String, done: (Boolean) -> Unit) {
        done(preferences.getBoolean(sheetKey(sheetId), false))
    }

    override fun markSheetSeen(sheetId: String, done: (Boolean) -> Unit) {
        preferences.edit().putBoolean(sheetKey(sheetId), true).apply()
        done(true)
    }

    private fun sheetKey(sheetId: String) = "sheet:$sheetId"

    private companion object {
        const val FILE = "saqz-onboarding"
    }
}
