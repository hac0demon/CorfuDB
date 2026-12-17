# spring-boot-data-kv

Spring Boot auto-configuration and GraalVM Native Image–ready key-value template backed by CorfuDB.

## Overview

`spring-boot-data-kv` integrates CorfuDB's distributed, strongly consistent `PersistentCorfuTable` into Spring Boot applications through an idiomatic key-value abstraction:

- **`CorfuKVOperations<K, V>`**: Key-value contract offering `put`, `get`, typed `get(key, Class<T>)`, `find`, `delete`, `containsKey`, `keys`, `size`, `clear`, and `executeInTransaction`.
- **`CorfuKVTemplate<K, V>`**: Default `CorfuKVOperations` implementation backed by `ICorfuTable<String, String>` storing Base64-encoded keys and values, opened via `CorfuRuntime.getObjectsView().build()`.
- **`CorfuKVEntry<V>`**: Optional `@RegisterForReflection` metadata wrapper carrying `key`, `value`, and `updatedAtEpochMillis`.
- **`CorfuKVProperties`**: Externalized `@ConfigurationProperties(prefix = "corfu.kv")` settings for endpoints, stream naming, caching, startup connection, and TLS.
- **`CorfuKVAutoConfiguration`**: Spring Boot `@AutoConfiguration` registering `CorfuRuntime` and `CorfuKVTemplate<String, Object>` beans when `CorfuRuntime` and `PersistentCorfuTable` are on the classpath.
- **`CorfuKVRuntimeHints`** and **`@RegisterForReflection`**: Spring AOT `RuntimeHintsRegistrar` and reflection annotation for zero-configuration GraalVM native builds.

## Maven Dependency

Add `spring-boot-data-kv` to your Spring Boot application `pom.xml`:

```xml
<dependency>
    <groupId>org.corfudb</groupId>
    <artifactId>spring-boot-data-kv</artifactId>
    <version>0.9.2.0-SNAPSHOT</version>
</dependency>
```

## Configuration Properties

Configure the CorfuDB client in `application.properties` or `application.yml`. By default, `CorfuKVAutoConfiguration` targets `localhost:9000` with lazy connection (`connect-on-startup=false`):

```properties
corfu.kv.enabled=true
corfu.kv.endpoints=localhost:9000
corfu.kv.namespace=default
corfu.kv.table-name=kv-store
corfu.kv.connect-on-startup=false
corfu.kv.cache-entries=true

# Optional TLS configuration
corfu.kv.tls-enabled=false
corfu.kv.key-store=/path/to/keystore.jks
corfu.kv.key-store-password-file=/path/to/keystore.pass
corfu.kv.trust-store=/path/to/truststore.jks
corfu.kv.trust-store-password-file=/path/to/truststore.pass
```

| Property | Default | Description |
| --- | --- | --- |
| `corfu.kv.enabled` | `true` | Enables or disables `CorfuKVAutoConfiguration`. |
| `corfu.kv.endpoints` | `localhost:9000` | Comma-separated list of CorfuDB layout endpoints (`host:port`). |
| `corfu.kv.namespace` | `default` | Logical namespace prefix used to derive the stream name (`<namespace>$<table-name>`). |
| `corfu.kv.table-name` | `kv-store` | Corfu table name within the configured namespace. |
| `corfu.kv.connect-on-startup` | `false` | Connects the auto-configured `CorfuRuntime` immediately on startup when `true`. |
| `corfu.kv.cache-entries` | `true` | Opens the backing table with `ObjectOpenOption.CACHE` (`true`) or `ObjectOpenOption.NO_CACHE` (`false`). |
| `corfu.kv.tls-enabled` | `false` | Enables TLS for CorfuDB client-server communication. |
| `corfu.kv.key-store` | `null` | Path to the client TLS keystore file. |
| `corfu.kv.key-store-password-file` | `null` | Path to the file containing the keystore password. |
| `corfu.kv.trust-store` | `null` | Path to the TLS truststore file. |
| `corfu.kv.trust-store-password-file` | `null` | Path to the file containing the truststore password. |

## Usage

Annotate custom value POJOs with `@RegisterForReflection` so Gson and Spring AOT retain constructor, method, and field access in native images:

```java
package com.example.kv;

import org.corfudb.springboot.kv.RegisterForReflection;

@RegisterForReflection
public class SessionState {

    private String userId;
    private long expiresAtEpochMillis;

    public SessionState() {
    }

    public SessionState(String userId, long expiresAtEpochMillis) {
        this.userId = userId;
        this.expiresAtEpochMillis = expiresAtEpochMillis;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public long getExpiresAtEpochMillis() {
        return expiresAtEpochMillis;
    }

    public void setExpiresAtEpochMillis(long expiresAtEpochMillis) {
        this.expiresAtEpochMillis = expiresAtEpochMillis;
    }
}
```

