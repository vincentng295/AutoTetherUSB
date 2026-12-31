#!/system/bin/sh
MODDIR=${0%/*}
sh "$MODDIR/ctl.sh" quit
rm -rf /data/adb/autotetherusb /mnt/runtime/autotetherusb
