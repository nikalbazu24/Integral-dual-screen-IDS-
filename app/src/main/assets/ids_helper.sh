#!/system/bin/sh
# Integral Dual Screen - ayudante con privilegios.
# Lo inicia el servicio interno de la Thor (PServerBinder) o "su".
# Solo ejecuta las órdenes de la lista de abajo; cualquier otra se ignora.
# Si la app deja de estar viva, devuelve todo lo temporal a la normalidad y se cierra.

D=/data/media/0/Android/data/com.nikalbazu.ids/files/h
U="$1"
PKG=com.nikalbazu.ids
STOCK=com.odin.dualscreen.assistant
VERSION=30

[ -d "$D" ] || exit 1
num() { case "$1" in ''|*[!0-9]*) return 1;; esac; return 0; }
# Cierra por completo el ayudante anterior: él Y sus procesos hijos (vigilante de botones, latido, efectos de luz).
# Antes solo se cerraba el principal y los hijos quedaban vivos para siempre: se acumulaban cada vez que
# la consola despertaba y todos reaccionaban al botón AYN.
if [ -f "$D/helper.pid" ]; then
  read -r old < "$D/helper.pid"
  if num "$old" && [ "$old" != "$$" ]; then
    pkill -9 -P "$old" 2>/dev/null
    kill -9 -- -"$old" 2>/dev/null
    kill -9 "$old" 2>/dev/null
  fi
fi
# Cualquier vigilante de botones o latido huérfano de versiones viejas
pkill -9 -f "getevent -ql" 2>/dev/null
for p in $(pgrep -f "ids_helper.sh" 2>/dev/null); do [ "$p" != "$$" ] && kill -9 "$p" 2>/dev/null; done
echo $$ > "$D/helper.pid"
rm -f "$D/screen.off"

own() { chown "$U:$U" "$1" 2>/dev/null; chmod 666 "$1" 2>/dev/null; }
# Lee la primera línea de un archivo SIN abrir un proceso nuevo (antes cada "cat" era un proceso: decenas por segundo)
rd() { RV=""; read -r RV 2>/dev/null < "$1"; }
now_s() { case "$EPOCHREALTIME" in [0-9]*) echo "${EPOCHREALTIME%%.*}";; *) date +%s;; esac; }

# Lista de paquetes y componentes del panel de fábrica (el conocido + los detectados al presionar el botón AYN)
stock_list() { echo "$STOCK"; [ -f "$D/stock.list" ] && cat "$D/stock.list"; }
comp_list() { [ -f "$D/stock_comps.list" ] && cat "$D/stock_comps.list"; }

# NUNCA se desactiva ni congela el lanzador, teclado, SystemUI ni los servicios base de AYN (luces, ventilador, controles).
okpkg() {
  low=$(echo "$1" | tr 'A-Z' 'a-z')
  case "$low" in
    ''|*[!a-z0-9._]*|android|android.*|com.android.systemui|$PKG|com.odin.settings|com.odin.gameassistant|com.odin.mapping|com.odin.fota|com.odin.factorytest|com.odin.odinlauncher|com.odin.setupwizard|com.qualcomm.qti.performancemode) return 1;;
    *launcher*|*home*|*systemui*|*inputmethod*|*keyboard*|*ime*|*settings*|*setupwizard*) return 1;;
  esac
  return 0
}

