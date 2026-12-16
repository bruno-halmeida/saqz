"use strict";

// WebKit 27.2 (inclusive Chrome no iPhone) pode limpar o quadro sem desenhá-lo
// se requestAnimationFrame recebe diretamente a função exportada pelo Kotlin.
// Uma função JS intermediária preserva o instante e o identificador de cancelamento.
// https://youtrack.jetbrains.com/issue/CMP-11174
function wrapFrame(source) {
  const binding = "_this.requestAnimationFrame(p0)";
  if (!source.includes(binding)) throw new Error("Revisar a integração de requestAnimationFrame com Kotlin/Wasm");
  return source.replace(binding, "_this.requestAnimationFrame(timestamp => { p0(timestamp); })");
}

// JavaScriptCore também pode zerar argumentos de ponto flutuante nas chamadas
// otimizadas entre os dois módulos Wasm. Manter o bloco finally, mesmo vazio,
// e evitar a substituição do intermediário pela função nativa após a 1ª chamada.
// https://youtrack.jetbrains.com/issue/SKIKO-1230
function wrapSkiko(source) {
  const forwarder = /^export let (\w+) = \(\.\.\.a\) => \(\1 = loadedWasm\._\["\1"\]\)\(\.\.\.a\)/gm;
  const result = source.replace(forwarder, (_, name) =>
    `export const ${name} = (...args) => { try { return loadedWasm._["${name}"](...args); } finally {} }`);
  if (source === result || /^export let .* = loadedWasm\._\[/m.test(result)) {
    throw new Error("Revisar a integração do Skiko com WebKit após a atualização do runtime");
  }
  return result;
}

module.exports = function webkitRendering(source) {
  return this.resourcePath.endsWith("skiko.mjs") ? wrapSkiko(source) : wrapFrame(source);
};
