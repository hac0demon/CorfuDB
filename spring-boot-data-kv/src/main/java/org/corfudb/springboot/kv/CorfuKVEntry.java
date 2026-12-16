package org.corfudb.springboot.kv;

import java.util.Arrays;
import java.util.Objects;

/**
 * Generic key-value entry wrapper holding a key, typed value, and last update timestamp.
 *
 * <p>Annotated with {@link RegisterForReflection} so instances serialize and deserialize cleanly
 * with Gson in GraalVM native images.
 *
 * @param <V> the type of the stored value
 */
@RegisterForReflection
@SuppressWarnings("checkstyle:AbbreviationAsWordInName")
public class CorfuKVEntry<V> {

    private String key;
    private V value;
    private long updatedAtEpochMillis;

    /**
     * Creates an empty entry for framework and serializer instantiation.
     */
    public CorfuKVEntry() {
    }

    /**
     * Creates an entry stamped with the current system epoch time in milliseconds.
     *
     * @param key the entry key
     * @param value the entry value
     */
    public CorfuKVEntry(String key, V value) {
        this(key, value, System.currentTimeMillis());
    }

    /**
     * Creates an entry with an explicit key, value, and update timestamp.
     *
     * @param key the entry key
     * @param value the entry value
     * @param updatedAtEpochMillis the update timestamp in epoch milliseconds
     */
    public CorfuKVEntry(String key, V value, long updatedAtEpochMillis) {
        this.key = key;
        this.value = value;
        this.updatedAtEpochMillis = updatedAtEpochMillis;
    }

    /**
     * Gets the entry key.
     *
     * @return the entry key
     */
    public String getKey() {
        return key;
    }

    /**
     * Sets the entry key.
     *
     * @param key the entry key to set
     */
    public void setKey(String key) {
        this.key = key;
    }

    /**
     * Gets the entry value.
     *
     * @return the entry value
     */
    public V getValue() {
        return value;
    }

    /**
     * Sets the entry value.
     *
     * @param value the entry value to set
     */
    public void setValue(V value) {
        this.value = value;
    }

    /**
     * Gets the last update timestamp in epoch milliseconds.
     *
     * @return the update timestamp in epoch milliseconds
     */
    public long getUpdatedAtEpochMillis() {
        return updatedAtEpochMillis;
    }

    /**
     * Sets the last update timestamp in epoch milliseconds.
     *
     * @param updatedAtEpochMillis the update timestamp in epoch milliseconds
     */
    public void setUpdatedAtEpochMillis(long updatedAtEpochMillis) {
        this.updatedAtEpochMillis = updatedAtEpochMillis;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CorfuKVEntry<?>)) {
            return false;
        }
        CorfuKVEntry<?> that = (CorfuKVEntry<?>) other;
        return updatedAtEpochMillis == that.updatedAtEpochMillis
                && Objects.equals(key, that.key)
                && valuesEqual(value, that.value);
    }

    private static boolean valuesEqual(Object first, Object second) {
        if (first instanceof byte[] && second instanceof byte[]) {
            return Arrays.equals((byte[]) first, (byte[]) second);
        }
        return Objects.equals(first, second);
    }

    @Override
    public int hashCode() {
        Object valueHash = value instanceof byte[] ? Arrays.hashCode((byte[]) value) : value;
        return Objects.hash(key, valueHash, updatedAtEpochMillis);
    }

    @Override
    public String toString() {
        return "CorfuKVEntry{"
                + "key='" + key + '\''
                + ", value=" + value
                + ", updatedAtEpochMillis=" + updatedAtEpochMillis
                + '}';
    }
}
