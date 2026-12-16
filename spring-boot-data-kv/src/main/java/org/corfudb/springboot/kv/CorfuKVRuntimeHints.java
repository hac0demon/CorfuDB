package org.corfudb.springboot.kv;

import java.util.Arrays;
import java.util.List;
import org.corfudb.runtime.collections.ImmutableCorfuTable;
import org.corfudb.runtime.collections.PersistentCorfuTable;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;

/**
 * Registers GraalVM native-image reflection and resource hints for CorfuDB Spring Boot KV types.
 */
@SuppressWarnings("checkstyle:AbbreviationAsWordInName")
public class CorfuKVRuntimeHints implements RuntimeHintsRegistrar {

    private static final String NATIVE_IMAGE_RESOURCE_PATTERN =
            "META-INF/native-image/org.corfudb/spring-boot-data-kv/*";

    private static final List<Class<?>> REFLECTIVE_TYPES = Arrays.asList(
            CorfuKVProperties.class,
            CorfuKVEntry.class,
            CorfuKVTemplate.class,
            CorfuKVOperations.class,
            RegisterForReflection.class,
            PersistentCorfuTable.class,
            ImmutableCorfuTable.class
    );

    /**
     * Registers reflection hints for Corfu KV and table classes plus native-image resources.
     *
     * @param hints the {@link RuntimeHints} registry to populate
     * @param classLoader the class loader to use when resolving types, may be {@code null}
     */
    @Override
    public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
        if (hints == null) {
            return;
        }
        for (Class<?> type : REFLECTIVE_TYPES) {
            hints.reflection().registerType(
                    type,
                    MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                    MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS,
                    MemberCategory.INVOKE_DECLARED_METHODS,
                    MemberCategory.INVOKE_PUBLIC_METHODS,
                    MemberCategory.DECLARED_FIELDS
            );
        }
        hints.resources().registerPattern(NATIVE_IMAGE_RESOURCE_PATTERN);
    }
}
