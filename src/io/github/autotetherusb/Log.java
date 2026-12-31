package io.github.autotetherusb;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class Log {
    static void i(String msg) {
        System.out.println(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date())
                + " " + msg);
        System.out.flush();
    }
}
