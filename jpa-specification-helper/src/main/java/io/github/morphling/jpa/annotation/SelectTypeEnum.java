package io.github.morphling.jpa.annotation;

import io.github.morphling.jpa.SelectPredicateResolver;

import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.From;
import javax.persistence.criteria.Predicate;
import java.lang.reflect.Array;
import java.util.Collection;
import java.util.List;

/**
 * Built-in query types supported by the {@code @Select} annotation.
 *
 * <p>Only common SQL operators are kept here. Business-specific operators
 * (such as date-range filtering by day / month) are injected as extension
 * {@link SelectPredicateResolver}s — see {@code io.github.morphling.jpa.extension}.</p>
 *
 * <p>Each constant is one {@link SelectPredicateResolver} strategy: it self-contains
 * how to translate a field and its value into a predicate, following the
 * open/closed principle.</p>
 *
 * @author anyifei
 */
public enum SelectTypeEnum implements SelectPredicateResolver {

    EQ {
        @Override
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.equal(from.get(fieldName), fieldObject);
        }
    },
    LIKE {
        @Override
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.like(from.get(fieldName), PERCENT + fieldObject + PERCENT);
        }
    },
    L_LIKE {
        @Override
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.like(from.get(fieldName), PERCENT + fieldObject);
        }
    },
    R_LIKE {
        @Override
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.like(from.get(fieldName), fieldObject + PERCENT);
        }
    },
    LT {
        // JPA Criteria lessThan requires a Comparable; the value arrives as Object,
        // so it can only be used as a raw type.
        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.lessThan(from.get(fieldName), (Comparable) fieldObject);
        }
    },
    LTE {
        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.lessThanOrEqualTo(from.get(fieldName), (Comparable) fieldObject);
        }
    },
    NE {
        @Override
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.notEqual(from.get(fieldName), fieldObject);
        }
    },
    GT {
        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.greaterThan(from.get(fieldName), (Comparable) fieldObject);
        }
    },
    GTE {
        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.greaterThanOrEqualTo(from.get(fieldName), (Comparable) fieldObject);
        }
    },
    IN {
        @Override
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return from.get(fieldName).in(toValues(fieldObject));
        }
    },
    NOT_IN {
        @Override
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return from.get(fieldName).in(toValues(fieldObject)).not();
        }
    },
    BETWEEN {
        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            if (!(fieldObject instanceof List)) {
                throw new IllegalArgumentException("BETWEEN value must be a List");
            }
            List<?> endpoints = (List<?>) fieldObject;
            if (endpoints.size() != 2) {
                throw new IllegalArgumentException("BETWEEN requires exactly two endpoints");
            }
            Object lower = endpoints.get(0);
            Object upper = endpoints.get(1);
            if (!(lower instanceof Comparable) || !(upper instanceof Comparable)) {
                throw new IllegalArgumentException("BETWEEN endpoints must be non-null and Comparable");
            }
            return cb.between(from.get(fieldName), (Comparable) lower, (Comparable) upper);
        }
    },
    IS_NULL {
        @Override
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.isNull(from.get(fieldName));
        }
    },
    NOT_NULL {
        @Override
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.isNotNull(from.get(fieldName));
        }
    },
    IGNORE {
        @Override
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return null;
        }
    };

    private static final String PERCENT = "%";

    private static Object[] toValues(Object fieldObject) {
        if (fieldObject instanceof Collection) {
            return ((Collection<?>) fieldObject).toArray();
        }
        if (fieldObject instanceof Object[]) {
            return (Object[]) fieldObject;
        }
        if (fieldObject != null && fieldObject.getClass().isArray()) {
            Object[] values = new Object[Array.getLength(fieldObject)];
            for (int i = 0; i < values.length; i++) {
                values[i] = Array.get(fieldObject, i);
            }
            return values;
        }
        return new Object[]{fieldObject};
    }
}
