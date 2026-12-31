package dev.mohit.ultracull;

/**
 * Fixed-size direct-mapped cache for section visibility.
 *
 * It deliberately stores primitive keys and byte values: the old LinkedHashMap
 * allocated boxed Long/Boolean values and linked entry nodes in the render
 * path. A collision only evicts a previous hint; it never changes correctness.
 *
 * Values: 0 = cache miss, 1 = occluded, 2 = not occluded.
 */
public final class PrimitiveVisibilityCache {
    private final long[] keys;
    private final byte[] values;
    private final int mask;
    private int size;

    public PrimitiveVisibilityCache(int requestedCapacity) {
        if (requestedCapacity < 2) {
            throw new IllegalArgumentException("capacity must be at least 2");
        }
        int capacity = 1;
        while (capacity < requestedCapacity && capacity < (1 << 20)) {
            capacity <<= 1;
        }
        this.keys = new long[capacity];
        this.values = new byte[capacity];
        this.mask = capacity - 1;
    }

    public byte get(long key) {
        int index = index(key);
        return values[index] != 0 && keys[index] == key ? values[index] : 0;
    }

    public void put(long key, byte value) {
        if (value != 1 && value != 2) {
            throw new IllegalArgumentException("value must be 1 (occluded) or 2 (visible)");
        }
        int index = index(key);
        if (values[index] == 0) {
            size++;
        }
        keys[index] = key;
        values[index] = value;
    }

    public void clear() {
        java.util.Arrays.fill(values, (byte) 0);
        size = 0;
    }

    public int size() {
        return size;
    }

    public int capacity() {
        return values.length;
    }

    private int index(long key) {
        long mixed = key;
        mixed ^= mixed >>> 33;
        mixed *= 0xff51afd7ed558ccdL;
        mixed ^= mixed >>> 33;
        mixed *= 0xc4ceb9fe1a85ec53L;
        mixed ^= mixed >>> 33;
        return ((int) mixed) & mask;
    }
}
