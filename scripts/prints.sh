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
  tap "texto=$1" && sleep 1 && adb shell input text "${2// /%s}"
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

entra() {
  digita "Empresa" "$1"
  digita "Usuário" "$2"
  digita "Senha" "$3"
  esconde_teclado
  tap "texto=Entrar"
  sleep 4
}

sai() {
  tap "texto=Configurações"; sleep 2
  tap "texto=Sair da conta"; sleep 2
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

# Senha errada
entra "Oficina Demo" "carlos" "errada"
print login_senha_errada
adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity
sleep 5

# ---------- Técnico (Carlos) ----------
entra "Oficina Demo" "carlos" "carlos123"
print inicio_tecnico

tap "texto=Registrar ordem de serviço"; sleep 2
print os_vazia
digita "Aeronave" "DJI Agras T40 SN 1581F45"
digita "Cliente" "Fazenda Boa Vista"
esconde_teclado
tap "texto=Corretiva"; sleep 1
digita "Problema / quadro apresentado" "Vibracao forte no braco 2 durante o voo"
digita "Peça 1" "Helice 54 pol"
esconde_teclado
for k in 1 2 3; do tap "desc=Mais uma unidade da peça 1"; sleep 0.5; done
tap "texto=Adicionar peça"; sleep 1
digita "Peça 2" "Motor M2"
esconde_teclado
print os_preenchida
tap "texto=Assinar e salvar"; sleep 2
digita "Senha de Carlos" "000000"
tap "texto=Assinar"; sleep 2
print assinatura_senha_errada
apaga 6
adb shell input text "carlos123"
tap "texto=Assinar"; sleep 3
print os_salva
tap "texto=Voltar ao início"; sleep 2

tap "texto=Registros"; sleep 2
print registros_por_mes

# Técnico edita a OS: assina de novo e fica pendente
tap "texto=Fazenda Boa Vista — DJI Agras T40 SN 1581F45"; sleep 2
print os_detalhe_tecnico
tap "texto=Editar OS"; sleep 2
print os_editar
tap "desc=Mais uma unidade da peça 1"; sleep 1
tap "texto=Assinar e enviar para aprovação"; sleep 2
digita "Senha de Carlos" "carlos123"
tap "texto=Assinar"; sleep 3
rola_topo
print os_pendente_tecnico
voltar

# Busca por cliente
digita "Buscar cliente, aeronave ou nº" "boa vista"
esconde_teclado
sleep 1
print busca_cliente

# OS com fotos e o PDF dela
apaga 12
adb shell input text "rio%sverde"
esconde_teclado
tap "texto=Agropecuária Rio Verde — XAG P100 SN 7781"; sleep 2
adb shell input swipe 540 1700 540 700 300; sleep 1
print os_com_fotos_e_pdf
tap "texto=Baixar PDF"; sleep 4
print salvar_pdf
tap "texto=SAVE" || tap "texto=Save" || tap "texto=SALVAR" || tap "texto=Salvar"
sleep 4
adb shell ls -l /sdcard/Download/ 2>&1
adb pull /sdcard/Download/OS-0002.pdf "$OUT/OS-0002.pdf" || echo "PDF nao encontrado" >&2
print pdf_salvo
voltar
voltar
tap "texto=Configurações"; sleep 2
print configuracoes_tecnico
tap "texto=Sair da conta"; sleep 2

# ---------- Administrador ----------
entra "oficina demo" "admin" "admin123"
print inicio_adm_pendente
tap "texto=1 edição de OS aguardando sua confirmação"; sleep 2
print registros_adm_pendentes
tap "texto=OS nº 0005 · Fazenda Boa Vista — editada por Carlos Souza"; sleep 2
print edicao_pendente_adm
tap "texto=Confirmar edição"; sleep 2
rola_topo
print edicao_confirmada
voltar
voltar
tap "texto=Configurações"; sleep 2
print configuracoes_adm
tap "texto=Técnicos"; sleep 2
digita "Nome completo" "Ana Lima"
digita "Usuário de login" "ana"
digita "Senha" "ana12345"
esconde_teclado
tap "texto=Cadastrar"; sleep 3
rola_topo
print tecnicos_adm
tap "texto=Carlos Souza"; sleep 2
print alterar_tecnico
tap "texto=Cancelar"; sleep 1
voltar
voltar
sai

# ---------- Outra empresa: não vê nada da Oficina Demo ----------
entra "Outra Oficina" "admin" "outra123"
tap "texto=Registros"; sleep 2
print registros_outra_empresa

# Erros do app (travamentos), para conferir
adb logcat -d -b crash > "$OUT/erros.txt" 2>/dev/null
adb logcat -d AndroidRuntime:E '*:S' >> "$OUT/erros.txt" 2>/dev/null
ls -l "$OUT"
