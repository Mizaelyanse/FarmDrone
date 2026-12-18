#!/usr/bin/env bash
# Prints do sistema de plugins: pedido do ADM, aprovação da SYNCRO, estoque e OS com peça do estoque.
# Uso: bash scripts/prints_plugins.sh caminho/app-debug.apk pasta_dos_prints
APK="$1"
OUT="$2"
PKG=com.syncrodrone.app
DIR="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
n=0
. "$DIR/comum.sh"

sai_se_logado() {
  dump
  python3 "$DIR/ui.py" /tmp/ui.xml "texto=Entrar" > /dev/null || sai
}

adb shell settings put global hide_error_dialogs 1
adb shell input keyevent KEYCODE_HOME
sleep 20
fecha_avisos
adb install -r "$APK"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb push "$DIR/foto_teste.jpg" /sdcard/Pictures/drone_teste.jpg
adb shell content call --method scan_volume --uri content://media --arg external_primary > /dev/null 2>&1
adb shell am start -n $PKG/.MainActivity
sleep 10

# 1. ADM pede o plugin Estoque
entra "Oficina Demo" "admin" "admin123"
tap "texto=Plugins"; sleep 2
print plugins_disponiveis
tap "texto=Tenho interesse"; sleep 2
print plugin_pedido_enviado

# 2. Suporte SYNCRO aprova
reinicia
sai_se_logado
entra "SYNCRONAG" "suporte" "syncro123"
print suporte_pedidos
tap "texto=Aprovar"; sleep 2
print suporte_aprovado
tap "texto=Sair da conta"; sleep 2

# 3. ADM abastece o estoque da unidade Ribeirão Preto
entra "Oficina Demo" "admin" "admin123"
sleep 2
print inicio_com_estoque
tap "texto=Estoque"; sleep 2
print estoque_vazio
digita "Nome da peça" "Motor M2"
digita "Quantidade" "4"
digita "Estoque mínimo" "2"
digita "Custo (R$)" "350"
digita "Preço de venda (R$)" "520"
esconde_teclado
tap "texto=Cadastrar peça"; sleep 2
digita "Nome da peça" "Helice 54 pol"
digita "Quantidade" "8"
digita "Estoque mínimo" "4"
digita "Custo (R$)" "80"
digita "Preço de venda (R$)" "140"
esconde_teclado
tap "texto=Cadastrar peça"; sleep 2
rola_topo
print estoque_abastecido
voltar
# Valor da hora da unidade Ribeirão Preto
tap "texto=Financeiro"; sleep 2
for k in 1 2 3 4 5 6; do adb shell input swipe 540 1800 540 400 200; done
tap "texto=definir"; sleep 1
digita "R\$ por hora" "150"
tap "texto=Salvar"; sleep 2
print financeiro_valor_hora
reinicia
sai_se_logado

# 4. Técnico registra OS escolhendo a peça do estoque (lupa)
entra "Oficina Demo" "carlos" "carlos123"
tap "texto=Registrar ordem de serviço"; sleep 2
digita "Cliente" "Fazenda Esperança"
digita "Telefone / WhatsApp do cliente" "16998887766"
digita "Aeronave (modelo)" "DJI Agras T40"
digita "Nº de série" "1600Z99"
esconde_teclado
tap "texto=Corretiva"; sleep 1
tap "contem=Categoria do problema"; sleep 1
tap "texto=Motor"; sleep 1
digita "Problema / quadro apresentado" "Motor travando"
digita "Peça 1" "Motor"
sleep 2
print peca_busca_estoque
apaga 5
adb shell input text "Motor%sM2"
sleep 1
esconde_teclado
tap "desc=Mais uma unidade da peça 1"; sleep 1
print peca_do_estoque
tap "texto=Da galeria"; sleep 4
tap "desc=taken" || tap "desc=tirada" || tap "desc=Foto"
sleep 2
tap "contem=Add" || tap "contem=Adicionar" || tap "texto=Done" || tap "texto=Concluído"
sleep 4
tap "texto=Assinar e salvar"; sleep 2
digita "Senha de Carlos" "carlos123"
tap "texto=Assinar"; sleep 3
print os_salva_com_estoque
tap "texto=Voltar ao início"; sleep 2
tap "texto=OS em andamento"; sleep 2
print fila_aguardando_autorizacao
voltar
tap "texto=Estoque"; sleep 2
print estoque_depois_da_os
tap "texto=Movimentações"; sleep 2
print movimentacoes
reinicia
sai_se_logado

# 5. ADM: avisos, orçamento, aprovação, finalização e pagamento
entra "Oficina Demo" "admin" "admin123"
sleep 2
tap "contem=avisos novos" || tap "contem=aviso novo"; sleep 2
print avisos_estoque_baixo
voltar
tap "texto=OS em andamento"; sleep 2
tap "contem=OS nº 0033"; sleep 2
for k in 1 2 3 4 5 6 7 8; do adb shell input swipe 540 1800 540 500 300; dump; python3 "$DIR/ui.py" /tmp/ui.xml "texto=Horas estimadas" > /dev/null && break; done
digita "Horas estimadas" "3"
esconde_teclado
tap "texto=Salvar orçamento"; sleep 2
print orcamento
tap "texto=Baixar orçamento"; sleep 4
tap "texto=SAVE" || tap "texto=Save" || tap "texto=SALVAR" || tap "texto=Salvar"
sleep 4
for f in $(adb shell ls /sdcard/Download/ | tr -d '\r' | grep '\.pdf$'); do adb pull "/sdcard/Download/$f" "$OUT/$f"; done
tap "texto=Cliente aprovou"; sleep 2
print aprovacao
tap "texto=Confirmar aprovação"; sleep 3
rola_topo
print orcamento_aprovado
# Finaliza (ADM assina como mecânico)
for k in 1 2 3 4 5 6 7 8; do adb shell input swipe 540 1800 540 500 300; dump; python3 "$DIR/ui.py" /tmp/ui.xml "texto=Finalizar serviço" > /dev/null && break; done
tap "texto=Finalizar serviço"; sleep 2
digita "O que foi feito" "Troca do motor M2 e calibracao"
digita "Horas" "2"
digita "Minutos" "40"
esconde_teclado
tap "texto=Sim"; sleep 1
digita "Observação do teste de voo" "Voo ok"
esconde_teclado
tap "texto=Nenhuma peça adicional"; sleep 1
digita "Observação final" "Sem observacoes"
esconde_teclado
tap "texto=Assinar e finalizar"; sleep 2
dump
python3 "$DIR/ui.py" /tmp/ui.xml "contem=Senha de" > /dev/null && { tap "contem=Senha de"; adb shell input text "admin123"; }
tap "texto=Assinar"; sleep 3
for k in 1 2 3 4 5 6 7 8; do adb shell input swipe 540 1800 540 500 300; dump; python3 "$DIR/ui.py" /tmp/ui.xml "texto=Registrar pagamento" > /dev/null && break; done
print cobranca
tap "texto=Registrar pagamento"; sleep 2
digita "Valor recebido (R\$)" "500"
esconde_teclado
tap "texto=Registrar"; sleep 2
print pagamento_parcial
reinicia
tap "texto=Financeiro"; sleep 3
print financeiro_1
for k in 2 3 4; do adb shell input swipe 540 1700 540 500 400; sleep 1; print financeiro_$k; done

adb logcat -d -b crash > "$OUT/erros.txt" 2>/dev/null
adb logcat -d AndroidRuntime:E '*:S' >> "$OUT/erros.txt" 2>/dev/null
ls -l "$OUT"
