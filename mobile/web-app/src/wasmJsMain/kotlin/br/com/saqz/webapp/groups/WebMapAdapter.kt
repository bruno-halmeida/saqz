package br.com.saqz.webapp.groups

import br.com.saqz.groups.domain.map.GroupMapCallback
import br.com.saqz.groups.domain.map.GroupMapPort


/** Abre o endereço do jogo numa aba nova; no celular o sistema oferece o app de mapas. */
internal class WebMapAdapter : GroupMapPort {
    override fun open(url: String, done: GroupMapCallback) {
        val opened = runCatching { openMap(url) }.getOrDefault(false)
        done.complete(opened)
    }
}

// window.open com noopener devolve null também quando a abertura funcionou.
@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
@JsFun("""url => {
  const target = new URL(url);
  if (target.protocol !== 'https:') return false;
  const tab = window.open('about:blank', '_blank');
  if (!tab) return false;
  tab.opener = null;
  tab.location.replace(target.href);
  return true;
}""")
private external fun openMap(url: String): Boolean
