package org.corfudb.springboot.kv;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.corfudb.runtime.CorfuRuntime;
import org.corfudb.runtime.collections.ICorfuTable;
import org.corfudb.runtime.collections.PersistentCorfuTable;
import org.corfudb.runtime.view.ObjectOpenOption;
import org.corfudb.runtime.view.ObjectsView;
import org.corfudb.util.serializer.Serializers;

/**
 * GraalVM native-image compatible key-value template backed by a CorfuDB {@link ICorfuTable}.
 *
 * <p>Keys and values are encoded as unpadded URL-safe Base64 ASCII strings and stored in a
 * {@code PersistentCorfuTable<String, String>} using {@link Serializers#PRIMITIVE}, avoiding
 * {@code JsonSerializer} deserialization, {@code byte[]} payloads (which Corfu's primitive
 * serializer cannot round-trip) and {@code Class.forName} lookups that are unsupported in
 * GraalVM native images.
 *
 * @param <K> the key type
 * @param <V> the value type
 */
@SuppressWarnings("checkstyle:AbbreviationAsWordInName")
public class CorfuKVTemplate<K, V> implements CorfuKVOperations<K, V> {

    private final CorfuRuntime runtime;
    private final String streamName;
    private final Class<K> keyType;
    private final Class<V> valueType;
    private final boolean cacheEntries;
    private final boolean autoConnect;
    private final Gson gson;
    private volatile ICorfuTable<String, String> table;

    /**
     * Creates a template backed by a {@link PersistentCorfuTable} opened lazily from the runtime.
     *
     * @param runtime the CorfuDB runtime
     * @param namespace the optional table namespace, or blank/null for the bare table name
     * @param tableName the table name
     * @param keyType the key class
     * @param valueType the value class
     * @param cacheEntries {@code true} to open the table with {@link ObjectOpenOption#CACHE}
     * @param autoConnect {@code true} to connect the runtime lazily when not yet connected
     */
    public CorfuKVTemplate(
            CorfuRuntime runtime,
            String namespace,
            String tableName,
            Class<K> keyType,
            Class<V> valueType,
            boolean cacheEntries,
            boolean autoConnect) {
        this.runtime = Objects.requireNonNull(runtime, "CorfuRuntime must not be null");
        Objects.requireNonNull(tableName, "Table name must not be null");
        if (tableName.isBlank()) {
            throw new IllegalArgumentException("Table name must not be blank");
        }
        this.keyType = Objects.requireNonNull(keyType, "Key type must not be null");
        this.valueType = Objects.requireNonNull(valueType, "Value type must not be null");
        this.streamName = resolveStreamName(namespace, tableName);
        this.cacheEntries = cacheEntries;
        this.autoConnect = autoConnect;
        this.gson = new Gson();
    }

    /**
     * Creates a cached template in the {@code "default"} namespace that lazily connects the
     * runtime on first use when it is not connected yet.
     *
     * @param runtime the CorfuDB runtime
     * @param tableName the table name
     * @param keyType the key class
     * @param valueType the value class
     */
    public CorfuKVTemplate(
            CorfuRuntime runtime,
            String tableName,
            Class<K> keyType,
            Class<V> valueType) {
        this(runtime, "default", tableName, keyType, valueType, true, true);
    }

    /**
     * Creates a template wrapping a pre-built {@link ICorfuTable} without an associated runtime.
     *
     * @param table the pre-built Corfu table storing encoded keys and Base64 value payloads
     * @param keyType the key class
     * @param valueType the value class
     */
    public CorfuKVTemplate(
            ICorfuTable<String, String> table,
            Class<K> keyType,
            Class<V> valueType) {
        this.runtime = null;
        this.streamName = null;
        this.table = Objects.requireNonNull(table, "Table must not be null");
        this.keyType = Objects.requireNonNull(keyType, "Key type must not be null");
        this.valueType = Objects.requireNonNull(valueType, "Value type must not be null");
        this.cacheEntries = true;
        this.autoConnect = false;
        this.gson = new Gson();
    }

    /**
     * Creates a cached {@code String}-to-{@code String} template for the given stream that
     * lazily connects the runtime on first use when it is not connected yet.
     *
     * @param runtime the CorfuDB runtime
     * @param namespace the optional table namespace
     * @param tableName the table name
     * @return a configured string key-value template
     */
    public static CorfuKVTemplate<String, String> createStringTemplate(
            CorfuRuntime runtime, String namespace, String tableName) {
        return new CorfuKVTemplate<>(
                runtime, namespace, tableName, String.class, String.class, true, true);
    }

    /**
     * Gets the resolved Corfu stream name for the underlying table.
     *
     * @return {@code namespace + "$" + tableName} when namespace is non-blank, else
     *     {@code tableName}, or {@code null} when constructed from a pre-built table
     */
    public String getStreamName() {
        return streamName;
    }

    /**
     * Gets the configured key class.
     *
     * @return the key class
     */
    public Class<K> getKeyType() {
        return keyType;
    }

    /**
     * Gets the configured value class.
     *
     * @return the value class
     */
    public Class<V> getValueType() {
        return valueType;
    }

    /**
     * Gets the associated CorfuDB runtime, if any.
     *
     * @return the {@link CorfuRuntime}, or {@code null} if constructed with a pre-built table
     */
    public CorfuRuntime getRuntime() {
        return runtime;
    }

    @Override
    public void put(K key, V value) {
        Objects.requireNonNull(key, "Key must not be null");
        Objects.requireNonNull(value, "Value must not be null");
        getOrOpenTable().insert(encodeKey(key), encodeValue(value));
    }

    @Override
    public V get(K key) {
        return get(key, valueType);
    }

