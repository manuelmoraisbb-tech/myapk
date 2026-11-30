# MB Animes — app Android

App nativo (Kotlin) que envolve o site `mb-animes.ct.ws` e acrescenta o que um site não consegue:

- **Gestor de downloads nativo**: fila, pausa/retoma, progresso em notificação, só Wi-Fi, apagar. Suporta mp4 direto (retoma por Range) e HLS/m3u8 (junta os segmentos; também HLS com AES-128).
- **Player offline** (Media3/ExoPlayer) que lembra a posição.
- **Favoritos** e **Continuar a assistir** (separador *Biblioteca*, guardado no aparelho; também funciona no site).
- Barra inferior (Início · Navegar · Biblioteca · Downloads), splash, ecrã inteiro com rotação automática, ecrã de erro offline, links externos abrem no navegador.
- Preparado para a Play Store: `targetSdk 36`, R8 + shrink de recursos, `versionCode` automático, workflow de release que gera **AAB + APK assinados**.

## Como o download funciona
O botão "Baixar" do player chama `window.MBApp.download(...)` (só existe dentro do app). O app descarrega o mesmo link que está a tocar, com os cookies do WebView (o InfinityFree bloqueia pedidos sem o cookie anti-bot). Os ficheiros ficam na pasta privada do app (sem pedir permissão de armazenamento; apagam-se ao desinstalar).

## Compilar
- **Debug**: faz push para `main` → Actions > *Build APK (debug)* → artefacto `app-debug`.
- **Release**: ver abaixo.

## Assinar e gerar o release
1. Cria a chave (uma vez; **guarda o ficheiro e as senhas em vários sítios — se perderes, não consegues atualizar o app**):
   ```
   keytool -genkeypair -v -keystore mbanimes.jks -alias mbanimes -keyalg RSA -keysize 2048 -validity 10000
   ```
   (Termux: `pkg install openjdk-17`)
2. No GitHub: Settings > Secrets and variables > Actions > New secret:
   - `KEYSTORE_BASE64` = saída de `base64 -w0 mbanimes.jks`
   - `KEYSTORE_PASSWORD`, `KEY_ALIAS` (ex.: `mbanimes`), `KEY_PASSWORD`
3. Actions > *Release (AAB + APK assinados)* > Run workflow. Sai `app-release.aab` (Play Store) e `app-release.apk` (para o teu site). O `versionCode` sobe sozinho a cada execução.

## Antes de publicar — checklist
- [ ] Sobe os ficheiros PHP novos/alterados para o site (zip `mb-animes-php`) e adiciona em `app/config.php`: `'contact_email' => 'o-teu@email.com'` (usado nas páginas `/privacidade` e `/termos`).
- [ ] Mudaste de domínio? Altera `SITE_URL` em `app/build.gradle.kts` **e** `android:host` no `AndroidManifest.xml`.
- [ ] `applicationId` (`com.mbanimes.app`) é definitivo depois da primeira publicação.
- [ ] Rever a Política de Privacidade (`/privacidade`) — é um modelo, não aconselhamento jurídico.
- [ ] Play Console: ícone 512×512, imagem de destaque 1024×500, ≥2 capturas de ecrã, classificação etária, formulário *Data safety*, URL da política de privacidade.
- [ ] Testar num telemóvel real: download mp4, download HLS, pausa/retoma, ver offline, rodar o ecrã, modo avião.

## Aviso importante sobre a Google Play
O Google Play exige que tenhas direitos sobre o conteúdo que o app mostra. Se os episódios vêm de servidores de terceiros sem licença, a revisão pode rejeitar o app ou suspender a conta de programador. Alternativas: distribuir o APK pelo teu site/Facebook, ou publicar na Play Store só com conteúdo licenciado/próprio.

## Estrutura
```
app/src/main/java/com/mbanimes/app/
  MainActivity.kt      WebView, abas, painel de downloads, ecrã inteiro
  WebBridge.kt         ponte window.MBApp ↔ downloads
  PlayerActivity.kt    player offline
  download/            Engine (mp4/HLS), fila, serviço, lista persistente, adapter
```

## Camada de API (novo)
- `Api.kt`: cliente de `/api/v1` (login, tokens, chamadas JSON). `Session` guarda o token.
- `ChallengeInterceptor.kt`: resolve o desafio JavaScript do InfinityFree (cookie `__test`) dentro do OkHttp. **É a parte frágil**: se o InfinityFree mudar o desafio, a API deixa de responder ao app.
- Na versão debug, ao abrir o app aparece um aviso "API OK" ou o erro — usa-o para confirmar que tudo liga.

## URLs sem rewrite
O site usa `index.php?r=/rota`. Em `app/build.gradle.kts`, `PRETTY_URLS = false` (padrão). Se um dia ativares URLs bonitos no site, muda para `true`.

