#!/system/bin/sh
MODDIR=${0%/*}
if [ "$(sh "$MODDIR/ctl.sh" status)" = "running" ]; then
  echo "Stopping AutoTetherUSB..."
  sh "$MODDIR/ctl.sh" stop >/dev/null && echo "Turned OFF"
else
  echo "Starting AutoTetherUSB..."
  if sh "$MODDIR/ctl.sh" start >/dev/null; then
    echo "Turned ON"
  else
    echo "Failed to start:"
    tail -n 20 /data/adb/autotetherusb/daemon.log
  fi
fi
sleep 3
