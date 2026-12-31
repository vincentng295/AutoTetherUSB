package io.github.autotetherusb;

import android.os.Build;

import java.io.File;
import java.io.FileWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Collections;

/** Daemon: app_process /system/bin io.github.autotetherusb.Main MODDIR DATADIR */
public final class Main {
    public static void main(String[] args) {
        if (args.length != 2) {
            System.err.println("usage: Main <moddir> <datadir>");
            System.exit(2);
        }
        try {
            run(new File(args[0]), new File(args[1]));
            System.exit(0);
        } catch (Throwable t) {
            Log.i("daemon stopped by error: " + t);
            t.printStackTrace(System.out);
            System.exit(1);
        }
    }

    private static void run(File modDir, File dataDir) throws Exception {
        File configFile = new File(dataDir, "config.properties");
        Detector detector = new Detector(new File("/sys"));
        boolean legacy = Build.VERSION.SDK_INT < 30;
        Tethering tether = legacy ? new LegacyTether() : new Tether();
        if (legacy) Log.i("Android 10: USB only, Ethernet tethering is not supported");
        Link usb = new Link();
        Link eth = new Link();
        boolean hadPower = false;
        // Write the pid after successful init: ctl.sh relies on it to report errors.
        try (FileWriter w = new FileWriter(new File(dataDir, "daemon.pid"))) {
            w.write(new File("/proc/self").getCanonicalFile().getName());
        }
        Log.i("daemon started");

        while (!shouldExit(modDir, dataDir)) {
            Config c = Config.load(configFile);
            long now = System.nanoTime() / 1_000_000;

            // USB re-enumeration keeps power on, so losing power means the cable was pulled.
            boolean power = detector.usbPower();
            Link.Action usbAction = hadPower && !power
                    ? usb.unplugged()
                    : usb.update(c.usb && detector.usbHost(usb.connected()),
                            now, c.usbOnDelayMs, c.offDelayMs);
            hadPower = power;
            apply(tether, Tethering.USB, "USB", usbAction, usb, now);

            String iface = c.ethernet && !legacy ? detector.ethernetWithCarrier(c.ethernetIface) : null;
            Link.Action action = eth.update(iface != null, now, c.ethOnDelayMs, c.offDelayMs);
            if (action == Link.Action.START && iface != null && isUplink(iface)) {
                Log.i(iface + " already has IPv4 (receiving network), not tethering");
                eth.skip();
                action = Link.Action.NONE;
            }
            apply(tether, Tethering.ETHERNET, "Ethernet", action, eth, now);

            Thread.sleep(c.pollMs);
        }

        if (usb.started()) tether.stop(Tethering.USB);
        if (eth.started()) tether.stop(Tethering.ETHERNET);
        Thread.sleep(1000); // stop is a oneway binder call
        Log.i("daemon stopped");
    }

    private static boolean shouldExit(File modDir, File dataDir) {
        return new File(dataDir, "disabled").exists()
                || new File(modDir, "disable").exists()
                || new File(modDir, "remove").exists();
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
