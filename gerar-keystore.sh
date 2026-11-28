#!/bin/sh
# Cria a chave de assinatura do MB Animes e prepara o valor do secret KEYSTORE_BASE64.
# Termux: pkg install openjdk-17      Linux/macOS: precisa do JDK (keytool)
# Uso:   sh gerar-keystore.sh
set -e
KS=mbanimes.jks
ALIAS=mbanimes
[ -f "$KS" ] && { echo "Já existe $KS: não vou sobrescrever (apagar a chave impossibilita atualizar o app!)."; exit 1; }
command -v keytool >/dev/null || { echo "Falta o keytool (instala o JDK 17)."; exit 1; }

printf "Escolhe uma senha para a chave (mín. 8 caracteres, sem espaços): "
stty -echo 2>/dev/null || true; read PASS; stty echo 2>/dev/null || true; echo
[ ${#PASS} -ge 8 ] || { echo "Senha curta demais."; exit 1; }
printf "Nome do programador/organização (ex.: MB Animes): "; read ORG
[ -n "$ORG" ] || ORG="MB Animes"

keytool -genkeypair -storetype PKCS12 -keystore "$KS" -alias "$ALIAS" \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass "$PASS" -keypass "$PASS" -dname "CN=$ORG, O=$ORG, C=AO"
base64 -w0 "$KS" > keystore.b64.txt 2>/dev/null || base64 "$KS" | tr -d '\n' > keystore.b64.txt

echo
echo "Pronto. Ficheiros criados: $KS e keystore.b64.txt"
echo
echo "1) GUARDA $KS e a senha em 2 ou 3 sítios (ex.: gestor de senhas + pen). Sem eles NÃO consegues atualizar o app."
echo "2) No GitHub: Settings > Secrets and variables > Actions > New repository secret:"
echo "     KEYSTORE_BASE64   = conteúdo de keystore.b64.txt"
echo "     KEYSTORE_PASSWORD = a senha que escolheste"
echo "     KEY_ALIAS         = $ALIAS"
echo "     KEY_PASSWORD      = a mesma senha"
echo "3) Depois APAGA keystore.b64.txt (o $KS não vai para o GitHub: o .gitignore já o impede)."
echo
keytool -list -v -keystore "$KS" -storepass "$PASS" -alias "$ALIAS" | grep -E "SHA1:|SHA256:|Valid"
