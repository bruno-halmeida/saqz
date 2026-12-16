// O Gradle gera webpack.config.js em build/wasm/packages/saqz-web.
// Aplicar antes da minificação, somente aos dois módulos que fazem a ponte com Wasm.
config.module.rules.push({
  test: /[\\/](skiko|saqz-web\.import-object)\.mjs$/,
  loader: require("path").resolve(__dirname, "../../../../web-app/webpack/webkit-rendering.cjs"),
});
