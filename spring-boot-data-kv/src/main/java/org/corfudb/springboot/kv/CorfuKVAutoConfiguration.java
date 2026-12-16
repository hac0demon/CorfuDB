package org.corfudb.springboot.kv;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.corfudb.runtime.CorfuRuntime;
import org.corfudb.runtime.collections.PersistentCorfuTable;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ImportRuntimeHints;

/**
 * Spring Boot auto-configuration for CorfuDB key-value operations.
 */
@AutoConfiguration
@ConditionalOnClass({CorfuRuntime.class, PersistentCorfuTable.class})
@ConditionalOnProperty(
        prefix = "corfu.kv",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
@EnableConfigurationProperties(CorfuKVProperties.class)
@ImportRuntimeHints(CorfuKVRuntimeHints.class)
@SuppressWarnings("checkstyle:AbbreviationAsWordInName")
public class CorfuKVAutoConfiguration {

    private static final String DEFAULT_ENDPOINT = "localhost:9000";

    /**
     * Creates and configures a {@link CorfuRuntime} bean from {@link CorfuKVProperties}.
     *
     * @param properties the Corfu key-value configuration properties
     * @return the configured {@link CorfuRuntime} instance
     */
    @Bean(destroyMethod = "shutdown")
    @ConditionalOnMissingBean
    public CorfuRuntime corfuRuntime(CorfuKVProperties properties) {
        Objects.requireNonNull(properties, "properties must not be null");
        CorfuRuntime.CorfuRuntimeParameters.CorfuRuntimeParametersBuilder builder =
                CorfuRuntime.CorfuRuntimeParameters.builder();
        builder.cacheDisabled(!properties.isCacheEntries());
        builder.tlsEnabled(properties.isTlsEnabled());
        if (properties.getKeyStore() != null) {
            builder.keyStore(properties.getKeyStore());
        }
        if (properties.getKeyStorePasswordFile() != null) {
            builder.ksPasswordFile(properties.getKeyStorePasswordFile());
        }
        if (properties.getTrustStore() != null) {
            builder.trustStore(properties.getTrustStore());
        }
        if (properties.getTrustStorePasswordFile() != null) {
            builder.tsPasswordFile(properties.getTrustStorePasswordFile());
        }

        CorfuRuntime runtime = CorfuRuntime.fromParameters(builder.build())
                .parseConfigurationString(resolveConfigurationString(properties));
        if (properties.isConnectOnStartup()) {
            runtime.connect();
        }
        return runtime;
    }

    /**
     * Creates the default {@link CorfuKVTemplate} bean backed by the configured runtime.
     *
     * @param corfuRuntime the {@link CorfuRuntime} instance
     * @param properties the Corfu key-value configuration properties
     * @return a configured {@link CorfuKVTemplate} instance
     */
    @Bean
    @ConditionalOnMissingBean(CorfuKVOperations.class)
    @SuppressWarnings("checkstyle:AbbreviationAsWordInName")
    public CorfuKVTemplate<String, Object> corfuKVTemplate(
            CorfuRuntime corfuRuntime, CorfuKVProperties properties) {
        Objects.requireNonNull(corfuRuntime, "corfuRuntime must not be null");
        Objects.requireNonNull(properties, "properties must not be null");
        return new CorfuKVTemplate<>(
                corfuRuntime,
                properties.getNamespace(),
                properties.getTableName(),
                String.class,
                Object.class,
                properties.isCacheEntries(),
                !properties.isConnectOnStartup()
        );
    }

    private String resolveConfigurationString(CorfuKVProperties properties) {
        List<String> endpoints = properties.getEndpoints();
        if (endpoints == null || endpoints.isEmpty()) {
            return DEFAULT_ENDPOINT;
        }
        String joined = endpoints.stream()
                .filter(endpoint -> endpoint != null && !endpoint.trim().isEmpty())
                .map(String::trim)
                .collect(Collectors.joining(","));
        return joined.isEmpty() ? DEFAULT_ENDPOINT : joined;
    }
}
