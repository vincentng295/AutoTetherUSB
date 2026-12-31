package io.github.autotetherusb;

/**
 * State machine for one link type: debounces plug/unplug and retries on failure.
 * Starts once per plug-in, so tethering the user turned off manually stays off.
 */
final class Link {
    enum Action { NONE, START, STOP }

    static final int MAX_ATTEMPTS = 3;
    static final long RETRY_MS = 5000;

    private boolean connected;
    private boolean started;
    private int attempts;
    private long changeSince = -1;
    private long nextTry;

    boolean connected() {
        return connected;
    }

    boolean started() {
        return started;
    }

    Action update(boolean present, long now, long onDelay, long offDelay) {
        if (present == connected) {
            changeSince = -1;
        } else {
            if (changeSince < 0) changeSince = now;
            if (now - changeSince >= (present ? onDelay : offDelay)) {
                connected = present;
                changeSince = -1;
                attempts = 0;
                nextTry = now;
                if (!present && started) {
                    started = false;
                    return Action.STOP;
                }
            }
        }
        // Do not try to start while an unplug is pending (changeSince >= 0).
        if (connected && changeSince < 0 && !started && attempts < MAX_ATTEMPTS && now >= nextTry) {
            attempts++;
            started = true;
            return Action.START;
        }
        return Action.NONE;
    }

    /** The cable is definitely gone: reset now, without waiting for offDelay. */
    Action unplugged() {
        Action action = started ? Action.STOP : Action.NONE;
        connected = false;
        started = false;
        attempts = 0;
        changeSince = -1;
        return action;
    }

    void startFailed(long now) {
        started = false;
        nextTry = now + RETRY_MS;
    }

    /** Do not start for this plug-in (e.g. Ethernet is the Internet source). */
    void skip() {
        started = false;
        attempts = MAX_ATTEMPTS;
    }
}
