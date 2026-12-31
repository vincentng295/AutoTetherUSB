#!/system/bin/sh
MODDIR=${0%/*}
sh "$MODDIR/ctl.sh" stop
rm -rf /data/adb/autotetherusb
