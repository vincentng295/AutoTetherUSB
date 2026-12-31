#!/system/bin/sh
# ctl.sh boot|start|stop|status|quit
MODDIR=${0%/*}
DATADIR=/data/adb/autotetherusb
RUNDIR=/mnt/runtime/autotetherusb
FIFO=$RUNDIR/control
LOG=$DATADIR/daemon.log

# Sends a command through the pipe and prints the answer. Fails if no daemon is listening.
request() {
  [ -p "$FIFO" ] || return 1
  reply=$RUNDIR/reply.$$
  rm -f "$reply"
  # opening a pipe without a reader blocks, hence the timeout
  # shellcheck disable=SC2016
  timeout 2 sh -c 'echo "$1" >"$2"' sh "$1 $$" "$FIFO" 2>/dev/null || return 1
  i=0
  while [ ! -f "$reply" ] && [ $i -lt 150 ]; do sleep 0.2; i=$((i + 1)); done
  [ -f "$reply" ] || return 1
  cat "$reply"
  rm -f "$reply"
}

# Starts the daemon if it is not already answering.
launch() {
  request status >/dev/null && return 0
  mkdir -p "$DATADIR" "$RUNDIR"
  chmod 700 "$RUNDIR"
  [ -f "$LOG" ] && [ "$(wc -c <"$LOG")" -gt 262144 ] && mv -f "$LOG" "$LOG.1"
  rm -f "$FIFO"
  (
    cd "$RUNDIR" || exit 1
    CLASSPATH=$MODDIR/autotetherusb.jar setsid /system/bin/app_process /system/bin \
      --nice-name=autotetherusbd io.github.autotetherusb.Main "$MODDIR" "$DATADIR" "$RUNDIR" \
      </dev/null >>"$LOG" 2>&1 &
  )
  i=0
  while [ $i -lt 15 ]; do
    request status >/dev/null && return 0
    sleep 1
    i=$((i + 1))
  done
  return 1
}

case "$1" in
  boot) launch ;;
  start)
    mkdir -p "$DATADIR"
    rm -f "$DATADIR/disabled"
    launch && request start
    ;;
  stop)
    # remember the choice even if the daemon is not running
    mkdir -p "$DATADIR"
    touch "$DATADIR/disabled"
    request stop || echo stopped
    ;;
  status) request status || echo "not running" ;;
  quit) request quit >/dev/null || true ;;
  *) echo "usage: $0 boot|start|stop|status|quit"; exit 2 ;;
esac
