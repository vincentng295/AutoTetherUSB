package io.github.autotetherusb;

import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.ResultReceiver;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Android 10: calls the hidden IConnectivityManager binder. USB only, no Ethernet tethering. */
final class LegacyTether implements Tethering {
    /** The server may check that the package name matches the uid; which one works depends on the ROM. */
    private static final String[] PACKAGES = {"com.android.shell", "root", "android"};

    private final Object service;
    private final Class<?> api;
    private int pkg;

    LegacyTether() throws Exception {
        Object binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String.class).invoke(null, "connectivity");
        service = Class.forName("android.net.IConnectivityManager$Stub")
                .getMethod("asInterface", IBinder.class).invoke(null, binder);
        api = Class.forName("android.net.IConnectivityManager");
    }

    @Override public boolean start(int type) {
        final CountDownLatch done = new CountDownLatch(1);
        final int[] result = {-1};
        ResultReceiver receiver = new ResultReceiver((Handler) null) {
            @Override protected void onReceiveResult(int resultCode, Bundle resultData) {
                result[0] = resultCode;
                done.countDown();
            }
        };
        try {
            Method m = api.getMethod("startTethering",
                    int.class, ResultReceiver.class, boolean.class, String.class);
            call(m, type, receiver, false);
            if (!done.await(15, TimeUnit.SECONDS)) Log.i("timed out waiting for tethering result");
            if (result[0] == 0) return true;
            Log.i("starting tethering type " + type + " failed, error code " + result[0]);
        } catch (Exception e) {
            Log.i("error starting tethering type " + type + ": " + e);
        }
        return false;
    }

    @Override public void stop(int type) {
        try {
            call(api.getMethod("stopTethering", int.class, String.class), type);
        } catch (Exception e) {
            Log.i("error stopping tethering type " + type + ": " + e);
        }
    }

    /** Invokes m with the package name appended, trying the next name on SecurityException. */
    private void call(Method m, Object... args) throws Exception {
        Object[] all = new Object[args.length + 1];
        System.arraycopy(args, 0, all, 0, args.length);
        for (int i = 0; ; i++) {
            all[args.length] = PACKAGES[pkg];
            try {
                m.invoke(service, all);
                return;
            } catch (InvocationTargetException e) {
                if (!(e.getCause() instanceof SecurityException) || i == PACKAGES.length - 1) {
                    Throwable c = e.getCause();
                    throw c instanceof Exception ? (Exception) c : e;
                }
                pkg = (pkg + 1) % PACKAGES.length;
            }
        }
    }
}
