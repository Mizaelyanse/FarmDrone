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
  for k in $(seq 1 8); do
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

# Reabre o app do zero (a conta continua logada): um passo que falhar não derruba os próximos
reinicia() {
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity > /dev/null
  sleep 7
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
# Permite as notificações (o ADM aceitaria o pedido do app)
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
# Uma foto na galeria do emulador, para o registro da OS (foto é obrigatória)
adb push "$DIR/foto_teste.jpg" /sdcard/Pictures/drone_teste.jpg
adb shell content call --method scan_volume --uri content://media --arg external_primary > /dev/null 2>&1
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/drone_teste.jpg > /dev/null 2>&1

adb shell am start -n $PKG/.MainActivity
sleep 0.5
# Tela de abertura (aparece rápido, por isso sem esperar)
n=$((n + 1)); adb exec-out screencap -p > "$OUT/$(printf %02d $n)_abertura.png"
sleep 8
print login

# ---------- Técnico (Carlos, unidade Ribeirão Preto) ----------
entra "Oficina Demo" "carlos" "carlos123"
print inicio_tecnico

# Registro: a Fazenda Boa Vista volta com o drone que saiu há ~10 dias (dispara os alertas)
tap "texto=Registrar ordem de serviço"; sleep 2
print os_vazia
digita "Cliente" "Fazenda Boa Vista"
digita "Telefone / WhatsApp do cliente" "16991234567"
digita "Aeronave (modelo)" "DJI Agras T40"
digita "Nº de série" "1581F45"
esconde_teclado
tap "texto=Corretiva"; sleep 1
tap "contem=Categoria do problema"; sleep 1
tap "texto=Motor"; sleep 1
digita "Problema / quadro apresentado" "Motor M2 esquentando e perdendo potencia"
digita "Peça 1" "Motor M2"
esconde_teclado
sleep 1
print os_alertas
# Foto da galeria
tap "texto=Da galeria"; sleep 4
print seletor_fotos
# Miniatura da foto (descrição "Photo taken on ..."), depois o botão Adicionar
tap "desc=taken" || tap "desc=tirada" || tap "desc=Foto"
sleep 2
tap "contem=Add" || tap "contem=Adicionar" || tap "texto=Done" || tap "texto=Concluído"
sleep 4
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
print inicio_com_andamento

# OS em andamento: status, transferência de unidade, finalizar, entregar
reinicia
tap "texto=OS em andamento"; sleep 2
print andamento
tap "contem=OS nº 0033"; sleep 2
tap "texto=Mudar status"; sleep 2
tap "texto=Aguardando peça"; sleep 1
digita "O que falta / observação" "Motor M2 encomendado, chega sexta"
esconde_teclado
tap "texto=Salvar"; sleep 2
tap "texto=Transferir de unidade"; sleep 2
digita "Motivo da transferência" "Bancada de motores fica em Uberaba"
esconde_teclado
tap "texto=Transferir"; sleep 2
rola_topo
print transferida
voltar
print andamento_atualizado
tap "contem=OS nº 0033"; sleep 2
tap "texto=Finalizar serviço"; sleep 2
digita "O que foi feito" "Troca do motor M2 e do ESC do braco 2"
digita "Horas" "2"
digita "Minutos" "30"
esconde_teclado
tap "texto=Sim"; sleep 1
digita "Observação do teste de voo" "Voo de 5 min sem aquecimento"
esconde_teclado
tap "texto=Nenhuma peça adicional"; sleep 1
digita "Observação final" "Cliente orientado sobre limpeza do motor"
esconde_teclado
print finalizar
tap "texto=Assinar e finalizar"; sleep 2
digita "Senha de Carlos" "carlos123"
tap "texto=Assinar"; sleep 3
print os_pronta
tap "texto=Entregar ao cliente (assinatura)"; sleep 2
dump
AREA=$(python3 - <<'PY'
import re, xml.etree.ElementTree as ET
for n in ET.parse("/tmp/ui.xml").getroot().iter("node"):
    if "Quadro de assinatura" in n.get("content-desc", ""):
        print(*re.findall(r"\d+", n.get("bounds")))
        break
PY
)
if [ -n "$AREA" ]; then
  set -- $AREA
  x1=$1; y1=$2; x2=$3; y2=$4; w=$((x2 - x1)); h=$((y2 - y1))
  adb shell input swipe $((x1 + w / 10)) $((y1 + h * 7 / 10)) $((x1 + w * 3 / 10)) $((y1 + h * 2 / 10)) 300
  adb shell input swipe $((x1 + w * 3 / 10)) $((y1 + h * 3 / 10)) $((x1 + w * 5 / 10)) $((y1 + h * 7 / 10)) 300
  adb shell input swipe $((x1 + w * 5 / 10)) $((y1 + h * 6 / 10)) $((x1 + w * 9 / 10)) $((y1 + h * 4 / 10)) 300
fi
sleep 1
print entregar_assinatura
tap "texto=Confirmar entrega"; sleep 3
rola_topo
print os_entregue
tap "contem=Histórico desta aeronave"; sleep 2
print historico_aeronave
voltar
voltar

# Registros em pastas: ano -> mês -> OS
reinicia
tap "texto=Registros"; sleep 2
print registros_anos
ANO=$(date +%Y)
tap "texto=$ANO"; sleep 2
print registros_meses
dump
MES=$(python3 - <<'PY'
import xml.etree.ElementTree as ET
meses = ["Janeiro","Fevereiro","Março","Abril","Maio","Junho","Julho","Agosto","Setembro","Outubro","Novembro","Dezembro"]
achados = [n.get("text") for n in ET.parse("/tmp/ui.xml").getroot().iter("node") if n.get("text") in meses]
print(achados[0] if achados else "")
PY
)
[ -n "$MES" ] && tap "texto=$MES"; sleep 2
print registros_mes
# Técnico edita a entrada: assina de novo e fica pendente
tap "texto=OS nº 0033"; sleep 2
for k in 1 2 3 4 5 6 7 8 9 10; do adb shell input swipe 540 1800 540 300 200; done
sleep 1
tap "texto=Editar dados de entrada"; sleep 2
digita "Problema / quadro apresentado" " ao decolar"
esconde_teclado
tap "texto=Assinar e enviar para aprovação"; sleep 2
digita "Senha de Carlos" "carlos123"
tap "texto=Assinar"; sleep 3
rola_topo
print os_pendente_tecnico
voltar
voltar
voltar

# Busca (lupa) direto, sem abrir pastas, e PDF de uma OS completa
reinicia
tap "texto=Registros"; sleep 2
digita "Buscar cliente, aeronave, série ou nº" "santa luzia"
esconde_teclado
sleep 1
print busca_cliente
tap "contem=Sítio Santa Luzia — DJI Agras T30"; sleep 2
print os_completa
for k in 1 2 3 4 5 6 7 8; do adb shell input swipe 540 1800 540 400 200; done
sleep 1
tap "texto=Baixar PDF"; sleep 4
print salvar_pdf
tap "texto=SAVE" || tap "texto=Save" || tap "texto=SALVAR" || tap "texto=Salvar"
sleep 4
adb shell ls /sdcard/Download/ 2>&1
for f in $(adb shell ls /sdcard/Download/ | tr -d '\r' | grep '^OS-.*\.pdf$'); do adb pull "/sdcard/Download/$f" "$OUT/$f"; done
voltar
voltar
tap "texto=Configurações"; sleep 2
tap "texto=Sair da conta"; sleep 2

# ---------- Administrador ----------
reinicia
dump
python3 "$DIR/ui.py" /tmp/ui.xml "texto=Entrar" > /dev/null || sai
entra "oficina demo" "admin" "admin123"
sleep 3
print inicio_adm
adb shell cmd statusbar expand-notifications
sleep 3
n=$((n + 1)); adb exec-out screencap -p > "$OUT/$(printf %02d $n)_notificacoes_adm.png"
adb shell cmd statusbar collapse
sleep 2
tap "contem=avisos novos"; sleep 2
print avisos_adm
tap "texto=Edição aguardando confirmação"; sleep 3
print edicao_pendente_adm
tap "texto=Confirmar edição"; sleep 2
rola_topo
print edicao_confirmada
voltar
voltar

# Gráficos (só o ADM vê)
reinicia
tap "texto=Gráficos"; sleep 3
print graficos_1
for k in 1 2 3 4 5 6; do
  adb shell input swipe 540 1700 540 500 400; sleep 1
  print graficos_$((k + 1))
done
voltar

# Andamento por unidade
reinicia
tap "texto=OS em andamento"; sleep 2
tap "texto=Uberaba"; sleep 1
print andamento_uberaba
voltar

# Técnicos e unidades
reinicia
tap "texto=Configurações"; sleep 2
print configuracoes_adm
tap "texto=Técnicos e unidades"; sleep 2
print equipe_unidades
digita "Nova unidade" "Rio Verde GO"
esconde_teclado
tap "texto=Criar"; sleep 2
digita "Nome completo" "Ana Lima"
digita "Usuário de login" "ana"
digita "Senha" "ana12345"
esconde_teclado
tap "contem=Unidade: "; sleep 1
tap "texto=Rio Verde GO"; sleep 1
tap "texto=Cadastrar"; sleep 3
print tecnico_com_unidade
voltar
voltar
tap "texto=Configurações"; sleep 2
tap "texto=Sair da conta"; sleep 2

# ---------- Outra empresa: não vê nada da Oficina Demo ----------
reinicia
dump
python3 "$DIR/ui.py" /tmp/ui.xml "texto=Entrar" > /dev/null || sai
entra "Outra Oficina" "admin" "outra123"
tap "texto=Registros"; sleep 2
print registros_outra_empresa

# Erros do app (travamentos), para conferir
adb logcat -d -b crash > "$OUT/erros.txt" 2>/dev/null
adb logcat -d AndroidRuntime:E '*:S' >> "$OUT/erros.txt" 2>/dev/null
ls -l "$OUT"
