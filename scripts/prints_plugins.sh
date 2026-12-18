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
esconde_teclado
tap "texto=Cadastrar peça"; sleep 2
digita "Nome da peça" "Helice 54 pol"
digita "Quantidade" "8"
digita "Estoque mínimo" "4"
esconde_teclado
tap "texto=Cadastrar peça"; sleep 2
rola_topo
print estoque_abastecido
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
tap "texto=Estoque"; sleep 2
print estoque_depois_da_os
tap "texto=Movimentações"; sleep 2
print movimentacoes
reinicia
sai_se_logado

# 5. ADM recebe o aviso de estoque baixo
entra "Oficina Demo" "admin" "admin123"
sleep 2
tap "contem=avisos novos" || tap "contem=aviso novo"; sleep 2
print avisos_estoque_baixo

adb logcat -d -b crash > "$OUT/erros.txt" 2>/dev/null
adb logcat -d AndroidRuntime:E '*:S' >> "$OUT/erros.txt" 2>/dev/null
ls -l "$OUT"
