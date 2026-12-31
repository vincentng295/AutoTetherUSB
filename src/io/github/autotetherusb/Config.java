package io.github.autotetherusb;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Configuration read from /data/adb/autotetherusb/config.properties. */
final class Config {
    boolean usb = true;
    boolean ethernet = true;
    Pattern ethernetIface = Pattern.compile("eth[0-9]+");
    long pollMs = 2000;
    long usbOnDelayMs = 1500;
    long ethOnDelayMs = 8000;
    long offDelayMs = 8000;

    static Config load(File file) {
        Properties p = new Properties();
        if (file.isFile()) {
            try (InputStream in = new FileInputStream(file)) {
                p.load(in);
            } catch (IOException e) {
                Log.i("cannot read config: " + e);
            }
        }
        return from(p);
    }

    static Config from(Properties p) {
        Config c = new Config();
        c.usb = bool(p, "usb", c.usb);
        c.ethernet = bool(p, "ethernet", c.ethernet);
        String re = p.getProperty("ethernet_iface", "").trim();
        if (!re.isEmpty()) {
            try {
                c.ethernetIface = Pattern.compile(re);
            } catch (PatternSyntaxException e) {
                Log.i("invalid ethernet_iface: " + re);
            }
        }
        c.pollMs = num(p, "poll_ms", c.pollMs, 500);
        c.usbOnDelayMs = num(p, "usb_on_delay_ms", c.usbOnDelayMs, 0);
        c.ethOnDelayMs = num(p, "ethernet_on_delay_ms", c.ethOnDelayMs, 0);
        c.offDelayMs = num(p, "off_delay_ms", c.offDelayMs, 3000);
        return c;
    }

    private static boolean bool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : v.trim().equalsIgnoreCase("true");
    }

    private static long num(Properties p, String key, long def, long min) {
        try {
            return Math.max(min, Long.parseLong(p.getProperty(key, "").trim()));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
