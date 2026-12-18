#!/usr/bin/env bash
# Instala o app no emulador, passa pelas telas principais e salva prints.
# Uso: bash scripts/prints.sh caminho/app-debug.apk pasta_dos_prints
APK="$1"
OUT="$2"
PKG=com.syncrodrone.app
DIR="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
n=0

dump() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1
}

# Fecha avisos do próprio Android ("não está respondendo") do emulador lento
fecha_avisos() {
  for k in 1 2 3; do
    dump
    xy=$(python3 "$DIR/ui.py" /tmp/ui.xml "texto=Wait") || return 0
    adb shell input tap $xy
    sleep 1
  done
}

print() {
  fecha_avisos
  n=$((n + 1))
  adb exec-out screencap -p > "$OUT/$(printf %02d $n)_$1.png"
}

tap() {
  local xy=""
  for k in 1 2 3 4 5 6; do
    dump
    xy=$(python3 "$DIR/ui.py" /tmp/ui.xml "$1") && break
    if [ $k -le 2 ]; then
      sleep 2   # a tela pode estar carregando
    else
      # Não está na tela: rola um pouco para baixo e procura de novo
      adb shell input swipe 540 1700 540 1100 400
      sleep 1
    fi
  done
  [ -n "$xy" ] || { echo "nao achei: $1" >&2; return 1; }
  adb shell input tap $xy
}

# Fecha o teclado só se ele estiver aberto (senão o "voltar" sairia da tela)
esconde_teclado() {
  if adb shell dumpsys input_method | grep -q "mInputShown=true"; then
    adb shell input keyevent KEYCODE_BACK
    sleep 1
  fi
}

digita() {
  esconde_teclado
  tap "texto=$1" && sleep 1 && adb shell input text "$2"
}

rola_topo() {
  for k in 1 2 3; do adb shell input swipe 540 900 540 1900 200; done
  sleep 1
}

apaga() {
  for k in $(seq 1 "$1"); do adb shell input keyevent KEYCODE_DEL; done
}

voltar() {
  adb shell input keyevent KEYCODE_BACK
  sleep 1
}

adb shell settings put global hide_error_dialogs 1
adb shell input keyevent KEYCODE_HOME
sleep 20
fecha_avisos

adb install -r "$APK"
adb shell am start -n $PKG/.MainActivity
sleep 0.5
# Tela de abertura (aparece rápido, por isso sem esperar)
n=$((n + 1)); adb exec-out screencap -p > "$OUT/$(printf %02d $n)_abertura.png"
sleep 6
print login

# Senha curta: mostra a mensagem de erro
digita "E-mail" "teste@syncrodrone.com"
digita "Senha" "123"
esconde_teclado
tap "texto=Entrar"
sleep 2
print erro_senha_curta

# Cria a conta de teste
tap "texto=Não tem conta? Criar conta"
sleep 1
print criar_conta
digita "Senha" "456789"   # completa a senha: 123456789
digita "Confirmar senha" "123456789"
esconde_teclado
sleep 1
tap "texto=Criar conta"
sleep 4
print inicio

# Cadastra um técnico (a senha dele é a assinatura das OS)
tap "texto=Configurações"; sleep 2
tap "texto=Técnicos"; sleep 2
digita "Nome do técnico" "Carlos"
digita "Senha de assinatura" "1234"
digita "Repetir senha" "1234"
esconde_teclado
tap "texto=Cadastrar"; sleep 2
rola_topo
print tecnicos
voltar
voltar

# Registra uma ordem de serviço corretiva com duas peças
tap "texto=Registrar ordem de serviço"; sleep 2
print os_vazia
digita "Aeronave" "DJI Agras T40 SN 1581F45"
digita "Cliente" "Fazenda Boa Vista"
esconde_teclado
tap "texto=Corretiva"; sleep 1
digita "Problema / quadro apresentado" "Vibracao forte no braco 2 durante o voo"
digita "Peça 1" "Helice"
esconde_teclado
for k in 1 2 3; do tap "desc=Mais uma unidade da peça 1"; sleep 0.5; done
tap "texto=Adicionar peça"; sleep 1
digita "Peça 2" "Motor M2"
esconde_teclado
tap "texto=Carlos"; sleep 1
print os_preenchida
tap "texto=Assinar e salvar"; sleep 2
digita "Senha do técnico" "0000"
tap "texto=Assinar"; sleep 1
print assinatura_senha_errada
apaga 4
adb shell input text "1234"
tap "texto=Assinar"; sleep 2
print os_salva
tap "texto=Voltar ao início"; sleep 2

tap "texto=Registrar ordem de serviço"; sleep 2
print ordem_de_servico
voltar
tap "texto=Registros"; sleep 2
print registros
voltar
tap "texto=Configurações"; sleep 2
print configuracoes

# Sai e entra de novo com a mesma conta
tap "texto=Sair da conta"; sleep 2
digita "E-mail" "teste@syncrodrone.com"
digita "Senha" "123456789"
esconde_teclado
tap "texto=Entrar"; sleep 3
print entrou_de_novo

# Erros do app (travamentos), para conferir
adb logcat -d -b crash > "$OUT/erros.txt" 2>/dev/null
adb logcat -d AndroidRuntime:E '*:S' >> "$OUT/erros.txt" 2>/dev/null
ls -l "$OUT"