# Desactivar un componente puntual (pkg/Clase) del panel sin apagar el resto del paquete (luces/ventilador siguen vivos).
okcomp() {
  case "$1" in */*) ;; *) return 1;; esac
  case "$1" in ''|*[!a-zA-Z0-9._/\$]*) return 1;; esac
  low=$(echo "$1" | tr 'A-Z' 'a-z')
  case "$low" in
    android/*|com.android.systemui/*|$PKG/*|*launcher*|*home*|*systemui*|*inputmethod*|*keyboard*|*ime*|*setupwizard*|*settingsactivity*|*mainsettings*) return 1;;
  esac
  case "$low" in
    *dual*|*assistant*|*panel*|*tcc*|*controlcenter*|*quick*|*float*|*overlay*|*sidebar*|*dock*|*dashboard*) return 0;;
  esac
  return 1
}

# Procesos EXACTOS del panel de fábrica (antes "pgrep -f" también atrapaba cualquier proceso cuyo texto lo mencionara)
stock_pids() { for k in $(stock_list | sort -u); do okpkg "$k" && pidof "$k" 2>/dev/null; done; }

kill_stock_pkg() {
  okpkg "$1" || return
  am force-stop "$1" >/dev/null 2>&1
}

block() {
  touch "$D/block.on" "$D/hide.on"
  for k in $(stock_list | sort -u); do
    okpkg "$k" || continue
    pm disable-user --user 0 "$k" >/dev/null 2>&1
    pm disable "$k" >/dev/null 2>&1
    cmd appops set "$k" SYSTEM_ALERT_WINDOW deny >/dev/null 2>&1
    kill_stock_pkg "$k"
  done
  for c in $(comp_list | sort -u); do
    okcomp "$c" && pm disable "$c" >/dev/null 2>&1
  done
}

unblock() {
  rm -f "$D/block.on"
  for k in $(stock_list | sort -u); do
    okpkg "$k" || continue
    pm enable "$k" >/dev/null 2>&1
    cmd appops set "$k" SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1
  done
  for c in $(comp_list | sort -u); do
    okcomp "$c" && pm enable "$c" >/dev/null 2>&1
  done
}

# Apagar el panel de AYN de forma persistente (deshabilita PRIMERO y luego cierra el proceso BOOT_PROGRESS).
blockperm() {
  touch "$D/block.on" "$D/perm.on" "$D/hide.on"
  : > "$D/block.tmp"
  for k in $(stock_list | sort -u); do
    okpkg "$k" || continue
    if pm list packages 2>/dev/null | grep -qx "package:$k"; then
      pm disable-user --user 0 "$k" >/dev/null 2>&1
      pm disable "$k" >/dev/null 2>&1
      cmd appops set "$k" SYSTEM_ALERT_WINDOW deny >/dev/null 2>&1
      kill_stock_pkg "$k"
      if pm list packages -d 2>/dev/null | grep -qx "package:$k"; then
        echo "$k ok" >> "$D/block.tmp"
      else
        echo "$k overlay" >> "$D/block.tmp"
      fi
    else
      echo "$k noexiste" >> "$D/block.tmp"
    fi
  done
  for c in $(comp_list | sort -u); do
    okcomp "$c" || continue
    if pm disable "$c" >/dev/null 2>&1; then
      echo "$c ok" >> "$D/block.tmp"
    else
      echo "$c fallo" >> "$D/block.tmp"
    fi
  done
  mv "$D/block.tmp" "$D/block.txt"; own "$D/block.txt"
}

unblockperm() { rm -f "$D/perm.on" "$D/hide.on"; unblock; rm -f "$D/block.txt"; }

# Mantiene el bloqueo: solo vuelve a desactivar el panel de AYN si el sistema lo reactivó.
# Ya NO lo mata cada minuto: si el sistema lo mantiene vivo, matarlo una y otra vez solo hace que se reinicie
# en un ciclo sin fin (procesos reiniciándose y tirones mientras juegas).
keep_blocked() {
  [ -f "$D/block.on" ] || return
  en=$(pm list packages -e 2>/dev/null)
  for k in $(stock_list | sort -u); do
    okpkg "$k" || continue
    case "$en" in *"package:$k"*)
      pm disable-user --user 0 "$k" >/dev/null 2>&1
      cmd appops set "$k" SYSTEM_ALERT_WINDOW deny >/dev/null 2>&1;;
    esac
  done
}

# Captura ventanas visibles por pantalla: "displayId paquete componente tipo"
probe() {
  dumpsys window windows 2>/dev/null | awk '
    function flush() {
      if (vis == 1 && pkg != "" && disp != "") {
        if (comp == "") comp = "-"
        if (ty == "") ty = "-"
        print disp, pkg, comp, ty
      }
      pkg = ""; disp = ""; comp = ""; ty = ""; vis = 0
    }
    /Window #[0-9]+ Window\{/ {
      flush()
      s = $0
      sub(/^.*Window\{[^ ]+ [^ ]+ /, "", s)
      sub(/\}.*$/, "", s)
      gsub(/ /, "_", s)
      comp = s
    }
    /mViewVisibility=0x0/ { vis = 1 }
    /isOnScreen=true/ { vis = 1 }
    {
      for (i = 1; i <= NF; i++) {
        if ($i ~ /^mDisplayId=/) { split($i, a, "="); disp = a[2] }
        if ($i ~ /^package=/) { split($i, b, "="); pkg = b[2] }
        if ($i ~ /^ty=/) { split($i, c, "="); ty = c[2] }
      }
    }
    END { flush() }' | sort -u > "$D/probe.tmp"
  ps -A -o NAME 2>/dev/null | grep -iE "odin|ayn|tcc|dual" | sed 's/^/proc /' >> "$D/probe.tmp"
  mv "$D/probe.tmp" "$D/probe_$1.txt"; own "$D/probe_$1.txt"
}

thaw() { rm -f "$D/freeze.on"; for p in $(stock_pids); do kill -CONT "$p" 2>/dev/null; done; }
freeze() { touch "$D/freeze.on"; for p in $(stock_pids); do kill -STOP "$p" 2>/dev/null; done; }
keep_frozen() { [ -f "$D/freeze.on" ] && for p in $(stock_pids); do kill -STOP "$p" 2>/dev/null; done; }

cleanup() {
  for p in $(stock_pids); do kill -CONT "$p" 2>/dev/null; done
  [ -f "$D/block.on" ] && [ ! -f "$D/perm.on" ] && unblock
  fx_stop
  [ -n "$KW" ] && kill "$KW" 2>/dev/null
  [ -n "$HB" ] && kill "$HB" 2>/dev/null
  pkill -f "getevent -ql" 2>/dev/null
  rm -f "$D/helper.pid"
  exit 0
}

# Sensores de temperatura, separados por tipo (se arman una vez). Se leen EN CADA vuelta, sin procesos nuevos.
# Antes la temperatura principal venía de "dumpsys thermalservice" solo cada 18 s (72 s con el panel cerrado):
# por eso no coincidía con lo que pasaba en el momento.
ZCPU=""; ZGPU=""; ZSKIN=""
for z in /sys/class/thermal/thermal_zone*; do
  rd "$z/type"; t=$(echo "$RV" | tr 'A-Z' 'a-z')
  case "$t" in
    *cpu*|*cpuss*) ZCPU="$ZCPU $z/temp";;
    *gpu*) ZGPU="$ZGPU $z/temp";;
    *skin*|*quiet*|*sys-therm*|*xo-therm*|*case*) ZSKIN="$ZSKIN $z/temp";;
  esac
done

# Luces de los sticks: busca luces RGB del sistema (anillos de los joysticks)
LEDS=""
for l in /sys/class/leds/*; do
  n=$(basename "$l" | tr 'A-Z' 'a-z')
  case "$n" in *joy*|*stick*|*rgb*|*ring*|*l_led*|*r_led*|*left*|*right*) LEDS="$LEDS $l";; esac
done

led_set() { # lado r g b brillo
  side="$1"; r="$2"; g="$3"; b="$4"; br="$5"
  for l in $LEDS; do
    n=$(basename "$l" | tr 'A-Z' 'a-z')
    case "$side" in
      l) case "$n" in *right*|*_r|*_r_*|*r:*|*-r|*r_led*) continue;; esac;;
      r) case "$n" in *left*|*_l|*_l_*|*l:*|*-l|*l_led*) continue;; esac;;
    esac
    if [ -f "$l/multi_intensity" ]; then
      out=""
      for c in $(cat "$l/multi_index" 2>/dev/null); do
        case "$c" in red) out="$out $r";; green) out="$out $g";; blue) out="$out $b";; *) out="$out 0";; esac
      done
      [ -z "$out" ] && out="$r $g $b"
      echo $out > "$l/multi_intensity" 2>/dev/null
      echo "$br" > "$l/brightness" 2>/dev/null
    else
      case "$n" in
        *red*) echo $(( r * br / 255 )) > "$l/brightness" 2>/dev/null;;
        *green*) echo $(( g * br / 255 )) > "$l/brightness" 2>/dev/null;;
        *blue*) echo $(( b * br / 255 )) > "$l/brightness" 2>/dev/null;;
        *) echo "$br" > "$l/brightness" 2>/dev/null;;
      esac
    fi
  done
}

# ---- Luces de los sticks ----
# Se escriben DIRECTO en el chip de luces de la Thor (SN3112, uno por stick, 2 zonas cada uno), igual que DuoFrost:
#   echo "zona-R:G:B:255" > /sys/class/sn3112l/led/brightness   (l = izquierdo, r = derecho; zona 1 y 2)
# La Thor ignora el 4.º número, así que el brillo se aplica bajando R, G y B.
# Además se guardan los ajustes de AYN (color/encendido/brillo) para que la barra y el panel de AYN muestren lo mismo,
# pero ya no dependemos de que AYN los aplique (eso fallaba a ratos).
SNL=/sys/class/sn3112l/led/brightness
SNR=/sys/class/sn3112r/led/brightness
HW=""        # último estado pedido: "colorIzq colorDer brillo" (o "off")
HWRE=0       # vueltas del ciclo que faltan para volver a escribirlo (por si AYN lo pisa justo después)

hexc() { # RRGGBB brillo% -> "R:G:B" ya con el brillo aplicado
  h="$1"
  r=$((16#$(echo "$h" | cut -c1-2))); g=$((16#$(echo "$h" | cut -c3-4))); b=$((16#$(echo "$h" | cut -c5-6)))
  echo "$((r * $2 / 100)):$((g * $2 / 100)):$((b * $2 / 100))"
}
hw_raw() { # "R:G:B" izq, "R:G:B" der
  echo "1-$1:255" > $SNL 2>/dev/null; echo "2-$1:255" > $SNL 2>/dev/null
  echo "1-$2:255" > $SNR 2>/dev/null; echo "2-$2:255" > $SNR 2>/dev/null
}
hw_apply() { # colorIzq colorDer brillo%   o   off
  if [ "$1" = off ]; then hw_raw 0:0:0 0:0:0; else hw_raw "$(hexc "$1" "$3")" "$(hexc "$2" "$3")"; fi
}

lights_set() { # encendido colorIzq colorDer brillo%
  if [ "$1" = 0 ]; then
    HW=off; hw_apply off
    settings put system joystick_light_enabled "0,0"
  else
    HW="$2 $3 $4"; hw_apply $HW
    settings put system joystick_led_light_picker_color "#ff$2,#ff$3"
    if [ "$4" -ge 100 ]; then bf="1.0"; else bf=$(printf '0.%02d' "$4"); fi
    settings put system led_light_brightness_percent "$bf"
    settings put system joystick_light_enabled "1,1"
  fi
  hw_apply $HW   # de nuevo, por si AYN reaccionó a los ajustes y escribió su versión encima
  HWRE=8         # y una vez más en ~1,2 s
}

# Detiene el efecto animado (respirar/arcoíris).
FXP=""
fx_stop() {
  [ -n "$FXP" ] || return
  kill "$FXP" 2>/dev/null
  wait "$FXP" 2>/dev/null
  FXP=""
}

diag() {
  {
    echo "# luces: $LEDS"
    for l in $LEDS; do echo "$(basename $l): $(ls $l | tr '\n' ' ')"; done
    echo "# chip de luces SN3112"
    for f in /sys/class/sn3112l /sys/class/sn3112r; do echo "$f: $(ls $f/led 2>&1 | tr '\n' ' ') brillo=$(cat $f/led/brightness 2>&1)"; done
    echo "# ajustes del sistema relacionados"
    settings list system 2>/dev/null | grep -iE 'led|light|rgb|joy|stick|lamp|ring'
    settings list global 2>/dev/null | grep -iE 'led|light|rgb|joy|stick|lamp|ring'
    settings list secure 2>/dev/null | grep -iE 'led|rgb|joy|stick|lamp'
  } > "$D/diag.tmp" 2>/dev/null
  mv "$D/diag.tmp" "$D/diag.txt"; own "$D/diag.txt"
}

# Grados (en °C con un decimal) del sensor más caliente de una lista: así lo mide el propio sistema de la Thor
# para decidir cuándo frenar el chip.
zmax() {
  mx=0
  for f in $1; do
    rd "$f"; num "$RV" || continue
    [ "$RV" -gt 0 ] && [ "$RV" -lt 150000 ] || continue
    [ "$RV" -gt "$mx" ] && mx=$RV
  done
  [ "$mx" -gt 0 ] || return
  [ "$mx" -lt 1000 ] && mx=$((mx * 1000))
  echo "$((mx / 1000)).$(( (mx % 1000) / 100 ))"
}

# Umbrales de la consola (a cuántos grados empieza a frenar el chip): se leen UNA sola vez al iniciar.
THR=""
thresholds() {
  THR=$(dumpsys thermalservice 2>/dev/null | awk '
    /static thresholds from HAL/ { on = 1; next }
    on && /^[^ \t]/ { on = 0 }
    on && /TemperatureThreshold\{/ && match($0, /mHotThrottlingThresholds=\[[^]]*\]/) {
      ty = ""; if (match($0, /mType=[0-9]+/)) ty = substr($0, RSTART + 6, RLENGTH - 6)
      match($0, /mHotThrottlingThresholds=\[[^]]*\]/)
      lst = substr($0, RSTART + 26, RLENGTH - 27); n = split(lst, a, ",")
      first = ""; last = ""
      for (i = 1; i <= n; i++) { x = a[i]; gsub(/ /, "", x); if (x != "NaN" && x + 0 > 0) { if (first == "") first = x; last = x } }
      if (first != "" && (!(ty in f) || first + 0 < f[ty])) f[ty] = first + 0
      if (last != "" && (!(ty in l) || last + 0 > l[ty])) l[ty] = last + 0
    }
    END { printf "thr_cpu=%s thr_cpu_max=%s thr_skin=%s", f[0], l[0], f[3] }')
}
thresholds

# ---- FPS del JUEGO que está arriba ----
# Se miden los cuadros que entrega la app en primer plano (la que avisa IDS con la orden "fg"), igual que las
# superposiciones de FPS conocidas. Antes se tomaba "la última capa de la lista", que a veces era el lanzador
# o el propio panel, y se medía solo cada ~4,5 s.
FG=""; FGL=""; FGLP=""; FPSV=""; TN=0; SKV=""
FPS_NODE=""
for p in /sys/class/drm/sde-crtc-0/measured_fps /sys/devices/platform/soc/*/drm/card0/sde-crtc-0/measured_fps; do
  [ -r "$p" ] && { FPS_NODE="$p"; break; }
done

fg_layer() {
  L=$(dumpsys SurfaceFlinger --list 2>/dev/null | grep -F "$FG" | grep -v "Background")
  FGL=$(echo "$L" | grep "^SurfaceView\[" | tail -n 1)
  [ -n "$FGL" ] || FGL=$(echo "$L" | grep -v "^SurfaceView" | grep -F "$FG/" | tail -n 1)
  FGLP="$FG"
}

layer_fps() {
  dumpsys SurfaceFlinger --latency "$1" 2>/dev/null | awk '
    NR == 1 { next }
    NF >= 2 && $2 > 0 && $2 < 9000000000000000000 { ts[++n] = $2 }
    END {
      if (n < 2) exit
      last = ts[n]; cnt = 0; first = last
      for (i = n; i >= 1; i--) { if (last - ts[i] <= 1000000000) { cnt++; first = ts[i] } else break }
      dt = (last - first) / 1000000000.0
      if (cnt >= 2 && dt > 0.08) printf "%.0f\n", (cnt - 1) / dt
    }'
}

read_fps() {
  v=""
  if [ -n "$FG" ]; then
    { [ -z "$FGL" ] || [ "$FGLP" != "$FG" ]; } && fg_layer
    if [ -n "$FGL" ]; then
      v=$(layer_fps "$FGL")
      [ -n "$v" ] || FGL=""   # la capa cambió (otra escena, otra ventana): se busca de nuevo la próxima vez
    fi
  fi
  if [ -z "$v" ] && [ -n "$FPS_NODE" ]; then
    rd "$FPS_NODE"
    v=$(echo "$RV" | awk '{ for (i=1;i<=NF;i++) if ($i=="fps:") { printf "%.0f", $(i+1); exit } } /^[0-9.]+$/ { printf "%.0f", $1 }')
  fi
  echo "$v"
}

# Caché estático de hardware (se lee una sola vez al iniciar para ahorrar CPU)
HW0=$(cat /sys/devices/system/cpu/cpufreq/policy0/cpuinfo_max_freq 2>/dev/null)
HW3=$(cat /sys/devices/system/cpu/cpufreq/policy3/cpuinfo_max_freq 2>/dev/null)
HW7=$(cat /sys/devices/system/cpu/cpufreq/policy7/cpuinfo_max_freq 2>/dev/null)
BL_LIST=$(ls /sys/class/backlight 2>/dev/null | tr '\n' ',')
LED_LIST=$(ls /sys/class/leds 2>/dev/null | tr '\n' ',')
FAN_NODE=""
for h in /sys/class/hwmon/hwmon*; do
  [ -f "$h/fan1_input" ] && { FAN_NODE="$h/fan1_input"; break; }
done

telemetry() {
  full=0
  [ -f "$D/panel.on" ] && full=1
  {
    echo "v=$VERSION"
    echo "t=$(now_s)"
    c=$(zmax "$ZCPU"); [ -n "$c" ] && echo "th_cpu=$c"
    g=$(zmax "$ZGPU"); [ -n "$g" ] && echo "th_gpu=$g"
    if [ -n "$ZSKIN" ]; then
      k=$(zmax "$ZSKIN")
    else
      # Sin sensor de carcasa propio: se pregunta al sistema térmico, pero solo cada ~30 s (cambia lento)
      [ $((TN % 25)) -eq 0 ] && SKV=$(dumpsys thermalservice 2>/dev/null | awk '
        /Current temperatures from HAL/ { on = 1; next }
        on && /^[^ \t]/ { on = 0 }
        on && /mType=3/ && match($0, /mValue=[-0-9.]+/) { v = substr($0, RSTART + 7, RLENGTH - 7); if (v + 0 > m) m = v + 0 }
        END { if (m > 0) printf "%.1f", m }')
      TN=$((TN + 1)); k=$SKV
    fi
    [ -n "$k" ] && echo "th_skin=$k"
    for kv in $THR; do case "$kv" in *=?*) echo "$kv";; esac; done
    echo "hw0=$HW0"; echo "hw3=$HW3"; echo "hw7=$HW7"
    echo "bl=$BL_LIST"; echo "leds=$LED_LIST"
    if [ "$full" = 1 ]; then
      FPSV=$(read_fps)
      [ -n "$FPSV" ] && echo "fps=$FPSV"
      for p in 0 3 7; do
        c=/sys/devices/system/cpu/cpufreq/policy$p
        rd $c/scaling_cur_freq; echo "cur$p=$RV"
        rd $c/scaling_max_freq; echo "max$p=$RV"
      done
      rd /sys/class/power_supply/usb/voltage_now; echo "usbv=$RV"
      rd /sys/class/power_supply/usb/input_current_now; [ -n "$RV" ] || rd /sys/class/power_supply/usb/current_now; echo "usbi=$RV"
      rd /sys/class/kgsl/kgsl-3d0/gpuclk; echo "gpu=$RV"
      rd /sys/class/kgsl/kgsl-3d0/max_gpuclk; echo "gpumax=$RV"
      rd /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage; RV=${RV%%%*}; echo "gpuload=${RV// /}"
      [ -n "$FAN_NODE" ] && { rd "$FAN_NODE"; echo "fan=$RV"; }
      for b in /sys/class/backlight/*; do
        [ -d "$b" ] || continue
        rd "$b/max_brightness"; m=$RV; rd "$b/brightness"; v=$RV
        num "$m" && num "$v" && [ "$m" -gt 0 ] && echo "blp_${b##*/}=$(( v * 100 / m ))"
      done
      CT=/data/data/com.aure.clustertune/files/datastore
      for f in android_tuner_settings android_tuner; do
        if [ -f "$CT/$f.preferences_pb" ] && [ "$CT/$f.preferences_pb" -nt "$D/ct_$f.pb" ]; then
          cp "$CT/$f.preferences_pb" "$D/ct_$f.pb" && own "$D/ct_$f.pb"
        fi
      done
    fi
  } > "$D/tele.tmp"
  mv "$D/tele.tmp" "$D/tele.txt"
  own "$D/tele.txt"
}

