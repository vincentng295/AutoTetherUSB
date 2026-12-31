#!/system/bin/sh
# ctl.sh start|stop|status
MODDIR=${0%/*}
DATADIR=/data/adb/autotetherusb
PIDFILE=$DATADIR/daemon.pid
LOG=$DATADIR/daemon.log
BASE_DESC="Automatically share the Internet over USB/Ethernet (Android 10+)"

running() {
  pid=$(cat "$PIDFILE" 2>/dev/null)
  [ -n "$pid" ] && grep -q autotetherusbd "/proc/$pid/cmdline" 2>/dev/null
}

describe() {
  sed -i "s|^description=.*|description=[$1] $BASE_DESC|" "$MODDIR/module.prop"
}

start() {
  mkdir -p "$DATADIR"
  rm -f "$DATADIR/disabled"
  if running; then describe "Running"; return 0; fi
  [ -f "$LOG" ] && [ "$(wc -c <"$LOG")" -gt 262144 ] && mv -f "$LOG" "$LOG.1"
  rm -f "$PIDFILE"
  CLASSPATH=$MODDIR/autotetherusb.jar setsid /system/bin/app_process /system/bin \
    --nice-name=autotetherusbd io.github.autotetherusb.Main "$MODDIR" "$DATADIR" \
    </dev/null >>"$LOG" 2>&1 &
  # the daemon writes its pid once initialization is done
  i=0
  while ! running && [ $i -lt 15 ]; do sleep 1; i=$((i + 1)); done
  if running; then
    describe "Running"
  else
    describe "Error, see daemon.log"
    return 1
  fi
}

stop() {
  mkdir -p "$DATADIR"
  touch "$DATADIR/disabled"
  # wait for the daemon to stop tethering and exit
  i=0
  while running && [ $i -lt 25 ]; do sleep 1; i=$((i + 1)); done
  running && kill -9 "$(cat "$PIDFILE")"
  rm -f "$PIDFILE"
  describe "Stopped"
}

case "$1" in
  start) start ;;
  stop) stop ;;
  status) running && echo running || echo stopped ;;
  *) echo "usage: $0 start|stop|status"; exit 2 ;;
esac
