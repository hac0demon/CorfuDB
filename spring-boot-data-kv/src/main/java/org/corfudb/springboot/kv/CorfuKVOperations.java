package org.corfudb.springboot.kv;

import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * High-level key-value operations backed by a CorfuDB distributed table.
 *
 * @param <K> the key type
 * @param <V> the value type
 */
@SuppressWarnings("checkstyle:AbbreviationAsWordInName")
public interface CorfuKVOperations<K, V> {

    /**
     * Inserts or updates the value associated with the given key.
     *
     * @param key the non-null key
     * @param value the non-null value
     */
    void put(K key, V value);

    /**
     * Retrieves the value associated with the given key.
     *
     * @param key the non-null key
     * @return the decoded value, or {@code null} if no entry exists
     */
    V get(K key);

    /**
     * Retrieves and deserializes the value associated with the given key as a specific type.
     *
     * @param key the non-null key
     * @param targetType the target class to deserialize into
     * @param <T> the target value type
     * @return the decoded value, or {@code null} if no entry exists
     */
    <T> T get(K key, Class<T> targetType);

    /**
     * Finds the value associated with the given key, wrapped in an {@link Optional}.
     *
     * @param key the non-null key
     * @return an {@link Optional} containing the value if present, or empty otherwise
     */
    Optional<V> find(K key);

    /**
     * Removes the entry for the given key if it exists.
     *
     * @param key the non-null key
     */
    void delete(K key);

    /**
     * Checks whether the table contains an entry for the given key.
     *
     * @param key the non-null key
     * @return {@code true} if the key exists in the table
     */
    boolean containsKey(K key);

    /**
     * Returns all keys currently stored in the table.
     *
     * @return a set of decoded keys
     */
    Set<K> keys();

    /**
     * Returns the number of entries currently stored in the table.
     *
     * @return the entry count
     */
    int size();

    /**
     * Removes all entries from the table.
     */
    void clear();

    /**
     * Executes the given action inside a CorfuDB optimistic transaction.
     *
     * @param action the transactional work to run
     * @param <R> the result type produced by the action
     * @return the result returned by {@code action}
     */
    <R> R executeInTransaction(Supplier<R> action);
}
