package org.corfudb.springboot.kv;

import org.corfudb.runtime.CorfuRuntime;
import org.corfudb.runtime.collections.ImmutableCorfuTable;
import org.corfudb.runtime.collections.PersistentCorfuTable;
import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.annotation.ReflectiveRuntimeHintsRegistrar;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link CorfuKVAutoConfiguration} and {@link CorfuKVRuntimeHints}.
 */
@SuppressWarnings("checkstyle:AbbreviationAsWordInName")
class CorfuKVAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CorfuKVAutoConfiguration.class));

    @Test
    void registersDefaultBeansWithMockRuntime() {
        CorfuRuntime mockRuntime = mock(CorfuRuntime.class);

        contextRunner
                .withBean(CorfuRuntime.class, () -> mockRuntime)
                .run(context -> {
                    assertThat(context).hasSingleBean(CorfuKVProperties.class);
                    assertThat(context).hasSingleBean(CorfuKVTemplate.class);
                    assertThat(context).hasSingleBean(CorfuKVOperations.class);

                    CorfuKVProperties properties = context.getBean(CorfuKVProperties.class);
                    assertThat(properties.isEnabled()).isTrue();
                    assertThat(properties.getEndpoints()).containsExactly("localhost:9000");
                    assertThat(properties.getNamespace()).isEqualTo("default");
                    assertThat(properties.getTableName()).isEqualTo("kv-store");
                    assertThat(properties.isCacheEntries()).isTrue();
                    assertThat(properties.isConnectOnStartup()).isFalse();

                    CorfuKVTemplate<?, ?> template = context.getBean(CorfuKVTemplate.class);
                    assertThat(template.getStreamName()).isEqualTo("default$kv-store");
                    assertThat(template.getRuntime()).isSameAs(mockRuntime);
                });
    }

    @Test
    void registersDefaultLazyRuntimeWhenConnectOnStartupIsFalse() {
        contextRunner
                .withPropertyValues("corfu.kv.connect-on-startup=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(CorfuRuntime.class);
                    assertThat(context).hasSingleBean(CorfuKVProperties.class);
                    assertThat(context).hasSingleBean(CorfuKVTemplate.class);
                    assertThat(context).hasSingleBean(CorfuKVOperations.class);

                    CorfuKVProperties properties = context.getBean(CorfuKVProperties.class);
                    assertThat(properties.isConnectOnStartup()).isFalse();
                    assertThat(properties.getEndpoints()).containsExactly("localhost:9000");
                });
    }

    @Test
    void bindsCustomConfigurationProperties() {
        CorfuRuntime mockRuntime = mock(CorfuRuntime.class);

        contextRunner
                .withBean(CorfuRuntime.class, () -> mockRuntime)
                .withPropertyValues(
                        "corfu.kv.endpoints=localhost:9001",
                        "corfu.kv.namespace=app",
                        "corfu.kv.table-name=items",
                        "corfu.kv.cache-entries=false")
                .run(context -> {
                    CorfuKVProperties properties = context.getBean(CorfuKVProperties.class);
                    assertThat(properties.getEndpoints()).containsExactly("localhost:9001");
                    assertThat(properties.getNamespace()).isEqualTo("app");
                    assertThat(properties.getTableName()).isEqualTo("items");
                    assertThat(properties.isCacheEntries()).isFalse();

                    CorfuKVTemplate<?, ?> template = context.getBean(CorfuKVTemplate.class);
                    assertThat(template.getStreamName()).isEqualTo("app$items");
                });
    }

    @Test
    void backsOffWhenDisabledPropertyIsFalse() {
        contextRunner
                .withPropertyValues("corfu.kv.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(CorfuKVProperties.class);
                    assertThat(context).doesNotHaveBean(CorfuKVOperations.class);
                    assertThat(context).doesNotHaveBean(CorfuKVTemplate.class);
                    assertThat(context).doesNotHaveBean(CorfuRuntime.class);
                });
    }

    @Test
    void backsOffWhenCustomOperationsBeanIsProvided() {
        CorfuRuntime mockRuntime = mock(CorfuRuntime.class);
        @SuppressWarnings("unchecked")
        CorfuKVOperations<String, Object> customOperations = mock(CorfuKVOperations.class);

        contextRunner
                .withBean(CorfuRuntime.class, () -> mockRuntime)
                .withBean("customKvOperations", CorfuKVOperations.class, () -> customOperations)
                .run(context -> {
                    assertThat(context).hasSingleBean(CorfuKVOperations.class);
                    assertThat(context.getBean(CorfuKVOperations.class))
                            .isSameAs(customOperations);
                    assertThat(context).doesNotHaveBean(CorfuKVTemplate.class);
                });
    }

    @Test
    void runtimeHintsRegistersReflectionAndResourceHints() {
        RuntimeHints hints = new RuntimeHints();
        new CorfuKVRuntimeHints().registerHints(hints, getClass().getClassLoader());

        assertThat(RuntimeHintsPredicates.reflection().onType(CorfuKVProperties.class))
                .accepts(hints);
        assertThat(RuntimeHintsPredicates.reflection().onType(CorfuKVEntry.class))
                .accepts(hints);
        assertThat(RuntimeHintsPredicates.reflection().onType(CorfuKVTemplate.class))
                .accepts(hints);
        assertThat(RuntimeHintsPredicates.reflection().onType(CorfuKVOperations.class))
                .accepts(hints);
        assertThat(RuntimeHintsPredicates.reflection().onType(RegisterForReflection.class))
                .accepts(hints);
        assertThat(RuntimeHintsPredicates.reflection().onType(PersistentCorfuTable.class))
                .accepts(hints);
        assertThat(RuntimeHintsPredicates.reflection().onType(ImmutableCorfuTable.class))
                .accepts(hints);
        assertThat(RuntimeHintsPredicates.resource().forResource(
                "META-INF/native-image/org.corfudb/spring-boot-data-kv/reflect-config.json"))
                .accepts(hints);
    }

    @Test
    void registerForReflectionAnnotationRegistersFieldsConstructorsAndTargets() {
        RuntimeHints hints = new RuntimeHints();
        new ReflectiveRuntimeHintsRegistrar().registerRuntimeHints(hints, AnnotatedHolder.class);

        assertThat(RuntimeHintsPredicates.reflection()
                .onType(AnnotatedHolder.class)
                .withMemberCategories(
                        MemberCategory.DECLARED_FIELDS,
                        MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                        MemberCategory.INVOKE_PUBLIC_METHODS))
                .accepts(hints);
        assertThat(RuntimeHintsPredicates.reflection()
                .onType(NestedPayload.class)
                .withMemberCategories(
                        MemberCategory.DECLARED_FIELDS,
                        MemberCategory.INVOKE_DECLARED_CONSTRUCTORS))
                .accepts(hints);
    }

    @Test
    void bindsMultipleEndpointsAndTlsPropertiesOnRuntime() {
        contextRunner
                .withPropertyValues(
                        "corfu.kv.connect-on-startup=false",
                        "corfu.kv.endpoints=localhost:9001,localhost:9002",
                        "corfu.kv.tls-enabled=false",
                        "corfu.kv.key-store=/tmp/ks.jks",
                        "corfu.kv.key-store-password-file=/tmp/ks.pass",
                        "corfu.kv.trust-store=/tmp/ts.jks",
                        "corfu.kv.trust-store-password-file=/tmp/ts.pass")
                .run(context -> {
                    CorfuRuntime runtime = context.getBean(CorfuRuntime.class);
                    assertThat(runtime.getLayoutServers())
                            .containsExactly("localhost:9001", "localhost:9002");
                    assertThat(runtime.getParameters().getKeyStore()).isEqualTo("/tmp/ks.jks");
                    assertThat(runtime.getParameters().getKsPasswordFile())
                            .isEqualTo("/tmp/ks.pass");
                    assertThat(runtime.getParameters().getTrustStore()).isEqualTo("/tmp/ts.jks");
                    assertThat(runtime.getParameters().getTsPasswordFile())
                            .isEqualTo("/tmp/ts.pass");
                });
    }

    @RegisterForReflection(targets = NestedPayload.class)
    static class AnnotatedHolder {
        private String id;
    }

    static class NestedPayload {
        private String detail;
    }
}
