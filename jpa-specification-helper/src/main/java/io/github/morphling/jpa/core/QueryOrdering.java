package io.github.morphling.jpa.core;

import org.springframework.data.domain.Sort;

import javax.persistence.OneToOne;
import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.CriteriaQuery;
import javax.persistence.criteria.Expression;
import javax.persistence.criteria.From;
import javax.persistence.criteria.Join;
import javax.persistence.criteria.Order;
import javax.persistence.criteria.Path;
import javax.persistence.criteria.Root;
import javax.persistence.metamodel.Attribute;
import javax.persistence.metamodel.ManagedType;
import javax.persistence.metamodel.SingularAttribute;
import java.lang.reflect.AnnotatedElement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Shared Criteria ordering for the annotation pipeline and the Spring Data Sort adapter. */
public final class QueryOrdering {

    private QueryOrdering() {
    }

    /** Applies a Spring Data sort without adding a predicate. */
    public static void apply(Root<?> root, CriteriaQuery<?> query, CriteriaBuilder cb, Sort sort) {
        if (query != null && sort != null && sort.isSorted()) {
            apply(root, query, cb, sort, Function.identity(), null, null);
        }
    }

    static <T> void apply(SpecificationContext context, List<T> entries, Function<T, Sort.Order> orderOf) {
        apply(context.getRoot(), context.getQuery(), context.getCriteriaBuilder(), entries, orderOf,
                context.getJoinCache(), context.getOrders());
    }

    private static <T> void apply(Root<?> root, CriteriaQuery<?> query, CriteriaBuilder cb,
                                  Iterable<T> entries, Function<T, Sort.Order> orderOf,
                                  Map<String, Join<?, ?>> joinCache, List<Order> orders) {
        boolean pluralSort = false;
        for (T entry : entries) {
            if (JoinResolver.hasPluralJoin(root, orderOf.apply(entry).getProperty())) {
                pluralSort = true;
                break;
            }
        }

        boolean count = isCountQuery(query);
        if (count && !pluralSort) {
            return;
        }
        List<Expression<?>> grouping = query.getGroupList();
        boolean groupedByRoot = groupsByRoot(root, grouping);
        if (pluralSort && ((!grouping.isEmpty() && !groupedByRoot) || query.getGroupRestriction() != null)) {
            throw new IllegalStateException(
                    "Sorting across a collection requires grouping by the root entity without HAVING");
        }
        if (count) {
            // Count all matching roots in one group, even when a filter joins a collection.
            if (groupedByRoot) {
                query.groupBy(Collections.emptyList());
            }
            query.distinct(true);
            return;
        }
        if (pluralSort) {
            if (!groupedByRoot || isRootExpression(root, grouping)) {
                query.groupBy(rootGrouping(root));
                groupedByRoot = true;
            }
            // The groups are already unique. DISTINCT can disallow ordering by unselected aggregates.
            query.distinct(false);
        }

        Map<String, Join<?, ?>> joins = joinCache != null ? joinCache : new HashMap<>();
        List<Order> result = orders != null ? orders : new ArrayList<>();
        for (T entry : entries) {
            Sort.Order order = orderOf.apply(entry);
            String path = order.getProperty();
            From<?, ?> from = JoinResolver.resolve(root, joins, path, null);
            result.add(toOrder(cb, from, JoinResolver.lastSegment(path), order.isAscending(),
                    groupedByRoot && from != root));
        }
        query.orderBy(result);
    }

    private static <Y extends Comparable<? super Y>> Order toOrder(CriteriaBuilder cb, From<?, ?> from,
                                                                   String leaf, boolean ascending, boolean aggregate) {
        Expression<Y> value = from.get(leaf);
        if (aggregate) {
            value = ascending ? cb.least(value) : cb.greatest(value);
        }
        return ascending ? cb.asc(value) : cb.desc(value);
    }

    static boolean isCountQuery(CriteriaQuery<?> query) {
        Class<?> resultType = query.getResultType();
        return resultType == Long.class || resultType == long.class;
    }

    static boolean groupsByRoot(Root<?> root, List<Expression<?>> grouping) {
        if (grouping.isEmpty()) {
            return false;
        }
        if (isRootExpression(root, grouping)) {
            return true;
        }
        List<Expression<?>> expected = rootGrouping(root);
        if (grouping.size() != expected.size()) {
            return false;
        }
        for (Expression<?> path : expected) {
            if (!containsPath(grouping, path)) {
                return false;
            }
        }
        return true;
    }

    private static boolean containsPath(List<Expression<?>> grouping, Expression<?> path) {
        for (Expression<?> group : grouping) {
            if (samePath(group, path)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isRootExpression(Root<?> root, List<Expression<?>> grouping) {
        return grouping.size() == 1 && grouping.get(0) == root;
    }

    private static boolean samePath(Expression<?> first, Expression<?> second) {
        if (first == second) {
            return true;
        }
        if (!(first instanceof Path<?>) || !(second instanceof Path<?>) || first instanceof From<?, ?>) {
            return false;
        }
        Path<?> firstPath = (Path<?>) first;
        Path<?> secondPath = (Path<?>) second;
        return firstPath.getParentPath() != null && secondPath.getParentPath() != null
                && firstPath.getModel().equals(secondPath.getModel())
                && samePath(firstPath.getParentPath(), secondPath.getParentPath());
    }

    private static List<Expression<?>> rootGrouping(Root<?> root) {
        // Some providers expand GROUP BY root to only its identifier, not every selected column.
        List<Expression<?>> grouping = new ArrayList<>();
        addGroupingPaths(root, root.getModel(), grouping);
        return grouping;
    }

    private static void addGroupingPaths(Path<?> parent, ManagedType<?> type, List<Expression<?>> grouping) {
        for (SingularAttribute<?, ?> attribute : type.getSingularAttributes()) {
            if (isInverseOneToOne(attribute)) {
                continue;
            }
            Path<?> path = parent.get(attribute.getName());
            if (attribute.getPersistentAttributeType() == Attribute.PersistentAttributeType.EMBEDDED) {
                addGroupingPaths(path, (ManagedType<?>) attribute.getType(), grouping);
            } else {
                grouping.add(path);
            }
        }
    }

    private static boolean isInverseOneToOne(SingularAttribute<?, ?> attribute) {
        if (attribute.getPersistentAttributeType() != Attribute.PersistentAttributeType.ONE_TO_ONE
                || !(attribute.getJavaMember() instanceof AnnotatedElement)) {
            return false;
        }
        OneToOne mapping = ((AnnotatedElement) attribute.getJavaMember()).getAnnotation(OneToOne.class);
        // The inverse side contributes no foreign-key columns to the root selection.
        return mapping != null && !mapping.mappedBy().isEmpty();
    }
}
