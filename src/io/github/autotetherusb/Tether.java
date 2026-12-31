package io.github.autotetherusb;

import android.content.Context;
import android.content.ContextWrapper;
import android.os.Looper;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Calls android.net.TetheringManager (Android 11+) via reflection from a root process. */
final class Tether implements Tethering {
    private static final int ERROR_NO_PERMISSION = 14;
    private static final int ERROR_DUPLICATE_REQUEST = 18;
    /** The server checks that the package name matches the uid; which name works depends on the ROM. */
    private static final String[] PACKAGES = {"com.android.shell", "root"};

    private final Context system;
    private int pkg;
    private Object manager;

    Tether() throws Exception {
        if (Looper.myLooper() == null) Looper.prepareMainLooper();
        Class<?> at = Class.forName("android.app.ActivityThread");
        Constructor<?> ctor = at.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object thread = ctor.newInstance();
        system = (Context) at.getMethod("getSystemContext").invoke(thread);
        manager = newManager(PACKAGES[0]);
    }

    private Object newManager(final String name) throws Exception {
        Context ctx = new ContextWrapper(system) {
            @Override public String getOpPackageName() { return name; }
            @Override public String getPackageName() { return name; }
            @Override public String getAttributionTag() { return null; }
        };
        final Method getService = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String.class);
        Supplier<Object> connector = new Supplier<Object>() {
            @Override public Object get() {
                try {
                    return getService.invoke(null, "tethering");
                } catch (Exception e) {
                    return null;
                }
            }
        };
        return Class.forName("android.net.TetheringManager")
                .getConstructor(Context.class, Supplier.class)
                .newInstance(ctx, connector);
    }

    @Override public boolean start(int type) {
        try {
            int error = tryStart(type);
            if (error == ERROR_NO_PERMISSION) {
                pkg = (pkg + 1) % PACKAGES.length;
                manager = newManager(PACKAGES[pkg]);
                error = tryStart(type);
            }
            if (error == 0 || error == ERROR_DUPLICATE_REQUEST) return true;
            Log.i("starting tethering type " + type + " failed, error code " + error);
        } catch (Exception e) {
            Log.i("error starting tethering type " + type + ": " + cause(e));
        }
        return false;
    }

    private int tryStart(int type) throws Exception {
        Class<?> builderClass = Class.forName("android.net.TetheringManager$TetheringRequest$Builder");
        Object builder = builderClass.getConstructor(int.class).newInstance(type);
        builderClass.getMethod("setExemptFromEntitlementCheck", boolean.class).invoke(builder, true);
        builderClass.getMethod("setShouldShowEntitlementUi", boolean.class).invoke(builder, false);
        Object request = builderClass.getMethod("build").invoke(builder);

        final CountDownLatch done = new CountDownLatch(1);
        final int[] result = {-1};
        Class<?> callbackClass =
                Class.forName("android.net.TetheringManager$StartTetheringCallback");
        Object callback = Proxy.newProxyInstance(callbackClass.getClassLoader(),
                new Class<?>[] {callbackClass}, new InvocationHandler() {
                    @Override public Object invoke(Object proxy, Method method, Object[] args) {
                        switch (method.getName()) {
                            case "onTetheringStarted":
                                result[0] = 0;
                                done.countDown();
                                return null;
                            case "onTetheringFailed":
                                result[0] = (Integer) args[0];
                                done.countDown();
                                return null;
                            case "hashCode":
                                return System.identityHashCode(proxy);
                            case "equals":
                                return proxy == args[0];
                            default:
                                return "StartTetheringCallback";
                        }
                    }
                });
        Executor direct = new Executor() {
            @Override public void execute(Runnable r) { r.run(); }
        };
        manager.getClass().getMethod("startTethering",
                        Class.forName("android.net.TetheringManager$TetheringRequest"),
                        Executor.class, callbackClass)
                .invoke(manager, request, direct, callback);
        if (!done.await(15, TimeUnit.SECONDS)) Log.i("timed out waiting for tethering result");
        return result[0];
    }

    @Override public void stop(int type) {
        try {
            manager.getClass().getMethod("stopTethering", int.class).invoke(manager, type);
        } catch (Exception e) {
            Log.i("error stopping tethering type " + type + ": " + cause(e));
        }
    }

    private static Throwable cause(Throwable e) {
        return e.getCause() == null ? e : e.getCause();
    }
}
