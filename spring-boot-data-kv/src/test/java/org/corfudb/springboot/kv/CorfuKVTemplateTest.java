package org.corfudb.springboot.kv;

import org.corfudb.runtime.CorfuRuntime;
import org.corfudb.runtime.collections.ICorfuTable;
import org.corfudb.runtime.collections.Index;
import org.corfudb.runtime.collections.PersistentCorfuTable;
import org.corfudb.runtime.view.ObjectOpenOption;
import org.corfudb.runtime.view.ObjectsView;
import org.corfudb.runtime.view.SMRObject;
import org.corfudb.util.serializer.Serializers;
import org.junit.jupiter.api.Test;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.mockito.InOrder;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link CorfuKVTemplate}.
 */
@SuppressWarnings("checkstyle:AbbreviationAsWordInName")
class CorfuKVTemplateTest {

    @Test
    void crudOperationsWorkWithInMemoryTable() {
        InMemoryCorfuTable table = new InMemoryCorfuTable();
        CorfuKVTemplate<String, SampleRecord> template =
                new CorfuKVTemplate<>(table, String.class, SampleRecord.class);

        SampleRecord first = new SampleRecord("alpha", 1);
        SampleRecord second = new SampleRecord("beta", 2);

        template.put("k1", first);
        template.put("k2", second);

        assertThat(template.size()).isEqualTo(2);
        assertThat(template.containsKey("k1")).isTrue();
        assertThat(template.containsKey("missing")).isFalse();
        assertThat(template.keys()).containsExactlyInAnyOrder("k1", "k2");
        assertThat(template.get("k1")).isEqualTo(first);
        assertThat(template.get("missing")).isNull();
        assertThat(template.find("k2")).contains(second);
        assertThat(template.find("missing")).isEmpty();

        template.delete("k1");
        assertThat(template.containsKey("k1")).isFalse();
        assertThat(template.get("k1")).isNull();
        assertThat(template.size()).isEqualTo(1);

        template.clear();
        assertThat(template.size()).isZero();
        assertThat(template.keys()).isEmpty();
    }

