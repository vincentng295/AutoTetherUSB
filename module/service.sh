#!/system/bin/sh
MODDIR=${0%/*}
while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 5; done
sleep 10
# Stay off if the user turned it off with the Action button
if [ -f /data/adb/autotetherusb/disabled ]; then
  exit 0
fi
sh "$MODDIR/ctl.sh" start
