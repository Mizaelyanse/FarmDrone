# Funções usadas pelos roteiros de prints (tocar, digitar, print...)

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

# Abre uma opção do "Mais opções" da tela inicial (abre a lista se precisar)
opcao() {
  dump
  python3 "$DIR/ui.py" /tmp/ui.xml "texto=$1" > /dev/null || { tap "texto=Mais opções"; sleep 1; }
  tap "texto=$1"
  sleep 2
}

sai() {
  opcao "Configurações"
  tap "texto=Sair da conta"; sleep 2
}


# Ação da OS: botão principal no topo ou item do "Mais ações ▾"
acao() {
  for k in 1 2 3; do adb shell input swipe 540 600 540 1800 200; done
  dump
  if python3 "$DIR/ui.py" /tmp/ui.xml "texto=$1" > /dev/null; then tap "texto=$1"
  else tap "texto=Mais ações ▾"; sleep 1; tap "contem=$1"; fi
  sleep 2
}