Inject `CorfuKVOperations<String, Object>` (or `CorfuKVTemplate`) into a Spring service and pass explicit `Class<T>` tokens on reads:

```java
package com.example.kv;

import java.util.Optional;
import org.corfudb.springboot.kv.CorfuKVOperations;
import org.springframework.stereotype.Service;

@Service
public class SessionService {

    private final CorfuKVOperations<String, Object> kvOperations;

    public SessionService(CorfuKVOperations<String, Object> kvOperations) {
        this.kvOperations = kvOperations;
    }

    public void saveSession(String sessionId, SessionState state) {
        kvOperations.executeInTransaction(() -> {
            kvOperations.put(sessionId, state);
            return null;
        });
    }

    public Optional<SessionState> loadSession(String sessionId) {
        if (!kvOperations.containsKey(sessionId)) {
            return Optional.empty();
        }
        return Optional.ofNullable(kvOperations.get(sessionId, SessionState.class));
    }
}
```

For dedicated typed or string-only tables, instantiate `CorfuKVTemplate` directly or use `CorfuKVTemplate.createStringTemplate(runtime, "app", "settings")`.

## GraalVM Native Image

### Native-Safe Serialization Architecture

CorfuDB's default `JsonSerializer` relies on runtime `Class.forName(...)` lookup of class names embedded in serialized payloads, which throws `UnsupportedOperationException` inside a GraalVM Native Image. `CorfuKVTemplate` eliminates dynamic classloading altogether:

1. **Primitive Corfu Table**: Opens `PersistentCorfuTable<String, String>` via `PersistentCorfuTable.<String, String>getTypeToken()` and `Serializers.PRIMITIVE`, keeping Corfu's SMR log layer completely free of reflection-based serializers.
2. **ASCII-Safe Key Encoding**: Encodes UTF-8 key bytes (raw UTF-8 for `String` keys, Gson JSON UTF-8 for other key types) using URL-safe Base64 without padding, guaranteeing pure ASCII keys in `PersistentCorfuTable<String, String>`.
3. **Explicit `Class<T>` Deserialization**: Encodes keys and values as URL-safe Base64 ASCII strings (UTF-8 text for `String`, raw bytes for `byte[]`, Gson UTF-8 JSON for other types) and deserializes with the caller's explicit `Class<T>` token via `get(key, targetType)`—never `Class.forName`. Untyped reads (`get(key)`, `find(key)`) return Gson's generic JSON model, where integral numbers are narrowed to `Long`. On `String`- and `byte[]`-valued templates an explicit `Object.class` target returns the stored text unchanged instead of re-parsing it as JSON.

### Built-in Reachability Metadata and Spring AOT Hints

`spring-boot-data-kv` ships both static GraalVM metadata and Spring AOT hints:

- **GraalVM Reachability Metadata**:
  - `META-INF/native-image/org.corfudb/spring-boot-data-kv/native-image.properties`
  - `META-INF/native-image/org.corfudb/spring-boot-data-kv/reflect-config.json`
- **Spring AOT `CorfuKVRuntimeHints`**: Imported automatically by `CorfuKVAutoConfiguration` via `@ImportRuntimeHints(CorfuKVRuntimeHints.class)`. It registers full constructor, method, and declared-field reflection hints for `CorfuKVProperties`, `CorfuKVEntry`, `CorfuKVTemplate`, `CorfuKVOperations`, `RegisterForReflection`, `PersistentCorfuTable`, and `ImmutableCorfuTable`, along with resource pattern `META-INF/native-image/org.corfudb/spring-boot-data-kv/*`.
- **`@RegisterForReflection`**: Meta-annotated with Spring's `@Reflective` so any application model class annotated with `@RegisterForReflection` is automatically discovered during Spring AOT processing.

### Building a GraalVM Native Image

1. Compile `spring-boot-data-kv` and its CorfuDB dependencies from the repository root:

```bash
./mvnw -q -pl spring-boot-data-kv -am -DskipTests compile
```

2. Ensure a GraalVM JDK with `native-image` is active (`JAVA_HOME` pointing to GraalVM) and build your Spring Boot application using the Spring Boot parent / `native-maven-plugin` `-Pnative` profile:

```bash
./mvnw -Pnative native:compile
```

3. Run the compiled native binary against a CorfuDB server listening on `localhost:9000`:

```bash
./target/<your-app-name> --corfu.kv.endpoints=localhost:9000 --corfu.kv.connect-on-startup=true
```