# Revisión completa: prueba cada función, la lee de vuelta y la deja como estaba. Todo queda en Descargas/IDS.
R=/data/media/0/Download/IDS
chk() { # nombre esperado obtenido
  if [ "$2" = "$3" ]; then echo "OK   $1 ($3)"; else echo "FALLA $1: se pidió '$2' y quedó '$3'"; fi
}
audit() {
  mkdir -p "$R/apk"
  {
    echo "# Revisión IDS v$VERSION · $(date)"
    echo "uid=$(id) modelo=$(getprop ro.product.model) build=$(getprop ro.build.display.id) android=$(getprop ro.build.version.release)"
    echo; echo "## Pruebas"
    for k in fan_mode performance_mode; do
      old=$(settings get system $k)
      if [ $k = fan_mode ]; then new=4; [ "$old" = "4" ] && new=1; else new=1; [ "$old" = "1" ] && new=0; fi
      settings put system $k $new; sleep 1; chk "ajuste $k" "$new" "$(settings get system $k)"; settings put system $k "$old"
    done
    old=$(settings get system screen_brightness); settings put system screen_brightness 77; sleep 1
    chk "brillo arriba (screen_brightness)" 77 "$(settings get system screen_brightness)"; settings put system screen_brightness "$old"
    for b in /sys/class/backlight/*; do
      [ -d "$b" ] || continue
      m=$(cat $b/max_brightness 2>/dev/null); o=$(cat $b/brightness 2>/dev/null); want=$(( m / 2 ))
      echo "$want" > $b/brightness 2>/dev/null; sleep 1
      echo "     backlight $(basename $b): max=$m antes=$o actual_brightness=$(cat $b/actual_brightness 2>/dev/null)"
      chk "backlight $(basename $b) a la mitad" "$want" "$(cat $b/brightness 2>/dev/null)"; echo "$o" > $b/brightness 2>/dev/null
    done
    for p in 0 3 7; do
      c=/sys/devices/system/cpu/cpufreq/policy$p; [ -d $c ] || continue
      old=$(cat $c/scaling_max_freq); lst=$(cat $c/scaling_available_frequencies 2>/dev/null)
      want=$(echo $lst | tr ' ' '\n' | sort -n | awk '{a[NR]=$1} END {print a[int(NR/2)+1]}')
      echo "     cpu policy$p: frecuencias: $lst"
      [ -n "$want" ] && { echo "$want" > $c/scaling_max_freq 2>/dev/null; sleep 2; chk "tope CPU policy$p (a los 2 s)" "$want" "$(cat $c/scaling_max_freq)"; echo "$old" > $c/scaling_max_freq; }
    done
    g=/sys/class/kgsl/kgsl-3d0
    old=$(cat $g/max_gpuclk 2>/dev/null); echo "     gpu: disponibles=$(cat $g/gpu_available_frequencies 2>/dev/null) max_gpuclk=$old"
    want=$(cat $g/gpu_available_frequencies 2>/dev/null | tr ' ' '\n' | sort -n | awk '{a[NR]=$1} END {print a[int(NR/2)+1]}')
    [ -n "$want" ] && { echo "$want" > $g/max_gpuclk 2>/dev/null; sleep 2; chk "tope GPU max_gpuclk" "$want" "$(cat $g/max_gpuclk)"; echo "$old" > $g/max_gpuclk; }
    ls -d /sys/class/devfreq/*gpu* /sys/class/devfreq/*kgsl* 2>/dev/null | while read d; do echo "     devfreq $d: max_freq=$(cat $d/max_freq 2>/dev/null) disponibles=$(cat $d/available_frequencies 2>/dev/null)"; done
    w=$(settings get global wifi_on); echo "     wifi_on=$w bluetooth_on=$(settings get global bluetooth_on) zen_mode=$(settings get global zen_mode)"
    echo; echo "## Luces (/sys/class/leds)"
    for l in /sys/class/leds/*; do echo "$(basename $l): max=$(cat $l/max_brightness 2>/dev/null) brillo=$(cat $l/brightness 2>/dev/null) archivos=$(ls $l | tr '\n' ' ')"; done
    echo; echo "## Pantallas"; dumpsys display 2>/dev/null | grep -E "mDisplayId=|mBrightness|mUniqueId|DisplayDeviceInfo\{" | head -40
    echo; echo "## Paquetes de AYN / Odin"; pm list packages -f 2>/dev/null | grep -iE "odin|ayn|thor|dual|pserver"
    echo "## Desactivados"; pm list packages -d 2>/dev/null
    echo; echo "## Servicios del sistema (AYN)"; service list 2>/dev/null | grep -iE "odin|ayn|pserver|fan|led|light|perf|game"
    echo; echo "## Procesos"; ps -A -o PID,USER,NAME 2>/dev/null | grep -iE "odin|ayn|fan|led|light|perf|dual"
    echo; echo "## Ajustes system"; settings list system; echo "## Ajustes global"; settings list global; echo "## Ajustes secure"; settings list secure
    echo; echo "## Propiedades AYN"; getprop | grep -iE "odin|ayn|fan|led|perf|persist.vendor.*(mode|light)"
  } > "$R/revision.txt" 2>&1
  for k in $(pm list packages 2>/dev/null | sed 's/package://' | grep -iE "odin|ayn|thor"); do
    okpkg "$k" || continue
    pm path "$k" 2>/dev/null | sed 's/package://' | while read f; do cp "$f" "$R/apk/${k}_$(basename $f)" 2>/dev/null; done
  done
  chmod -R 777 "$R" 2>/dev/null
  cp "$R/revision.txt" "$D/revision.txt"; own "$D/revision.txt"
  am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Download/IDS/revision.txt" >/dev/null 2>&1
  echo done > "$D/audit.ok"; own "$D/audit.ok"
}

run() {
  v="$1"; a="$2"; b="$3"; c="$4"; d="$5"; e="$6"
  case "$v" in
    fan) num "$a" && settings put system fan_mode "$a";;
    perf) num "$a" && settings put system performance_mode "$a";;
    hz) num "$a" && settings put system peak_refresh_rate "$a.0" && settings put system min_refresh_rate "$a.0";;
    bright) num "$a" && settings put system screen_brightness_mode 0 && settings put system screen_brightness "$a";;
    blight)
      case "$a" in ''|*/*|*..*) return;; esac
      num "$b" || return
      [ "$b" -gt 100 ] && b=100
      m=$(cat "/sys/class/backlight/$a/max_brightness" 2>/dev/null); num "$m" || m=255
      echo $(( b * m / 100 )) > "/sys/class/backlight/$a/brightness";;
    restoreall)
      rm -f "$D/perm.on" "$D/block.on" "$D/hide.on" "$D/freeze.on" "$D/block.txt"
      for p in $(stock_pids); do kill -CONT "$p" 2>/dev/null; done
      : > "$D/restore.tmp"
      for k in $( (stock_list; pm list packages -d 2>/dev/null | sed 's/package://' | grep -iE "odin|ayn|thor|dual") | sort -u); do
        case "$k" in ''|*[!a-zA-Z0-9._]*|com.odin.setupwizard) continue;; esac
        cmd appops set "$k" SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1
        pm enable "$k" >/dev/null 2>&1 && echo "$k" >> "$D/restore.tmp"
      done
      for comp in $(comp_list | sort -u); do
        okcomp "$comp" && pm enable "$comp" >/dev/null 2>&1 && echo "$comp" >> "$D/restore.tmp"
      done
      mv "$D/restore.tmp" "$D/restore.txt"; own "$D/restore.txt";;
    screen) if [ "$a" = off ]; then : > "$D/screen.off"; fx_stop; else rm -f "$D/screen.off"; fi;;
    fg) case "$a" in ''|*[!a-zA-Z0-9._]*) return;; esac; FG="$a"; FGL="";;
    aynkey) case "$a" in ''|*[!A-Za-z0-9_]*) return;; esac; echo "$a" > "$D/aynkey";;
    panel) case "$a" in on) touch "$D/panel.on"; telemetry;; off) rm -f "$D/panel.on";; esac;;
    hide) case "$a" in on) touch "$D/hide.on";; off) rm -f "$D/hide.on";; esac;;
    hidestock) hide_stock;;
    selfupdate)
      [ -f "$D/update.apk" ] || return
      # Instala con tiempo máximo (antes podía quedarse esperando para siempre) y deja registro paso a paso.
      ( L="$D/update.log"
        echo "inicio $(date +%s)" > "$L"; own "$L"
        cp "$D/update.apk" /data/local/tmp/ids_upd.apk 2>>"$L"
        chmod 644 /data/local/tmp/ids_upd.apk 2>/dev/null
        timeout 120 pm install -r -g /data/local/tmp/ids_upd.apk >> "$L" 2>&1; rc=$?
        if [ $rc -ne 0 ]; then
          echo "intento2 (rc=$rc)" >> "$L"
          sz=$(stat -c %s "$D/update.apk")
          timeout 120 pm install -r -S "$sz" < "$D/update.apk" >> "$L" 2>&1; rc=$?
        fi
        echo "fin rc=$rc" >> "$L"
        if [ $rc -ne 0 ]; then
          # Queda una copia en Descargas para instalarla a mano
          mkdir -p /data/media/0/Download/IDS
          cp "$D/update.apk" /data/media/0/Download/IDS/IDS-actualizacion.apk && chmod 666 /data/media/0/Download/IDS/IDS-actualizacion.apk
        fi
        own "$L"
        rm -f /data/local/tmp/ids_upd.apk "$D/update.apk"
        sleep 1
        am start-foreground-service -n $PKG/.panel.PanelService >/dev/null 2>&1 ) </dev/null >/dev/null 2>&1 &;;
    tempunblock)
      rm -f "$D/hide.on"
      for k in $(stock_list | sort -u); do
        okpkg "$k" || continue
        pm enable "$k" >/dev/null 2>&1
        cmd appops set "$k" SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1
      done
      for comp in $(comp_list | sort -u); do
        okcomp "$comp" && pm enable "$comp" >/dev/null 2>&1
      done;;
    audit) rm -f "$D/audit.ok"; audit </dev/null >/dev/null 2>&1 &;;
    cap)
      case "$a" in 0|3|7) ;; *) return;; esac
      num "$b" && echo "$b" > "/sys/devices/system/cpu/cpufreq/policy$a/scaling_max_freq";;
    capreset)
      case "$a" in 0|3|7) ;; *) return;; esac
      cat "/sys/devices/system/cpu/cpufreq/policy$a/cpuinfo_max_freq" > "/sys/devices/system/cpu/cpufreq/policy$a/scaling_max_freq";;
    gpucap) num "$a" && echo "$a" > /sys/class/kgsl/kgsl-3d0/max_gpuclk;;
    wifi) case "$a" in on) svc wifi enable;; off) svc wifi disable;; esac;;
    bt) case "$a" in on) svc bluetooth enable;; off) svc bluetooth disable;; esac;;
    saver) case "$a" in on) cmd power set-mode 1;; off) cmd power set-mode 0;; esac;;
    dnd) case "$a" in on) cmd notification set_dnd priority;; off) cmd notification set_dnd off;; esac;;
    shot)
      mkdir -p /data/media/0/Pictures/IDS
      f="/data/media/0/Pictures/IDS/captura_$(date +%Y%m%d_%H%M%S).png"
      screencap -p "$f" && chmod 666 "$f"
      am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Pictures/IDS/$(basename "$f")" >/dev/null 2>&1;;
    kill)
      case "$a" in *[!a-zA-Z0-9._]*|'') return;; esac
      [ "$a" = "$PKG" ] || am force-stop "$a";;
    killbg) am kill-all;;
    led)
      case "$a" in l|r|all) ;; *) return;; esac
      num "$b" && num "$c" && num "$d" && num "$e" && { fx_stop; led_set "$a" "$b" "$c" "$d" "$e"; };;
    ayn)
      case "$a" in
        fan_mode|performance_mode|is_charging_separation|force_landscape|keep_screen_on|joystick_light_enabled|joystick_led_light_picker_color|led_light_brightness_percent|dual_screen_brightness_level|secondary_screen_volume_level|screen_focus_lock|enable_system_key_focus_lock|vibrate_strength_value|flip_button_layout|charging_limit_power_limit) ;;
        *) return;;
      esac
      case "$b" in ''|*[!A-Za-z0-9_.,#-]*) return;; esac
      [ "$a" = force_landscape ] && [ "$b" = 0 ] && wm set-ignore-orientation-request false >/dev/null 2>&1
      settings put system "$a" "$b";;
    lights)
      case "$b$c" in *[!0-9A-Fa-f]*) return;; esac
      num "$a" && num "$d" || return
      fx_stop; lights_set "$a" "$b" "$c" "$d";;
    fx)
      # Efecto animado (respirar / arcoíris) dibujado AQUÍ, en un solo proceso: "fx msPorCuadro izq,der izq,der ..."
      # (cada color "R:G:B" ya con brillo). Antes la app mandaba ~14 órdenes por segundo al servicio de la Thor,
      # que atiende de a una: tus cambios de Hz o ventilador quedaban en la fila detrás de las luces.
      num "$a" || return
      FR="$b $c $d $e"
      case "$FR" in *[!0-9:,\ ]*) return;; esac
      fx_stop; HW=""; HWRE=0
      [ "$a" -lt 60 ] && a=60
      ms=$((a % 1000)); sl="$((a / 1000)).$((ms / 100))$(((ms / 10) % 10))"
      ( while :; do for f in $FR; do
          l=${f%%,*}; r=${f##*,}
          echo "1-$l:255" > $SNL; echo "2-$l:255" > $SNL; echo "1-$r:255" > $SNR; echo "2-$r:255" > $SNR
          sleep $sl
        done; done ) 2>/dev/null &
      FXP=$!;;
    dbright)
      num "$a" && num "$b" || return
      case "$c" in ''|*[!0-9.]*) return;; esac
      service call display "$a" i32 "$b" f "$c" >/dev/null 2>&1;;
    ctopen)
      case "$a" in
        picker) am start -n com.aure.clustertune/.TileControlActivity -a com.aure.clustertune.action.SHOW_PROFILE_PICKER_OVERLAY -f 0x18000000 >/dev/null 2>&1;;
        tuner) am start -n com.aure.clustertune/.TileControlActivity -a com.aure.clustertune.action.SHOW_COMPACT_TUNER_OVERLAY -f 0x18000000 >/dev/null 2>&1;;
      esac;;
    fxoff) fx_stop;;
    diag) diag;;
    probe) case "$a" in 1|2) probe "$a";; esac;;
    stockadd) okpkg "$a" && { grep -qx "$a" "$D/stock.list" 2>/dev/null || echo "$a" >> "$D/stock.list"; } && [ -f "$D/freeze.on" ] && freeze;;
    stockclear) rm -f "$D/stock.list";;
    compadd) okcomp "$a" && { grep -qx "$a" "$D/stock_comps.list" 2>/dev/null || echo "$a" >> "$D/stock_comps.list"; };;
    compclear) rm -f "$D/stock_comps.list";;
    block) block;;
    blockperm) blockperm;;
    unblockperm) unblockperm;;
    land)
      case "$a" in
        on) settings put system accelerometer_rotation 0; settings put system user_rotation 0; wm set-ignore-orientation-request true >/dev/null 2>&1;;
        off) wm set-ignore-orientation-request false >/dev/null 2>&1; settings put system accelerometer_rotation 1;;
      esac;;
    unblock) unblock;;
    snap)
      case "$a" in 1|2) ;; *) return;; esac
      { settings list system | sed 's/^/system:/'
        settings list global | sed 's/^/global:/'
        settings list secure | sed 's/^/secure:/'; } > "$D/snap.tmp" 2>/dev/null
      mv "$D/snap.tmp" "$D/snap_$a.txt"; own "$D/snap_$a.txt";;
    put)
      case "$a" in system|global|secure) ;; *) return;; esac
      case "$b" in ''|*[!A-Za-z0-9_.]*) return;; esac
      case "$c" in ''|*[!A-Za-z0-9_.,:-]*) return;; esac
      settings put "$a" "$b" "$c";;
    freeze) freeze;;
    thaw) thaw;;
    stop) cleanup;;
  esac
}

