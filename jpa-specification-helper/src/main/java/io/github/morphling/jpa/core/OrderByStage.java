package io.github.morphling.jpa.core;

import io.github.morphling.jpa.annotation.ConditionGroup;
import io.github.morphling.jpa.annotation.OrderBy;
import io.github.morphling.jpa.annotation.OrderDirection;
import io.github.morphling.jpa.util.CollectionUtils;
import io.github.morphling.jpa.util.ReflectionUtil;
import org.springframework.data.domain.Sort;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ordering stage.
 *
 * <p>Scans the root condition object for {@link OrderBy} fields (recursing into
 * {@code @ConditionGroup} nested classes) and applies the collected orderings to
 * the query via {@code query.orderBy(...)}. A field participates only when its
 * value is non-null. Multiple orderings are applied by {@code priority} (lower
 * first), then by declaration order. When any path traverses a collection, the
 * query groups by the root entity and orders joined values by their minimum
 * (ascending) or maximum (descending) per root. This cannot be combined with
 * a previously specified different grouping or {@code HAVING} clause.
 * Count queries never create sort joins and count distinct roots for a
 * collection sort.</p>
 *
 * <p>Enable with {@code SpecificationHelper.builder().orderBy(true).build()} or
 * add {@code new OrderByStage()} to a custom pipeline.</p>
 *
 * @author anyifei
 */
public final class OrderByStage implements SpecificationStage {

    private static final ConcurrentHashMap<String, List<Field>> FIELD_CACHE = new ConcurrentHashMap<>();

    @Override
    public void process(SpecificationContext context) {
        if (context.getQuery() == null) {
            return;
        }
        List<OrderByEntry> entries = new ArrayList<>();
        collect(context.getCondition(), entries);
        if (entries.isEmpty()) {
            return;
        }
        entries.sort(Comparator.comparingInt(OrderByEntry::getPriority));

        QueryOrdering.apply(context, entries, entry -> entry.order);
    }

    private void collect(Object condition, List<OrderByEntry> entries) {
        if (condition == null) {
            return;
        }
        for (Field field : fieldsOf(condition.getClass())) {
            Object value = readValue(field, condition);
            if (value == null) {
                continue;
            }
            if (isGroupField(field)) {
                collect(value, entries);
                continue;
            }
            OrderBy orderBy = field.getAnnotation(OrderBy.class);
            if (orderBy != null) {
                String path = orderBy.value().isEmpty() ? field.getName() : orderBy.value();
                Sort.Order order = orderBy.direction() == OrderDirection.DESC ? Sort.Order.desc(path) : Sort.Order.asc(path);
                entries.add(new OrderByEntry(order, orderBy.priority()));
            }
        }
    }

    private boolean isGroupField(Field field) {
        return field.getType().isAnnotationPresent(ConditionGroup.class);
    }

    private List<Field> fieldsOf(Class<?> conditionClass) {
        return CollectionUtils.computeIfAbsent(FIELD_CACHE, conditionClass.getName(),
                k -> ReflectionUtil.getFields(conditionClass));
    }

    private Object readValue(Field field, Object condition) {
        return ReflectionUtil.getField(field, condition);
    }

    private static final class OrderByEntry {
        private final Sort.Order order;
        private final int priority;

        private OrderByEntry(Sort.Order order, int priority) {
            this.order = order;
            this.priority = priority;
        }

        private int getPriority() {
            return priority;
        }
    }
}
