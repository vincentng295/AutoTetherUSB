package io.github.autotetherusb;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Command pipe in the runtime directory. Each line is "COMMAND [ID]"; when an ID is
 * given, the answer is written to the file reply.ID in the same directory.
 */
final class Control {
    static final class Command {
        final String name;
        final String id;

        Command(String line) {
            String[] parts = line.trim().split("\\s+");
            name = parts[0];
            id = parts.length > 1 && parts[1].matches("[A-Za-z0-9]+") ? parts[1] : null;
        }
    }

    private final File dir;
    private final File fifo;
    private final FileOutputStream lockFile;
    private final FileLock lock; // held for the life of the process: single instance
    private final BlockingQueue<Command> queue = new LinkedBlockingQueue<>();

    Control(File dir) throws IOException, InterruptedException {
        this.dir = dir;
        dir.mkdirs();
        lockFile = new FileOutputStream(new File(dir, "lock"));
        lock = lockFile.getChannel().tryLock();
        if (lock == null) throw new IllegalStateException("daemon already running");
        fifo = new File(dir, "control");
        fifo.delete();
        if (new ProcessBuilder("mkfifo", "-m", "600", fifo.getPath()).start().waitFor() != 0) {
            throw new IOException("mkfifo failed: " + fifo);
        }
        // Opened read-write so that it neither blocks here nor hits EOF when a writer closes.
        final RandomAccessFile pipe = new RandomAccessFile(fifo, "rw");
        Thread reader = new Thread() {
            @Override public void run() {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(new FileInputStream(pipe.getFD())))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        if (!line.trim().isEmpty()) queue.add(new Command(line));
                    }
                } catch (IOException e) {
                    Log.i("cannot read control pipe: " + e);
                }
            }
        };
        reader.setDaemon(true);
        reader.start();
    }

    /** Waits up to timeoutMs for a command; null if none arrived. */
    Command next(long timeoutMs) throws InterruptedException {
        return queue.poll(timeoutMs, TimeUnit.MILLISECONDS);
    }

    void reply(Command c, String answer) {
        if (c.id == null) return;
        File tmp = new File(dir, "reply.tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write((answer + "\n").getBytes("UTF-8"));
        } catch (IOException e) {
            Log.i("cannot reply: " + e);
            return;
        }
        tmp.renameTo(new File(dir, "reply." + c.id));
    }

    void close() {
        fifo.delete();
    }
}
