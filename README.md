# AutoTetherUSB

A Magisk / KernelSU / APatch module: plug the phone into a computer (USB) or connect an Ethernet cable and Internet sharing turns on automatically; unplug and it turns off.

Requirements: Android 10+ and root. Android 10 supports USB only (Ethernet tethering needs Android 11+).

## Installation
Flash `AutoTetherUSB-vX.Y.Z.zip` in your root manager app, then reboot.

## Usage
- The module’s **Action** button: turn on/off (off persists across reboots). Requires a Magisk/KernelSU/APatch version that supports `action.sh`.
- Config: `/data/adb/autotetherusb/config.properties`
- Log: `/data/adb/autotetherusb/daemon.log`
- Command line: `su -c 'sh /data/adb/modules/autotetherusb/ctl.sh status'` (also `start`, `stop`, `quit`)
- Control pipe: `su -c 'echo stop > /mnt/runtime/autotetherusb/control'` (`start`, `stop`, `quit`). Add an ID, e.g. `status 1`, to get the answer in `reply.1` next to the pipe. Writing blocks if the daemon is not running.

## How it works
A Java daemon runs as root through `app_process`:
- USB: reads `/sys/class/udc/*/state` and the SDP/CDP power supply type, so wall chargers usually don’t trigger it.
- Ethernet: reads `/sys/class/net/eth*/carrier`. If the port already has an IPv4 address (it is the Internet source), it is skipped.
- Tethering is turned on/off through `android.net.TetheringManager` (Android 11+) or `IConnectivityManager` (Android 10).

If you turn tethering off yourself in Settings, the module won’t turn it back on until the next plug-in.

## Build
```sh
./build.sh          # needs JDK 17+, zip, and ANDROID_HOME with build-tools
```
Push a `vX.Y.Z` tag to have CI create a GitHub Release.

## Notes
- Your carrier plan may limit tethering or charge for it separately; the module skips the device’s tethering entitlement check, so review your plan’s terms.
- Heavily customized ROMs may change the tethering API; attach `daemon.log` when reporting bugs.
