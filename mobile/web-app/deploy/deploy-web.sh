#!/usr/bin/env bash
# Publica o web app em https://saqz.app/gestao/: build de produção local, config de produção,
# envio por tar/ssh para o saqz-server e (re)criação do container. Rodar da raiz do repositório.
#   mobile/web-app/deploy/deploy-web.sh            # build + publica
#   mobile/web-app/deploy/deploy-web.sh --no-build # publica o último build
# Para tirar do ar: ssh saqz-server 'cd /root/applications/saqz-web && docker compose down'.
set -euo pipefail
repo="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../../.." && pwd)"
deploy_dir="$repo/mobile/web-app/deploy"
dist="$repo/mobile/web-app/build/dist/wasmJs/productionExecutable"
remote=saqz-server
remote_dir=/root/applications/saqz-web

if [[ "${1:-}" != "--no-build" ]]; then
  export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.7+6/Contents/Home}"
  (cd "$repo/mobile" && ./gradlew :web-app:wasmJsBrowserDistribution --console=plain)
fi
[[ -f "$dist/index.html" && -f "$dist/saqz-web.js" ]] || { echo "Build de produção não encontrado em $dist" >&2; exit 1; }

stage="$(mktemp -d)"
trap 'rm -rf -- "$stage"' EXIT
cp -R "$dist" "$stage/dist"
cp "$deploy_dir/saqz-config.prod.js" "$stage/dist/saqz-config.js"
cp "$deploy_dir/nginx.conf" "$deploy_dir/compose.yaml" "$stage/"

# A versão do app vai no saqz-config.js: o web app a manda em X-Saqz-App-Version, e o backend a põe em cada linha de
# log. É a versão que ci/version.sh lê do commit publicado (a mesma do Android e do iOS). Se não der para ler, o config
# fica com "web" e o web app se identifica só pela plataforma.
app_version="$(bash "$repo/mobile/ci/version.sh" show 2>/dev/null | sed -n 's/^version=\([0-9][0-9.]*\) .*/\1/p')" || app_version=""
if [[ "$app_version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  sed -i '' "s#appVersion: \"web\"#appVersion: \"$app_version\"#" "$stage/dist/saqz-config.js"
  grep -q "appVersion: \"$app_version\"" "$stage/dist/saqz-config.js" || { echo "saqz-config.js sem a versão do app" >&2; exit 1; }
else
  echo "Aviso: não consegui ler a versão do app em mobile/ci/version.sh; o web app vai sem versão." >&2
fi

# O Cloudflare guarda .js por 4 h no navegador, mesmo com no-cache na origem; o index.html ele não guarda.
# Uma versão na URL dos scripts faz cada publicação chegar na hora (o webpack ignora a query ao achar o .wasm).
# Mesmo uma troca de texto de tamanho igual pode mudar só o .cvr, sem mudar o Wasm.
version="$(
  cd "$stage/dist"
  {
    shasum saqz-web.js saqz-config.js saqz-bridge.js saqz-loader.js saqz-sw.js
    find composeResources -name '*.cvr' -type f -exec shasum {} + | LC_ALL=C sort
  } | shasum | cut -c1-10
)"
for script in saqz-web.js saqz-config.js saqz-bridge.js saqz-loader.js saqz-sw.js; do
  sed -i '' "s#\"$script\"#\"$script?v=$version\"#g" "$stage/dist/index.html"
done
grep -q "saqz-web.js?v=$version" "$stage/dist/index.html" || { echo "index.html sem a versão dos scripts" >&2; exit 1; }

# O servidor não tem rsync: vai um tar pelo ssh. O build novo é extraído ao lado (incoming) e trocado
# de uma vez; o container é recriado e passa a montar a pasta nova. O build anterior fica em dist.old
# até a próxima publicação, para voltar rápido se precisar.
COPYFILE_DISABLE=1 tar --no-mac-metadata -C "$stage" -czf - dist nginx.conf compose.yaml | ssh "$remote" "set -e
  mkdir -p $remote_dir && cd $remote_dir
  rm -rf incoming && mkdir incoming && tar -xzf - -C incoming
  rm -rf dist.old
  if [ -d dist ]; then mv dist dist.old; fi
  mv incoming/dist dist && mv incoming/nginx.conf incoming/compose.yaml . && rmdir incoming
  # Quem está com o app aberto ainda pede o .wasm da versão anterior: ele continua servido por mais uma publicação.
  if [ -f dist.old/saqz-web.js ]; then
    for wasm in \$(grep -o '[0-9a-f]\{20\}\.wasm' dist.old/saqz-web.js | sort -u); do
      [ -f dist/\$wasm ] || cp dist.old/\$wasm dist/
    done
  fi
  docker compose up -d --force-recreate
  docker compose ps"
echo "Publicado: https://saqz.app/gestao/"
