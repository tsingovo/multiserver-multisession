package com.wiyuka.multiserver.test;

import java.lang.ref.Reference;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/** 从根对象按引用做广度优先搜索，找出还拿着目标对象的最短路径。 */
final class ReferencePaths {
    private record Step(Object owner, String field) {}

    private final Map<Object, Step> parents = new IdentityHashMap<>();
    private final Queue<Object> queue = new ArrayDeque<>();
    private final Set<Class<?>> scannedStatics = new HashSet<>();
    private final Set<Object> remaining = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Object, String> found = new IdentityHashMap<>();

    static Map<Object, String> find(Collection<?> roots, Collection<?> targets) {
        ReferencePaths search = new ReferencePaths();
        search.remaining.addAll(targets);
        for (Object root : roots) search.visit(root, null, "root");
        while (!search.queue.isEmpty() && !search.remaining.isEmpty()) search.expand(search.queue.remove());
        Map<Object, String> result = new LinkedHashMap<>();
        for (Object target : targets) result.put(target, search.found.getOrDefault(target, "no strong path found"));
        return result;
    }

    private void visit(Object value, Object owner, String field) {
        if (value == null || skip(value) || parents.containsKey(value)) return;
        parents.put(value, new Step(owner, field));
        if (remaining.remove(value)) {
            found.put(value, describe(value));
            return;
        }
        queue.add(value);
    }

    private static boolean skip(Object value) {
        return value instanceof String || value instanceof Number
                || value.getClass().isArray() && value.getClass().getComponentType().isPrimitive();
    }

    private void expand(Object value) {
        // 不展开 Class：读未初始化类的静态字段会触发初始化，可能弄崩 JVM
        if (value instanceof Class<?>) return;
        Class<?> type = value.getClass();
        if (type.isArray()) {
            for (int i = 0, n = Array.getLength(value); i < n; i++) visit(Array.get(value, i), value, "[]");
            return;
        }
        // Reference 本身的字段不算强引用，子类字段才算，比如 WeakHashMap 条目的 value
        for (Class<?> current = type; current != null && current != Object.class && current != Reference.class;
                current = current.getSuperclass()) {
            scan(value, current);
        }
    }

    private void scan(Object value, Class<?> type) {
        boolean firstScan = scannedStatics.add(type);
        for (Field field : type.getDeclaredFields()) {
            boolean isStatic = Modifier.isStatic(field.getModifiers());
            if (field.getType().isPrimitive() || isStatic && !firstScan || !field.trySetAccessible()) continue;
            try {
                visit(field.get(isStatic ? null : value), value, type.getSimpleName() + "." + field.getName());
            } catch (IllegalAccessException | RuntimeException ignored) {
            }
        }
    }

    private String describe(Object value) {
        List<String> path = new ArrayList<>();
        for (Object current = value; current != null; ) {
            Step step = parents.get(current);
            if (step == null) break;
            path.addFirst(step.field());
            current = step.owner();
        }
        return String.join(" -> ", path);
    }
}
