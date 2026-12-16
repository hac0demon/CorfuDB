package org.corfudb.springboot.kv;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for CorfuDB key-value Spring Boot integration.
 */
@RegisterForReflection
@ConfigurationProperties(prefix = "corfu.kv")
@SuppressWarnings("checkstyle:AbbreviationAsWordInName")
public class CorfuKVProperties {

    private boolean enabled = true;
    private List<String> endpoints = new ArrayList<>(
            Collections.singletonList("localhost:9000"));
    private String namespace = "default";
    private String tableName = "kv-store";
    private boolean connectOnStartup = false;
    private boolean cacheEntries = true;
    private boolean tlsEnabled = false;
    private String keyStore;
    private String keyStorePasswordFile;
    private String trustStore;
    private String trustStorePasswordFile;

    /**
     * Returns whether Corfu key-value auto-configuration is enabled.
     *
     * @return {@code true} if enabled, {@code false} otherwise
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Sets whether Corfu key-value auto-configuration is enabled.
     *
     * @param enabled {@code true} to enable auto-configuration
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * Returns the configured Corfu cluster endpoint addresses.
     *
     * @return list of Corfu endpoint addresses in {@code host:port} format
     */
    public List<String> getEndpoints() {
        return endpoints;
    }

    /**
     * Sets the Corfu cluster endpoint addresses.
     *
     * @param endpoints list of Corfu endpoint addresses in {@code host:port} format
     */
    public void setEndpoints(List<String> endpoints) {
        this.endpoints = endpoints;
    }

    /**
     * Returns the Corfu table namespace.
     *
     * @return the table namespace
     */
    public String getNamespace() {
        return namespace;
    }

    /**
     * Sets the Corfu table namespace.
     *
     * @param namespace the table namespace
     */
    public void setNamespace(String namespace) {
        this.namespace = namespace;
    }

    /**
     * Returns the Corfu key-value table name.
     *
     * @return the table name
     */
    public String getTableName() {
        return tableName;
    }

    /**
     * Sets the Corfu key-value table name.
     *
     * @param tableName the table name
     */
    public void setTableName(String tableName) {
        this.tableName = tableName;
    }

    /**
     * Returns whether the runtime should connect to Corfu during startup.
     *
     * @return {@code true} to connect on startup, {@code false} otherwise
     */
    public boolean isConnectOnStartup() {
        return connectOnStartup;
    }

    /**
     * Sets whether the runtime should connect to Corfu during startup.
     *
     * @param connectOnStartup {@code true} to connect on startup
     */
    public void setConnectOnStartup(boolean connectOnStartup) {
        this.connectOnStartup = connectOnStartup;
    }

    /**
     * Returns whether entry caching is enabled for the Corfu key-value table.
     *
     * @return {@code true} if entry caching is enabled, {@code false} otherwise
     */
    public boolean isCacheEntries() {
        return cacheEntries;
    }

    /**
     * Sets whether entry caching is enabled for the Corfu key-value table.
     *
     * @param cacheEntries {@code true} to enable entry caching
     */
    public void setCacheEntries(boolean cacheEntries) {
        this.cacheEntries = cacheEntries;
    }

    /**
     * Returns whether TLS is enabled for Corfu runtime connections.
     *
     * @return {@code true} if TLS is enabled, {@code false} otherwise
     */
    public boolean isTlsEnabled() {
        return tlsEnabled;
    }

    /**
     * Sets whether TLS is enabled for Corfu runtime connections.
     *
     * @param tlsEnabled {@code true} to enable TLS
     */
    public void setTlsEnabled(boolean tlsEnabled) {
        this.tlsEnabled = tlsEnabled;
    }

    /**
     * Returns the path to the TLS key store file.
     *
     * @return the key store file path, or {@code null} if unset
     */
    public String getKeyStore() {
        return keyStore;
    }

    /**
     * Sets the path to the TLS key store file.
     *
     * @param keyStore the key store file path
     */
    public void setKeyStore(String keyStore) {
        this.keyStore = keyStore;
    }

    /**
     * Returns the path to the TLS key store password file.
     *
     * @return the key store password file path, or {@code null} if unset
     */
    public String getKeyStorePasswordFile() {
        return keyStorePasswordFile;
    }

    /**
     * Sets the path to the TLS key store password file.
     *
     * @param keyStorePasswordFile the key store password file path
     */
    public void setKeyStorePasswordFile(String keyStorePasswordFile) {
        this.keyStorePasswordFile = keyStorePasswordFile;
    }

    /**
     * Returns the path to the TLS trust store file.
     *
     * @return the trust store file path, or {@code null} if unset
     */
    public String getTrustStore() {
        return trustStore;
    }

    /**
     * Sets the path to the TLS trust store file.
     *
     * @param trustStore the trust store file path
     */
    public void setTrustStore(String trustStore) {
        this.trustStore = trustStore;
    }

    /**
     * Returns the path to the TLS trust store password file.
     *
     * @return the trust store password file path, or {@code null} if unset
     */
    public String getTrustStorePasswordFile() {
        return trustStorePasswordFile;
    }

    /**
     * Sets the path to the TLS trust store password file.
     *
     * @param trustStorePasswordFile the trust store password file path
     */
    public void setTrustStorePasswordFile(String trustStorePasswordFile) {
        this.trustStorePasswordFile = trustStorePasswordFile;
    }
}