# Cierra el panel visual de AYN (SOLO el de fábrica, el de la lista) en la pantalla de abajo, sin matar
# servicios base (luces, ventilador, botones). Antes cerraba CUALQUIER ventana de AYN que viera ahí, incluida
# la que apaga la pantalla de abajo al mantener el botón: por eso dejó de apagarse.
hide_stock() {
  SL=" $(stock_list | sort -u | tr '\n' ' ') "
  dumpsys window windows 2>/dev/null | awk '
    function flush() {
      if (vis == 1 && disp != "" && disp != "0" && pkg != "") print disp, pkg
      disp = ""; pkg = ""; vis = 0
    }
    /Window #[0-9]+ Window\{/ { flush() }
    /mViewVisibility=0x0/ { vis = 1 }
    /isOnScreen=true/ { vis = 1 }
    {
      for (i = 1; i <= NF; i++) {
        if ($i ~ /^mDisplayId=/) { split($i, a, "="); disp = a[2] }
        if ($i ~ /^package=/) { split($i, b, "="); pkg = b[2] }
      }
    }
    END { flush() }' | sort -u | while read -r d p; do
      [ "$p" = "$PKG" ] && continue
      case "$SL" in *" $p "*) ;; *) continue;; esac
      input -d "$d" keyevent 4 >/dev/null 2>&1
    done
}

