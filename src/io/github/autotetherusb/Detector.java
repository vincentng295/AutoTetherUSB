package io.github.autotetherusb;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.regex.Pattern;

/** Detects USB / Ethernet cables through sysfs. */
final class Detector {
    private final File sys;

    Detector(File sys) {
        this.sys = sys;
    }

    /**
     * true when plugged into a computer (plain chargers do not count).
     * "suspended" (computer asleep) only counts if already connected before.
     */
    boolean usbHost(boolean wasConnected) {
        for (File udc : list("class/udc")) {
            String s = read(new File(udc, "state"));
            if ("configured".equals(s) || (wasConnected && "suspended".equals(s))) return true;
        }
        if ("CONFIGURED".equals(read(new File(sys, "class/android_usb/android0/state")))) return true;
        // Some phones do not bind the gadget in "charge only" mode: rely on the SDP/CDP supply type.
        for (File ps : list("class/power_supply")) {
            if (!"1".equals(read(new File(ps, "online")))) continue;
            String type = read(new File(ps, "usb_type"));
            if (type.contains("[SDP]") || type.contains("[CDP]")) return true;
        }
        return false;
    }

    /** true while any USB or mains supply delivers power. */
    boolean usbPower() {
        for (File ps : list("class/power_supply")) {
            String type = read(new File(ps, "type"));
            if ((type.startsWith("USB") || type.equals("Mains"))
                    && "1".equals(read(new File(ps, "online")))) return true;
        }
        return false;
    }

    /** Name of an Ethernet interface that has a link, or null. */
    String ethernetWithCarrier(Pattern name) {
        for (File nif : list("class/net")) {
            if (name.matcher(nif.getName()).matches()
                    && "1".equals(read(new File(nif, "carrier")))) {
                return nif.getName();
            }
        }
        return null;
    }

    private File[] list(String path) {
        File[] files = new File(sys, path).listFiles();
        return files == null ? new File[0] : files;
    }

    private static String read(File f) {
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line = r.readLine();
            return line == null ? "" : line.trim();
        } catch (IOException e) {
            return "";
        }
    }
}
