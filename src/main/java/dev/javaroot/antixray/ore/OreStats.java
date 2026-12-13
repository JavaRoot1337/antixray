package dev.javaroot.antixray.ore;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;

public final class OreStats {

    private final AtomicBoolean active = new AtomicBoolean(true);
    private final LongAdder chunks = new LongAdder();
    private final LongAdder hiddenBlocks = new LongAdder();
    private final LongAdder totalNanos = new LongAdder();

    public boolean isActive() {
        return active.get();
    }

    public boolean toggle() {
        while (true) {
            boolean cur = active.get();
            boolean next = !cur;
            if (active.compareAndSet(cur, next)) {
                return next;
            }
        }
    }

    public void setActive(boolean value) {
        active.set(value);
    }

    public void recordChunk(int hidden, long elapsedNanos) {
        chunks.increment();
        if (hidden > 0) {
            hiddenBlocks.add(hidden);
        }
        if (elapsedNanos > 0L) {
            totalNanos.add(elapsedNanos);
        }
    }

    public long processedChunks() {
        return chunks.sum();
    }

    public long hiddenBlocks() {
        return hiddenBlocks.sum();
    }

    public double avgMs() {
        long count = chunks.sum();
        if (count <= 0L) {
            return 0.0;
        }
        return (totalNanos.sum() / 1_000_000.0) / count;
    }

    public void reset() {
        chunks.reset();
        hiddenBlocks.reset();
        totalNanos.reset();
    }
}