# Vigilante de botones.
# Botón AYN: distingue TOQUE (abre/cierra IDS) de MANTENER (apagar la pantalla de abajo, como trae la consola).
#   key.evt = "código marca tipo"   tipo: tap | hold | down (cualquier otra tecla, sirve para aprender el botón)
stamp() { case "$EPOCHREALTIME" in [0-9]*) echo "${EPOCHREALTIME%.*}${EPOCHREALTIME#*.}";; *) echo "$(date +%s)$RANDOM";; esac; }
kevt() { echo "$1 $(stamp) $2" > "$D/key.tmp"; mv "$D/key.tmp" "$D/key.evt"; own "$D/key.evt"; }
( HP=""
  getevent -ql 2>/dev/null | while read -r dev typ code val; do
    [ "$typ" = "EV_KEY" ] || continue
    AK=""; read -r AK 2>/dev/null < "$D/aynkey"
    if [ -n "$AK" ] && [ "$code" = "$AK" ]; then
      case "$val" in
        DOWN)
          [ -n "$HP" ] && kill "$HP" 2>/dev/null
          TK=$(stamp)
          ( sleep 0.55; echo "$TK" > "$D/hold.tok"; kevt "$code" hold ) &
          HP=$!;;
        UP)
          [ -n "$HP" ] || continue
          HT=""; read -r HT 2>/dev/null < "$D/hold.tok"
          if [ "$HT" != "$TK" ]; then
            # Lo soltaste antes de medio segundo: es un toque
            kill "$HP" 2>/dev/null
            kevt "$code" tap
            [ -f "$D/hide.on" ] && ( sleep 0.12; hide_stock; sleep 0.35; hide_stock ) &
          fi
          HP="";;
      esac
    else
      [ "$val" = "DOWN" ] && kevt "$code" down
    fi
  done ) &
