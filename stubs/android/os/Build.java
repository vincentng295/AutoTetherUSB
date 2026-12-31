package android.os;

public final class Build {
    public static final class VERSION {
        // not a compile-time constant, so javac does not inline it
        public static final int SDK_INT;
        static { SDK_INT = 0; }
    }
}
