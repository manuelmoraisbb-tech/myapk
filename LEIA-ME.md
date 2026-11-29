# MB Animes — app Android

App nativo (Kotlin) que envolve o site `mb-animes.ct.ws` e acrescenta o que um site não consegue:

- **Gestor de downloads nativo**: fila, pausa/retoma, progresso em notificação, só Wi-Fi, apagar. Suporta mp4 direto (retoma por Range) e HLS/m3u8 (junta os segmentos; também HLS com AES-128).
- **Player offline** (Media3/ExoPlayer) que lembra a posição.
- **Favoritos** e **Continuar a assistir** (separador *Biblioteca*, guardado no aparelho; também funciona no site).
- Barra inferior (Início · Navegar · Biblioteca · Downloads), splash, ecrã inteiro com rotação automática, ecrã de erro offline, links externos abrem no navegador.
- `targetSdk 36` e `versionCode` automático.

## Como o download funciona
O botão "Baixar" do player chama `window.MBApp.download(...)` (só existe dentro do app). O app descarrega o mesmo link que está a tocar, com os cookies do WebView (o InfinityFree bloqueia pedidos sem o cookie anti-bot). Os ficheiros ficam na pasta privada do app (sem pedir permissão de armazenamento; apagam-se ao desinstalar).

## Compilar (versão de teste, sem secrets)
1. Envia o `.zip` do projeto (ou os ficheiros extraídos) para o repositório.
2. Garante que existe `.github/workflows/build.yml`.
3. Actions > *Build debug* > Run workflow.
4. Descarrega o artefacto `app-debug`.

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

## Anúncios (Start.io)
- **Banner** fixo por baixo do conteúdo (some em ecrã inteiro e com o teclado aberto) e **anúncio de ecrã inteiro** ao abrir episódios: os 2 primeiros são livres e depois 1 a cada 3, com pelo menos 5 minutos entre anúncios. Nunca no player offline (downloads).
- **Controlo remoto** (sem nova versão do app), em `app/config.php` do site:
  ```php
  'ads_enabled' => true,        // false = desliga todos os anúncios
  'ads_first_free' => 2,        // episódios sem anúncio no início
  'ads_every' => 3,             // depois, um anúncio a cada N episódios
  'ads_min_gap_sec' => 300,     // mínimo entre anúncios de ecrã inteiro
  ```
- **Nunca cliques nos teus próprios anúncios reais** (a Start.io pode suspender a conta). Para testar usa a build debug.
- **ID:** versão de teste, usa o ID de demonstração da Start.io (definido em `app/build.gradle.kts`).

