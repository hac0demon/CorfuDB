package org.corfudb.springboot.kv;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.aot.hint.annotation.Reflective;

/**
 * Marks a type for GraalVM native-image reflection registration.
 *
 * <p>Types annotated with {@code @RegisterForReflection} can be inspected at build time or
 * during Spring AOT processing so their constructors, methods, and fields remain accessible
 * under native-image compilation.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Reflective(RegisterForReflectionProcessor.class)
public @interface RegisterForReflection {

    /**
     * Additional target classes to register for reflection alongside the annotated type.
     *
     * @return additional classes requiring reflection hints
     */
    Class<?>[] targets() default {};

    /**
     * Controls whether constructors of the target type should be registered.
     *
     * @return {@code true} to register constructors
     */
    boolean constructors() default true;

    /**
     * Controls whether methods of the target type should be registered.
     *
     * @return {@code true} to register methods
     */
    boolean methods() default true;

    /**
     * Controls whether fields of the target type should be registered.
     *
     * @return {@code true} to register fields
     */
    boolean fields() default true;
}