## Interface v1.1 (visual de app)
- Barra superior nativa (logo/título, voltar, pesquisar, menu ⋮), barra de progresso fina e esqueleto animado em vez do spinner do site.
- Ecrã de erro/offline nativo, Downloads redesenhado, player com toque duplo (±10 s).
- `app/src/main/assets/app-mode.js`: esconde cabeçalho/rodapé web e tira o "feeling" de site. Ajusta `HIDE_SELECTORS` com as classes reais do teu site, ou põe `HIDE_CHROME = false` para desligar.
- `Site.normalize()` corrige links "bonitos" (`/assistir/slug/1/2`) para `index.php?r=...` — resolve o "Continuar a ver" que abria a página inicial.

## Downloads na pasta pública (v1.2)
Ao terminar, o vídeo é copiado para **Downloads/MB Animes** (aparece na app Ficheiros/Galeria) e a cópia privada é apagada. Android 10+: via MediaStore, sem permissões. Android 7–9: pede permissão de armazenamento (se negada, o vídeo fica na pasta privada). Apagar na app também apaga o ficheiro em Downloads.

## v1.3 — compatível com o site v2 (séries, temporadas e áudio)
**O que mudou**
- **Downloads com áudio:** o mesmo episódio em *Legendado* e *Dublado* são downloads diferentes (antes colidiam e o app dizia "já está nos teus downloads"). O dublado leva "· Dublado" no nome e na lista. Os downloads antigos continuam válidos.
- **Manutenção e atualizações:** o app lê o `/api/v1/config` do site (que já existia e o app ignorava). Em `app/config.php` do site:
  ```php
  'maintenance' => false,                      // true = o app mostra "em manutenção" (continua a deixar abrir os downloads)
  'maintenance_message' => 'Voltamos já.',
  'app_min_version' => 1,                      // versionCode mínimo; abaixo disto o app obriga a atualizar
  'app_latest_version' => 1,                   // versionCode mais recente; abaixo disto aparece "Nova versão disponível"
  'app_update_url' => 'https://.../mb-animes.apk',
  ```
  O `versionCode` de cada build é o nº da execução no GitHub Actions.
- **Downloads mais robustos:** repetem sozinhos (até 3 tentativas) em falhas de rede passageiras; o que já foi descarregado não se perde.
- Requer o site **v2** (`mb-animes-php-33` ou mais recente): o botão Baixar passa a enviar o áudio ao app.

**Compatibilidade site ↔ app**
| Ponto | Estado |
|---|---|
| Rotas `/catalogo`, `/biblioteca`, `/assistir`, `index.php?r=` e parâmetros `?t=` / `?a=` | ✔ iguais (o `Site.normalize` mantém a query) |
| Deteção do app pelo User-Agent `MBAnimesApp` (site esconde cabeçalho/rodapé) | ✔ |
| Ponte `window.MBApp.download` (slug, temporada, episódio, título, capa, link) | ✔ + `audio` (novo) |
| Vídeos com Referer (`cdn-sv01.maximaimg.online`) | ✔ o app descarrega o mesmo link que o player usa, que passa pelo proxy do site |
| "Continuar a ver" / favoritos de antes (slugs antigos) | ✔ o site redireciona; o link guardado já inclui o `?a=` |
| `SITE_URL` e `android:host` do manifesto | ⚠ têm de coincidir com o domínio **atual** do site (agora: `mb-animes.ct.ws`) |

## Publicar (assinado)
Passo a passo em **`PUBLICAR.md`**: `sh gerar-keystore.sh` cria a chave, 4 secrets no GitHub e `git tag vX.Y.Z && git push origin vX.Y.Z` gera o APK/AAB assinados, verificados e publicados em *Releases*.

## Anúncios (Start.io)
- **Banner** fixo por baixo do conteúdo (some em ecrã inteiro e com o teclado aberto).
- **Vídeo premiado a cada 3 episódios:** cada episódio visto **ou** baixado gasta 1 crédito (o mesmo episódio visto e baixado conta uma vez). Começas com 3. Quando acabam, ao abrir/baixar o seguinte o app pergunta se queres ver um vídeo curto para ganhar mais 3. Se escolher "Agora não", não abre/baixa esse episódio. **Se o vídeo não carregar, o utilizador não fica bloqueado.** Os créditos ficam guardados no aparelho. O player offline (downloads) nunca mostra anúncios.
- **ID:** `startappAppId=210955485` em `gradle.properties` (não é segredo). Também aceita a variável `STARTAPP_APP_ID` do GitHub ou `keystore.properties` em local.
- **Controlo remoto** (sem nova versão), em `app/config.php` do site: `'ads_enabled' => true`, `'ads_rewarded' => true`, `'ads_episodes_per_reward' => 3`.
- Builds debug e de teste usam anúncios de **teste**. **Nunca cliques nos teus próprios anúncios reais** (a Start.io pode suspender a conta).

## Build de teste (sem secrets)
Workflow **Build de teste (sem secrets)**: APK com R8 ligado, assinado com `teste-assinatura.keystore` (chave pública, só para testes), anúncios de teste e pacote `com.mbanimes.app.teste` (instala ao lado do app real). Não precisa de secrets nem de variables. Ver `PUBLICAR.md`.
