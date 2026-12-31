package io.github.autotetherusb;

interface Tethering {
    int USB = 1;
    int ETHERNET = 5; // Android 11+

    /** @return true if tethering is on. */
    boolean start(int type);

    void stop(int type);
}
