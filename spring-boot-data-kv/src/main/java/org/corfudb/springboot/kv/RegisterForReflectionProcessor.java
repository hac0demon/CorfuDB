package org.corfudb.springboot.kv;

import java.lang.reflect.AnnotatedElement;
import java.util.ArrayList;
import java.util.List;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.ReflectionHints;
import org.springframework.aot.hint.annotation.ReflectiveProcessor;

/**
 * Spring AOT {@link ReflectiveProcessor} for {@link RegisterForReflection}.
 *
 * <p>Registers constructors, methods, and declared fields according to the annotation attributes
 * for both the annotated class and any additional {@link RegisterForReflection#targets()} classes.
 */
public class RegisterForReflectionProcessor implements ReflectiveProcessor {

    @Override
    public void registerReflectionHints(ReflectionHints hints, AnnotatedElement element) {
        if (hints == null || element == null) {
            return;
        }
        RegisterForReflection annotation = element.getAnnotation(RegisterForReflection.class);
        MemberCategory[] categories = resolveCategories(annotation);
        if (element instanceof Class<?>) {
            hints.registerType((Class<?>) element, categories);
        }
        if (annotation != null) {
            for (Class<?> target : annotation.targets()) {
                hints.registerType(target, categories);
            }
        }
    }

    private MemberCategory[] resolveCategories(RegisterForReflection annotation) {
        boolean constructors = annotation == null || annotation.constructors();
        boolean methods = annotation == null || annotation.methods();
        boolean fields = annotation == null || annotation.fields();

        List<MemberCategory> categories = new ArrayList<>(5);
        if (constructors) {
            categories.add(MemberCategory.INVOKE_DECLARED_CONSTRUCTORS);
            categories.add(MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS);
        }
        if (methods) {
            categories.add(MemberCategory.INVOKE_DECLARED_METHODS);
            categories.add(MemberCategory.INVOKE_PUBLIC_METHODS);
        }
        if (fields) {
            categories.add(MemberCategory.DECLARED_FIELDS);
        }
        return categories.toArray(new MemberCategory[0]);
    }
}
