#!/system/bin/sh
MODDIR=${0%/*}
while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 5; done
sleep 10
# The daemon always runs to receive commands; it stays idle if it was turned off.
sh "$MODDIR/ctl.sh" boot