    @Override
    public <T> T get(K key, Class<T> targetType) {
        Objects.requireNonNull(key, "Key must not be null");
        Objects.requireNonNull(targetType, "Target type must not be null");
        String payload = getOrOpenTable().get(encodeKey(key));
        if (payload == null) {
            return null;
        }
        return decodeValue(payload, targetType);
    }

    @Override
    public Optional<V> find(K key) {
        return Optional.ofNullable(get(key));
    }

    @Override
    public void delete(K key) {
        Objects.requireNonNull(key, "Key must not be null");
        getOrOpenTable().delete(encodeKey(key));
    }

    @Override
    public boolean containsKey(K key) {
        Objects.requireNonNull(key, "Key must not be null");
        return getOrOpenTable().containsKey(encodeKey(key));
    }

    @Override
    public Set<K> keys() {
        Set<String> encodedKeys = getOrOpenTable().keySet();
        Set<K> decodedKeys = new LinkedHashSet<>(encodedKeys.size());
        for (String encodedKey : encodedKeys) {
            decodedKeys.add(decodeKey(encodedKey));
        }
        return decodedKeys;
    }

    @Override
    public int size() {
        return getOrOpenTable().size();
    }

    @Override
    public void clear() {
        getOrOpenTable().clear();
    }

    private ICorfuTable<String, String> getOrOpenTable() {
        ICorfuTable<String, String> current = this.table;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            current = this.table;
            if (current == null) {
                if (autoConnect && runtime.layout == null) {
                    runtime.connect();
                }
                ObjectOpenOption openOption = cacheEntries
                        ? ObjectOpenOption.CACHE
                        : ObjectOpenOption.NO_CACHE;
                current = runtime.getObjectsView().build()
                        .setTypeToken(PersistentCorfuTable.<String, String>getTypeToken())
                        .setStreamName(streamName)
                        .setSerializer(Serializers.PRIMITIVE)
                        .addOpenOption(openOption)
                        .open();
                this.table = current;
            }
            return current;
        }
    }

    @Override
    public <R> R executeInTransaction(Supplier<R> action) {
        Objects.requireNonNull(action, "Transaction action must not be null");
        if (runtime == null) {
            throw new IllegalStateException(
                    "CorfuRuntime is required to execute transactions");
        }
        ObjectsView objectsView = runtime.getObjectsView();
        objectsView.TXBegin();
        R result;
        try {
            result = action.get();
        } catch (Throwable throwable) {
            try {
                objectsView.TXAbort();
            } catch (Throwable abortFailure) {
                throwable.addSuppressed(abortFailure);
            }
            throw throwable;
        }
        objectsView.TXEnd();
        return result;
    }

    private static String resolveStreamName(String namespace, String tableName) {
        if (namespace != null && !namespace.isBlank()) {
            return namespace + "$" + tableName;
        }
        return tableName;
    }

    private String encodeKey(K key) {
        byte[] rawBytes;
        if (keyType == String.class) {
            rawBytes = ((String) key).getBytes(StandardCharsets.UTF_8);
        } else {
            rawBytes = gson.toJson(key).getBytes(StandardCharsets.UTF_8);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes);
    }

    private K decodeKey(String encodedKey) {
        byte[] rawBytes = Base64.getUrlDecoder().decode(encodedKey);
        String raw = new String(rawBytes, StandardCharsets.UTF_8);
        if (keyType == String.class) {
            return keyType.cast(raw);
        }
        return gson.fromJson(raw, keyType);
    }

    private String encodeValue(V value) {
        byte[] payload;
        if (valueType == byte[].class) {
            payload = (byte[]) value;
        } else if (valueType == String.class) {
            payload = ((String) value).getBytes(StandardCharsets.UTF_8);
        } else {
            payload = gson.toJson(value).getBytes(StandardCharsets.UTF_8);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload);
    }

    private <T> T decodeValue(String payload, Class<T> targetType) {
        byte[] bytes = Base64.getUrlDecoder().decode(payload);
        if (valueType == byte[].class) {
            if (targetType == byte[].class) {
                return targetType.cast(Arrays.copyOf(bytes, bytes.length));
            }
            String text = new String(bytes, StandardCharsets.UTF_8);
            if (targetType == String.class || targetType == Object.class) {
                return targetType.cast(text);
            }
            return decodeJson(text, targetType);
        }
        if (valueType == String.class) {
            String text = new String(bytes, StandardCharsets.UTF_8);
            if (targetType == String.class || targetType == Object.class) {
                return targetType.cast(text);
            }
            if (targetType == byte[].class) {
                return targetType.cast(Arrays.copyOf(bytes, bytes.length));
            }
            return decodeJson(text, targetType);
        }
        return decodeJson(new String(bytes, StandardCharsets.UTF_8), targetType);
    }

    private <T> T decodeJson(String text, Class<T> targetType) {
        if (targetType == Object.class) {
            return targetType.cast(parseUntypedJson(text));
        }
        return gson.fromJson(text, targetType);
    }

    private Object parseUntypedJson(String text) {
        JsonElement element = JsonParser.parseString(text);
        if (!element.isJsonPrimitive()) {
            return gson.fromJson(element, Object.class);
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isNumber()) {
            String literal = primitive.getAsString();
            if (literal.indexOf('.') < 0 && literal.indexOf('e') < 0 && literal.indexOf('E') < 0) {
                try {
                    return Long.valueOf(literal);
                } catch (NumberFormatException ignored) {
                    return primitive.getAsDouble();
                }
            }
            return primitive.getAsDouble();
        }
        if (primitive.isBoolean()) {
            return primitive.getAsBoolean();
        }
        return primitive.getAsString();
    }
}
