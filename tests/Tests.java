package io.github.autotetherusb;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Properties;
import java.util.regex.Pattern;

public final class Tests {
    public static void main(String[] args) throws Exception {
        // Fake daemon for tests/ctl.sh: answers on the pipe in args[0] until "quit".
        if (args.length == 1) {
            Control control = new Control(new File(args[0]));
            String state = "running";
            while (true) {
                Control.Command c = control.next(20000);
                if (c == null) break;
                if (c.name.equals("stop")) state = "stopped";
                if (c.name.equals("start")) state = "running";
                control.reply(c, state);
                if (c.name.equals("quit")) break;
            }
            control.close();
            return;
        }
        link();
        replug();
        detector();
        config();
        command();
        System.out.println("OK");
    }

    private static void link() {
        Link l = new Link();
        eq(Link.Action.NONE, l.update(true, 0, 1000, 5000));
        eq(Link.Action.START, l.update(true, 1000, 1000, 5000));
        eq(Link.Action.NONE, l.update(true, 2000, 1000, 5000));
        // brief USB re-enumeration: do not stop
        eq(Link.Action.NONE, l.update(false, 3000, 1000, 5000));
        eq(Link.Action.NONE, l.update(true, 4000, 1000, 5000));
        eq(Link.Action.NONE, l.update(false, 5000, 1000, 5000));
        eq(Link.Action.STOP, l.update(false, 10000, 1000, 5000));
        // retry at most 3 times
        Link f = new Link();
        for (int i = 0; i < Link.MAX_ATTEMPTS; i++) {
            long now = i * Link.RETRY_MS;
            eq(Link.Action.START, f.update(true, now, 0, 5000));
            f.startFailed(now);
        }
        eq(Link.Action.NONE, f.update(true, 100000, 0, 5000));
        // skip: unplugging does not stop what we did not start
        Link s = new Link();
        eq(Link.Action.START, s.update(true, 0, 0, 0));
        s.skip();
        eq(Link.Action.NONE, s.update(true, 9000, 0, 0));
        eq(Link.Action.NONE, s.update(false, 9001, 0, 0));
    }

    private static void replug() {
        Link l = new Link();
        eq(Link.Action.START, l.update(true, 0, 0, 8000));
        eq(Link.Action.STOP, l.unplugged());
        eq(Link.Action.START, l.update(true, 2000, 0, 8000));
    }

    private static void detector() throws IOException {
        File sys = Files.createTempDirectory("sys").toFile();
        Detector d = new Detector(sys);
        eq(false, d.usbHost(false));
        put(sys, "class/udc/a/state", "not attached");
        put(sys, "class/power_supply/usb/online", "1");
        put(sys, "class/power_supply/usb/usb_type", "Unknown SDP [DCP] CDP");
        eq(false, d.usbHost(false)); // charger
        put(sys, "class/power_supply/usb/usb_type", "Unknown [SDP] DCP CDP");
        eq(true, d.usbHost(false));
        put(sys, "class/power_supply/usb/online", "0");
        put(sys, "class/udc/a/state", "suspended");
        eq(false, d.usbHost(false));
        eq(true, d.usbHost(true));
        eq(false, d.usbPower());
        put(sys, "class/power_supply/usb/type", "USB");
        put(sys, "class/power_supply/usb/online", "1");
        eq(true, d.usbPower());
        put(sys, "class/udc/a/state", "configured");
        eq(true, d.usbHost(false));

        Pattern p = Pattern.compile("eth[0-9]+");
        put(sys, "class/net/wlan0/carrier", "1");
        put(sys, "class/net/eth0/carrier", "0");
        eq(null, d.ethernetWithCarrier(p));
        put(sys, "class/net/eth0/carrier", "1");
        eq("eth0", d.ethernetWithCarrier(p));
    }

    private static void command() {
        Control.Command c = new Control.Command(" status  42 ");
        eq("status", c.name);
        eq("42", c.id);
        eq(null, new Control.Command("stop").id);
        eq(null, new Control.Command("stop ../x").id);
    }

    private static void config() {
        Properties p = new Properties();
        p.setProperty("usb", "false");
        p.setProperty("poll_ms", "1");
        p.setProperty("off_delay_ms", "abc");
        p.setProperty("ethernet_iface", "(");
        Config c = Config.from(p);
        eq(false, c.usb);
        eq(500L, c.pollMs);
        eq(8000L, c.offDelayMs);
        eq("eth[0-9]+", c.ethernetIface.pattern());
    }

    private static void put(File root, String path, String value) throws IOException {
        File f = new File(root, path);
        f.getParentFile().mkdirs();
        try (FileWriter w = new FileWriter(f)) {
            w.write(value + "\n");
        }
    }

    private static void eq(Object want, Object got) {
        if (want == null ? got != null : !want.equals(got)) {
            throw new AssertionError("want " + want + ", got " + got);
        }
    }
}
