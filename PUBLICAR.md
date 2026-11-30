# Versão de TESTE (sem secrets nem variables)
1. Põe o teu ID do Start.io em `gradle.properties`: `startappAppId=O_TEU_ID` (não é segredo: vai dentro do APK).
2. Envia tudo para o GitHub (inclui `teste-assinatura.keystore`, de propósito).
3. **Actions → "Build de teste (sem secrets)" → Run workflow.** No fim, descarrega o APK em *Artifacts*.

O APK de teste é assinado com uma chave de teste que está no repositório (qualquer pessoa a tem), mostra anúncios de **teste** e instala ao lado do app real (`com.mbanimes.app.teste`). **Nunca o publiques**: para a versão final segue as instruções abaixo.

---

# Publicar o MB Animes (APK/AAB assinados)

## Uma vez só
1. **Cria a chave de assinatura** (Termux: `pkg install openjdk-17`):
   ```
   sh gerar-keystore.sh
   ```
   Guarda `mbanimes.jks` e a senha em 2–3 sítios. **Se os perderes, nunca mais consegues atualizar o app** (nem na Play Store, nem por APK).
2. **GitHub → Settings → Secrets and variables → Actions → New repository secret** (4 secrets):
   `KEYSTORE_BASE64` (conteúdo de `keystore.b64.txt`), `KEYSTORE_PASSWORD`, `KEY_ALIAS` (`mbanimes`), `KEY_PASSWORD`.
   Depois apaga o `keystore.b64.txt`.
3. **Anúncios (Start.io):** o ID vem de `gradle.properties` (`startappAppId=...`) ou, se preferires, da variável `STARTAPP_APP_ID` do GitHub.
   O workflow recusa publicar com o ID de demonstração, para nunca sair um app com anúncios de teste. Versão sem anúncios: variável `ADS_ENABLED` = `false`.
4. Confirma `SITE_URL` em `app/build.gradle.kts` e `android:host` em `AndroidManifest.xml` (têm de ser o domínio atual do site).

## A cada versão
1. Sobe `versionName` em `app/build.gradle.kts` (ex.: `1.3.1`).
2. `git commit -am "v1.3.1" && git tag v1.3.1 && git push && git push origin v1.3.1`
   (a tag tem de ser igual ao `versionName`, senão o workflow avisa).
3. Em ~5–8 min: **Releases** do repositório tem o `MB-Animes-v1.3.1-N.apk` + `SHA256SUMS.txt` (liga o botão de download do site a este APK). O **AAB** (Play Store) e o `mapping.txt` ficam em *Actions → a execução → Artifacts*.

O workflow verifica sozinho que o APK/AAB foram assinados com a TUA chave (compara o certificado) e falha se algo estiver errado.

## Atualizações automáticas dentro do app
No `app/config.php` do site: `'app_latest_version' => N` (N = o `versionCode` desse build, aparece no resumo da execução) e `'app_update_url' => 'https://github.com/UTILIZADOR/REPO/releases/latest'`. Quem tiver uma versão mais antiga vê "Nova versão disponível". Com `'app_min_version'` forças a atualização.

## Play Store (opcional)
Cria a app na Play Console, ativa **Play App Signing** (recomendado: a tua chave passa a ser só de "upload") e cria uma conta de serviço com acesso à API. Põe o JSON em `PLAY_SERVICE_ACCOUNT_JSON` e corre o workflow com **enviar_play** ligado: o AAB sobe para a faixa interna como rascunho. O primeiro envio tem de ser manual na consola. Atenção: a Play exige direitos sobre o conteúdo mostrado.
