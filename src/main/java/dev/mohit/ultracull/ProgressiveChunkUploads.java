package dev.mohit.ultracull;

import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Spreads Sodium's completed background chunk-mesh uploads over multiple
 * render frames. The underlying iterator is only advanced for items that are
 * actually handed to the backend, so all remaining results stay queued.
 */
public final class ProgressiveChunkUploads {
    public static final int MAX_UPLOADS_PER_FRAME = 12;

    private static volatile boolean enabled = true;

    private ProgressiveChunkUploads() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    /**
     * Wraps Sodium's completed-upload iterator. The wrapper is created once
     * per upload pass, so its cap naturally resets on the next render frame.
     */
    public static <T> Iterator<T> limit(Iterator<T> completedUploads) {
        if (!enabled) {
            return completedUploads;
        }
        return limit(completedUploads, MAX_UPLOADS_PER_FRAME);
    }

    static <T> Iterator<T> limit(Iterator<T> completedUploads, int maximum) {
        if (completedUploads == null) {
            throw new NullPointerException("completedUploads");
        }
        if (maximum < 1) {
            throw new IllegalArgumentException("maximum must be positive");
        }

        return new Iterator<T>() {
            private int emitted;

            @Override
            public boolean hasNext() {
                return emitted < maximum && completedUploads.hasNext();
            }

            @Override
            public T next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }

                emitted++;
                return completedUploads.next();
            }
        };
    }
}
