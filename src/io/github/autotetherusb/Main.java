package io.github.autotetherusb;

import android.os.Build;

import java.io.File;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.file.Files;
import java.util.Collections;

/** Daemon: app_process /system/bin io.github.autotetherusb.Main MODDIR DATADIR RUNDIR */
public final class Main {
    public static void main(String[] args) {
        if (args.length != 3) {
            System.err.println("usage: Main <moddir> <datadir> <rundir>");
            System.exit(2);
        }
        try {
            run(new File(args[0]), new File(args[1]), new File(args[2]));
            System.exit(0);
        } catch (Throwable t) {
            Log.i("daemon stopped by error: " + t);
            t.printStackTrace(System.out);
            System.exit(1);
        }
    }

    private static void run(File modDir, File dataDir, File runDir) throws Exception {
        File configFile = new File(dataDir, "config.properties");
        File disabled = new File(dataDir, "disabled");
        Detector detector = new Detector(new File("/sys"));
        boolean legacy = Build.VERSION.SDK_INT < 30;
        Tethering tether = legacy ? new LegacyTether() : new Tether();
        if (legacy) Log.i("Android 10: USB only, Ethernet tethering is not supported");
        // Created after initialization, so a reply on the pipe means the daemon is ready.
        Control control = new Control(runDir);
        boolean enabled = !disabled.exists();
        Link usb = new Link();
        Link eth = new Link();
        boolean hadPower = false;
        describe(modDir, enabled);
        Log.i("daemon started, " + state(enabled));

        while (!new File(modDir, "disable").exists() && !new File(modDir, "remove").exists()) {
            Config c = Config.load(configFile);
            if (enabled) {
                long now = System.nanoTime() / 1_000_000;

                // USB re-enumeration keeps power on, so losing power means the cable was pulled.
                boolean power = detector.usbPower();
                Link.Action usbAction = hadPower && !power
                        ? usb.unplugged()
                        : usb.update(c.usb && detector.usbHost(usb.connected()),
                                now, c.usbOnDelayMs, c.offDelayMs);
                hadPower = power;
                apply(tether, Tethering.USB, "USB", usbAction, usb, now);

                String iface = c.ethernet && !legacy
                        ? detector.ethernetWithCarrier(c.ethernetIface) : null;
                Link.Action action = eth.update(iface != null, now, c.ethOnDelayMs, c.offDelayMs);
                if (action == Link.Action.START && iface != null && isUplink(iface)) {
                    Log.i(iface + " already has IPv4 (receiving network), not tethering");
                    eth.skip();
                    action = Link.Action.NONE;
                }
                apply(tether, Tethering.ETHERNET, "Ethernet", action, eth, now);
            }

            // Sleeps until the next poll, or less if a command arrives.
            Control.Command cmd = control.next(c.pollMs);
            if (cmd == null) continue;
            if (cmd.name.equals("start")) {
                disabled.delete();
                if (!enabled) {
                    enabled = true;
                    usb = new Link();
                    eth = new Link();
                    hadPower = false;
                    describe(modDir, true);
                    Log.i("turned on");
                }
            } else if (cmd.name.equals("stop")) {
                disabled.createNewFile();
                if (enabled) {
                    enabled = false;
                    stopStarted(tether, usb, eth);
                    describe(modDir, false);
                    Log.i("turned off");
                }
            } else if (cmd.name.equals("quit")) {
                control.reply(cmd, state(enabled));
                break;
            } else if (!cmd.name.equals("status")) {
                Log.i("unknown command: " + cmd.name);
            }
            control.reply(cmd, state(enabled));
        }

        if (enabled) stopStarted(tether, usb, eth);
        describe(modDir, false);
        control.close();
        Thread.sleep(1000); // stop is a oneway binder call
        Log.i("daemon stopped");
    }

    private static String state(boolean enabled) {
        return enabled ? "running" : "stopped";
    }

    private static void stopStarted(Tethering tether, Link usb, Link eth) {
        if (usb.started()) tether.stop(Tethering.USB);
        if (eth.started()) tether.stop(Tethering.ETHERNET);
    }

    /** Shows the state in the description listed by the root manager app. */
    private static void describe(File modDir, boolean enabled) {
        File prop = new File(modDir, "module.prop");
        try {
            String text = new String(Files.readAllBytes(prop.toPath()), "UTF-8");
            text = text.replaceFirst("(?m)^description=(\\[[^\\]]*\\] )?",
                    "description=[" + (enabled ? "Running" : "Stopped") + "] ");
            Files.write(prop.toPath(), text.getBytes("UTF-8"));
        } catch (IOException e) {
            Log.i("cannot update module.prop: " + e);
        }
    }

    private static void apply(Tethering t, int type, String name, Link.Action a, Link link, long now) {
        if (a == Link.Action.START) {
            Log.i(name + " plugged in, starting tethering");
            if (t.start(type)) Log.i(name + " tethering: ON");
            else link.startFailed(now);
        } else if (a == Link.Action.STOP) {
            Log.i(name + " unplugged, stopping tethering");
            t.stop(type);
        }
    }

    private static boolean isUplink(String iface) {
        try {
            NetworkInterface nif = NetworkInterface.getByName(iface);
            if (nif == null) return false;
            for (InetAddress a : Collections.list(nif.getInetAddresses())) {
                if (a instanceof Inet4Address && !a.isLinkLocalAddress()) return true;
            }
        } catch (SocketException e) {
            Log.i("cannot read address of " + iface + ": " + e);
        }
        return false;
    }
}
