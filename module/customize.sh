# shellcheck shell=sh
# Sourced by the installer of Magisk / KernelSU / APatch
[ "$API" -ge 29 ] || abort "! Android 10 or newer is required"
mkdir -p /data/adb/autotetherusb
[ -f /data/adb/autotetherusb/config.properties ] ||
  cp "$MODPATH/config.properties" /data/adb/autotetherusb/config.properties
set_perm "$MODPATH/ctl.sh" 0 0 0755
[ "$API" -ge 30 ] || ui_print "- Android 10: USB tethering only"
ui_print "- Config: /data/adb/autotetherusb/config.properties"
ui_print "- Reboot to start"