    @Test
    void rejectsNullKeysAndValues() {
        InMemoryCorfuTable table = new InMemoryCorfuTable();
        CorfuKVTemplate<String, String> template =
                new CorfuKVTemplate<>(table, String.class, String.class);

        assertThatThrownBy(() -> template.put(null, "value"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> template.put("key", null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> template.get(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> template.delete(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void supportsCorfuEntryAndAnnotatedValueRoundTrip() {
        InMemoryCorfuTable table = new InMemoryCorfuTable();
        CorfuKVTemplate<String, Object> template =
                new CorfuKVTemplate<>(table, String.class, Object.class);

        SampleRecord record = new SampleRecord("orders", 42);
        CorfuKVEntry<String> entry = new CorfuKVEntry<>("entry-1", "payload", 987654321L);

        template.put("record-key", record);
        template.put("entry-key", entry);

        SampleRecord loadedRecord = template.get("record-key", SampleRecord.class);
        CorfuKVEntry<?> loadedEntry = template.get("entry-key", CorfuKVEntry.class);

        assertThat(loadedRecord).isEqualTo(record);
        assertThat(loadedEntry).isNotNull();
        assertThat(loadedEntry.getKey()).isEqualTo("entry-1");
        assertThat(loadedEntry.getValue()).isEqualTo("payload");
        assertThat(loadedEntry.getUpdatedAtEpochMillis()).isEqualTo(987654321L);
        assertThat(SampleRecord.class.isAnnotationPresent(RegisterForReflection.class)).isTrue();
        assertThat(CorfuKVEntry.class.isAnnotationPresent(RegisterForReflection.class)).isTrue();
    }

    @Test
    void untypedReadsPreserveIntegralNumberPrecision() {
        InMemoryCorfuTable table = new InMemoryCorfuTable();
        CorfuKVTemplate<String, Object> template =
                new CorfuKVTemplate<>(table, String.class, Object.class);

        long largeValue = 1234567890123L;
        template.put("long-key", largeValue);

        assertThat(template.get("long-key")).isEqualTo(largeValue);
        assertThat(template.find("long-key")).contains(largeValue);
        assertThat(template.get("long-key", Long.class)).isEqualTo(largeValue);
        assertThat(template.get("long-key", String.class)).isEqualTo("1234567890123");

        template.put("double-key", 1.5d);
        assertThat(template.get("double-key")).isEqualTo(1.5d);
        template.put("boolean-key", true);
        assertThat(template.get("boolean-key")).isEqualTo(true);
    }

    @Test
    void supportsStringTemplateByteArrayCopiesAndUnicodeKeys() {
        InMemoryCorfuTable bytesTable = new InMemoryCorfuTable();
        CorfuKVTemplate<String, byte[]> bytesTemplate =
                new CorfuKVTemplate<>(bytesTable, String.class, byte[].class);

        String unicodeKey = "cle-tokyo-\u6771\u4eac-key";
        byte[] payload = "binary-payload".getBytes(StandardCharsets.UTF_8);
        bytesTemplate.put(unicodeKey, payload);
        payload[0] = 'X';

        byte[] readBack = bytesTemplate.get(unicodeKey);
        assertThat(readBack).isEqualTo("binary-payload".getBytes(StandardCharsets.UTF_8));
        readBack[0] = 'Y';
        assertThat(bytesTemplate.get(unicodeKey, byte[].class))
                .isEqualTo("binary-payload".getBytes(StandardCharsets.UTF_8));
        assertThat(bytesTemplate.keys()).containsExactly(unicodeKey);
        assertThat(bytesTable.keySet())
                .singleElement()
                .satisfies(encodedKey -> assertThat(encodedKey).matches("^[A-Za-z0-9_-]+$"));

        InMemoryCorfuTable stringTable = new InMemoryCorfuTable();
        CorfuKVTemplate<String, String> stringTemplate =
                new CorfuKVTemplate<>(stringTable, String.class, String.class);
        stringTemplate.put(unicodeKey, "hello-\u6771\u4eac");
        assertThat(stringTemplate.get(unicodeKey)).isEqualTo("hello-\u6771\u4eac");
        assertThat(stringTemplate.get(unicodeKey, String.class)).isEqualTo("hello-\u6771\u4eac");
    }

    @Test
    void untypedReadsOnStringTablesReturnStoredText() {
        InMemoryCorfuTable table = new InMemoryCorfuTable();
        CorfuKVTemplate<String, String> template =
                new CorfuKVTemplate<>(table, String.class, String.class);

        template.put("numeric", "123");
        template.put("boolean", "true");
        template.put("object", "{\"a\":1}");

        assertThat(template.get("numeric", Object.class)).isEqualTo("123");
        assertThat(template.get("boolean", Object.class)).isEqualTo("true");
        assertThat(template.get("object", Object.class)).isEqualTo("{\"a\":1}");

        InMemoryCorfuTable bytesTable = new InMemoryCorfuTable();
        CorfuKVTemplate<String, byte[]> bytesTemplate =
                new CorfuKVTemplate<>(bytesTable, String.class, byte[].class);
        bytesTemplate.put("text", "plain-text".getBytes(StandardCharsets.UTF_8));

        assertThat(bytesTemplate.get("text", Object.class)).isEqualTo("plain-text");
    }

    @Test
    void supportsNonStringKeysWithJsonEncoding() {
        InMemoryCorfuTable table = new InMemoryCorfuTable();
        CorfuKVTemplate<Integer, String> template =
                new CorfuKVTemplate<>(table, Integer.class, String.class);

        template.put(101, "one-hundred-one");
        template.put(202, "two-hundred-two");

        assertThat(template.get(101)).isEqualTo("one-hundred-one");
        assertThat(template.find(202)).isEqualTo(Optional.of("two-hundred-two"));
        assertThat(template.keys()).containsExactlyInAnyOrder(101, 202);
    }

    @Test
    void persistedValuesArePrimitiveSerializableAsciiStrings() {
        InMemoryCorfuTable table = new InMemoryCorfuTable();
        CorfuKVTemplate<String, byte[]> template =
                new CorfuKVTemplate<>(table, String.class, byte[].class);

        byte[] payload = new byte[]{0, 1, -1, 127};
        template.put("binary-key", payload);

        String stored = table.entryStream()
                .findFirst()
                .orElseThrow()
                .getValue();
        assertThat(stored).matches("^[A-Za-z0-9_-]+$");

        ByteBuf buffer = Unpooled.buffer();
        Serializers.PRIMITIVE.serialize(stored, buffer);
        assertThat(Serializers.PRIMITIVE.deserialize(buffer, null)).isEqualTo(stored);
        assertThat(template.get("binary-key")).isEqualTo(payload);
    }

    @Test
    void worksInSimulatedNativeImageRuntimeMode() {
        String previous = System.getProperty("org.graalvm.nativeimage.imagecode");
        System.setProperty("org.graalvm.nativeimage.imagecode", "runtime");
        try {
            InMemoryCorfuTable table = new InMemoryCorfuTable();
            CorfuKVTemplate<String, Object> template =
                    new CorfuKVTemplate<>(table, String.class, Object.class);

            SampleRecord expected = new SampleRecord("native-safe", 99);
            template.put("native-key", expected);

            SampleRecord actual = template.get("native-key", SampleRecord.class);
            assertThat(actual).isEqualTo(expected);
            assertThat(table.keySet())
                    .singleElement()
                    .satisfies(encodedKey -> assertThat(encodedKey).matches("^[A-Za-z0-9_-]+$"));
        } finally {
            if (previous == null) {
                System.clearProperty("org.graalvm.nativeimage.imagecode");
            } else {
                System.setProperty("org.graalvm.nativeimage.imagecode", previous);
            }
        }
    }

    @Test
    void executeInTransactionCommitsOnSuccess() {
        CorfuRuntime runtime = mock(CorfuRuntime.class);
        ObjectsView objectsView = mock(ObjectsView.class);
        when(runtime.getObjectsView()).thenReturn(objectsView);

        InMemoryCorfuTable table = new InMemoryCorfuTable();
        CorfuKVTemplate<String, String> template =
                createTemplateWithMockedRuntime(runtime, objectsView, table);

        String result = template.executeInTransaction(() -> {
            template.put("tx-key", "tx-value");
            return "committed";
        });

        assertThat(result).isEqualTo("committed");
        assertThat(template.get("tx-key")).isEqualTo("tx-value");

        InOrder order = inOrder(objectsView);
        order.verify(objectsView).TXBegin();
        order.verify(objectsView).TXEnd();
        verify(objectsView, never()).TXAbort();
    }

    @Test
    void executeInTransactionAbortsOnFailure() {
        CorfuRuntime runtime = mock(CorfuRuntime.class);
        ObjectsView objectsView = mock(ObjectsView.class);
        when(runtime.getObjectsView()).thenReturn(objectsView);

        InMemoryCorfuTable table = new InMemoryCorfuTable();
        CorfuKVTemplate<String, String> template =
                createTemplateWithMockedRuntime(runtime, objectsView, table);

        assertThatThrownBy(() -> template.executeInTransaction(() -> {
            throw new IllegalArgumentException("simulated failure");
        }))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("simulated failure");

        verify(objectsView).TXBegin();
        verify(objectsView).TXAbort();
        verify(objectsView, never()).TXEnd();
    }

    @Test
    void executeInTransactionDoesNotDoubleAbortWhenTxEndThrows() {
        CorfuRuntime runtime = mock(CorfuRuntime.class);
        ObjectsView objectsView = mock(ObjectsView.class);
        when(runtime.getObjectsView()).thenReturn(objectsView);
        when(objectsView.TXEnd()).thenThrow(new IllegalStateException("commit failed"));

        InMemoryCorfuTable table = new InMemoryCorfuTable();
        CorfuKVTemplate<String, String> template =
                createTemplateWithMockedRuntime(runtime, objectsView, table);

        assertThatThrownBy(() -> template.executeInTransaction(() -> "ok"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("commit failed");

        verify(objectsView).TXBegin();
        verify(objectsView).TXEnd();
        verify(objectsView, never()).TXAbort();
    }

    @Test
    void autoConnectConnectsRuntimeLazilyOnFirstOperation() {
        CorfuRuntime runtime = mock(CorfuRuntime.class);
        ObjectsView objectsView = mock(ObjectsView.class);
        @SuppressWarnings("unchecked")
        PersistentCorfuTable<String, String> mockTable = mock(PersistentCorfuTable.class);
        SMRObject.Builder<PersistentCorfuTable<String, String>> builder =
                createBuilderMock(mockTable);

        when(runtime.connect()).thenReturn(runtime);
        when(runtime.getObjectsView()).thenReturn(objectsView);
        when(objectsView.<PersistentCorfuTable<String, String>>build()).thenReturn(builder);

        CorfuKVTemplate<String, String> template = new CorfuKVTemplate<>(
                runtime, "app", "auto", String.class, String.class, true, true);
        verify(runtime, never()).connect();

        template.put("k", "v");
        verify(runtime).connect();
    }

    @Test
    void executeInTransactionRequiresRuntime() {
        InMemoryCorfuTable table = new InMemoryCorfuTable();
        CorfuKVTemplate<String, String> template =
                new CorfuKVTemplate<>(table, String.class, String.class);

        assertThat(template.getRuntime()).isNull();
        assertThatThrownBy(() -> template.executeInTransaction(() -> "value"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void opensTableLazilyViaCorfuRuntimeBuilderAndResolvesStreamNames() {
        CorfuRuntime runtime = mock(CorfuRuntime.class);
        ObjectsView objectsView = mock(ObjectsView.class);
        @SuppressWarnings("unchecked")
        PersistentCorfuTable<String, String> mockTable = mock(PersistentCorfuTable.class);
        SMRObject.Builder<PersistentCorfuTable<String, String>> builder =
                createBuilderMock(mockTable);

        when(runtime.getObjectsView()).thenReturn(objectsView);
        when(objectsView.<PersistentCorfuTable<String, String>>build()).thenReturn(builder);

        CorfuKVTemplate<String, String> template = new CorfuKVTemplate<>(
                runtime, "app", "items", String.class, String.class, false, false);

        assertThat(template.getStreamName()).isEqualTo("app$items");
        assertThat(template.getKeyType()).isEqualTo(String.class);
        assertThat(template.getValueType()).isEqualTo(String.class);
        assertThat(template.getRuntime()).isSameAs(runtime);
        verify(runtime, never()).connect();

        template.put("k1", "v1");

        verify(builder).setTypeToken(PersistentCorfuTable.<String, String>getTypeToken());
        verify(builder).setStreamName("app$items");
        verify(builder).setSerializer(Serializers.PRIMITIVE);
        verify(builder).addOpenOption(ObjectOpenOption.NO_CACHE);
        verify(builder).open();
        verify(mockTable).insert(anyString(), anyString());

        CorfuKVTemplate<String, String> defaultNsTemplate =
                new CorfuKVTemplate<>(runtime, "items", String.class, String.class);
        assertThat(defaultNsTemplate.getStreamName()).isEqualTo("default$items");

        CorfuKVTemplate<String, String> blankNsTemplate = new CorfuKVTemplate<>(
                runtime, "   ", "items", String.class, String.class, true, false);
        assertThat(blankNsTemplate.getStreamName()).isEqualTo("items");

        CorfuKVTemplate<String, String> stringTemplate =
                CorfuKVTemplate.createStringTemplate(runtime, "ns", "strings");
        assertThat(stringTemplate.getStreamName()).isEqualTo("ns$strings");
        assertThat(stringTemplate.getKeyType()).isEqualTo(String.class);
        assertThat(stringTemplate.getValueType()).isEqualTo(String.class);
    }

    private CorfuKVTemplate<String, String> createTemplateWithMockedRuntime(
            CorfuRuntime runtime, ObjectsView objectsView, InMemoryCorfuTable delegate) {
        @SuppressWarnings("unchecked")
        PersistentCorfuTable<String, String> proxyTable = mock(PersistentCorfuTable.class);
        when(proxyTable.get(any())).thenAnswer(inv -> delegate.get(inv.getArgument(0)));
        doAnswer(inv -> {
            delegate.insert(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(proxyTable).insert(anyString(), anyString());

        SMRObject.Builder<PersistentCorfuTable<String, String>> builder =
                createBuilderMock(proxyTable);
        when(objectsView.<PersistentCorfuTable<String, String>>build()).thenReturn(builder);

        return new CorfuKVTemplate<>(
                runtime, "default", "tx-table", String.class, String.class, true, false);
    }

    @SuppressWarnings("unchecked")
    private SMRObject.Builder<PersistentCorfuTable<String, String>> createBuilderMock(
            PersistentCorfuTable<String, String> table) {
        return mock(SMRObject.Builder.class, invocation -> {
            if ("open".equals(invocation.getMethod().getName())) {
                return table;
            }
            if (SMRObject.Builder.class.isAssignableFrom(
                    invocation.getMethod().getReturnType())) {
                return invocation.getMock();
            }
            return null;
        });
    }

    /**
     * Sample value type annotated with {@link RegisterForReflection} for serialization tests.
     */
    @RegisterForReflection
    public static class SampleRecord {

        private String name;
        private int count;

        /**
         * Creates an empty sample record.
         */
        public SampleRecord() {
        }

        /**
         * Creates a populated sample record.
         *
         * @param name record name.
         * @param count record count.
         */
        public SampleRecord(String name, int count) {
            this.name = name;
            this.count = count;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public int getCount() {
            return count;
        }

        public void setCount(int count) {
            this.count = count;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof SampleRecord)) {
                return false;
            }
            SampleRecord that = (SampleRecord) other;
            return count == that.count && Objects.equals(name, that.name);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, count);
        }
    }

    /**
     * Minimal {@link ConcurrentHashMap}-backed {@link ICorfuTable} test double.
     */
    private static final class InMemoryCorfuTable implements ICorfuTable<String, String> {

        private final Map<String, String> store = new ConcurrentHashMap<>();

        @Override
        public void insert(String key, String value) {
            store.put(key, value);
        }

        @Override
        public void delete(String key) {
            store.remove(key);
        }

        @Override
        public void addConflictOnly(String key) {
        }

        @Override
        public <I> Iterable<Map.Entry<String, String>> getByIndex(
                Index.Name indexName, I indexKey) {
            return Collections.emptyList();
        }

        @Override
        public String get(Object key) {
            return store.get(key);
        }

        @Override
        public Set<String> keySet() {
            return new HashSet<>(store.keySet());
        }

        @Override
        public Stream<Map.Entry<String, String>> entryStream() {
            return store.entrySet().stream();
        }

        @Override
        public boolean containsKey(Object key) {
            return store.containsKey(key);
        }

        @Override
        public int size() {
            return store.size();
        }

        @Override
        public boolean isEmpty() {
            return store.isEmpty();
        }

        @Override
        public void clear() {
            store.clear();
        }

        @Override
        public void close() {
        }

        @Override
        public boolean isTableCached() {
            return true;
        }
    }
}