KW=$!

# Latido: avisa a la app que el ayudante está vivo. Se apaga solo si el ayudante principal ya no existe
# (antes seguía latiendo para siempre aunque el ayudante hubiera muerto, y la app creía que estaba bien).
: > "$D/hb"; own "$D/hb"
( while kill -0 $$ 2>/dev/null; do : > "$D/hb"; sleep 2; done ) &
HB=$!

miss=0
n=0
while true; do
  if [ $((n % 20)) -eq 0 ]; then   # ~3 s
    if pidof $PKG >/dev/null 2>&1; then miss=0; else miss=$((miss+1)); fi
    [ $miss -ge 7 ] && cleanup
    keep_frozen
  fi
  [ $((n % 4000)) -eq 5 ] && keep_blocked   # ~10 min, y solo si elegiste "bloquear"
  for f in "$D"/cmd_*; do
    [ -f "$f" ] || continue
    while read -r c1 c2 c3 c4 c5 c6; do run "$c1" "$c2" "$c3" "$c4" "$c5" "$c6"; done < "$f"
    rm -f "$f"
  done
  if [ "$HWRE" -gt 0 ]; then HWRE=$((HWRE - 1)); [ "$HWRE" -eq 0 ] && [ -n "$HW" ] && hw_apply $HW; fi
  if [ -f "$D/screen.off" ]; then
    # Consola en reposo: sin telemetría, y el ayudante revisa órdenes 1 vez por segundo en vez de ~7
    n=$((n+7)); sleep 1; continue
  fi
  if [ -f "$D/panel.on" ]; then
    [ $((n % 7)) -eq 0 ] && telemetry   # ~1 s con el panel abierto
  else
    [ $((n % 27)) -eq 0 ] && telemetry  # ~4 s con el panel cerrado (sin FPS ni frecuencias)
  fi
  n=$((n+1))
  sleep 0.15
done
