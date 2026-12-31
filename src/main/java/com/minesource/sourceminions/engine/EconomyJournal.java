package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.model.Minion;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/**
 * Durable fail-closed guard for Vault sales. A marker is created before an external
 * provider is called and removed only after player data is durably saved. A leftover
 * marker means the provider outcome may be ambiguous and must never be retried blindly.
 */
public final class EconomyJournal {
    private final Path directory;

    public EconomyJournal(Path dataDirectory) {
        this.directory = dataDirectory.resolve("economy-pending");
    }

    public synchronized boolean isLocked(Minion minion) {
        return Files.exists(marker(minion.id));
    }

    public synchronized void begin(Minion minion, String amount, int items) throws IOException {
        Files.createDirectories(directory);
        Path target = marker(minion.id);
        if (Files.exists(target)) throw new IOException("An unresolved economy operation already exists for minion " + minion.id);
        Path temporary = directory.resolve(minion.id + ".tmp");
        String value = "state=PENDING\nowner=" + minion.owner + "\namount=" + amount
                + "\nitems=" + items + "\ncreated=" + System.currentTimeMillis() + "\n";
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            while (buffer.hasRemaining()) channel.write(buffer);
            channel.force(true);
        }
        try {
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(temporary, target);
        } catch (java.nio.file.FileAlreadyExistsException ex) {
            throw new IOException("An unresolved economy operation already exists for minion " + minion.id, ex);
        } finally {
            Files.deleteIfExists(temporary);
        }
        forceDirectory();
    }

    public synchronized void complete(Minion minion) throws IOException {
        Files.deleteIfExists(marker(minion.id));
        forceDirectory();
    }

    private void forceDirectory() throws IOException {
        // Persist rename/delete metadata as well as file contents so the lock survives
        // a host crash, not just a Java process crash.
        try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
            channel.force(true);
        }
    }

    private Path marker(java.util.UUID id) {
        return directory.resolve(id + ".pending");
    }
}
