package io.github.morphling.jpa.builder;

import io.github.morphling.jpa.core.QueryOrdering;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.CriteriaQuery;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;

/**
 * Adapter that applies a Spring Data {@link Sort} to a Criteria query.
 *
 * <p>Each {@link Sort.Order} property is resolved as a dotted path. When any
 * path traverses a collection, the data query groups by the root entity and orders
 * joined values by their minimum (ascending) or maximum (descending) per root.
 * This cannot be combined with a previously specified different grouping or
 * {@code HAVING} clause. Count queries never create sort joins and count distinct
 * roots for a collection sort. This specification contributes no predicate.</p>
 *
 * <p>Typically combined through {@link Specifications#orderBy(Sort)}; also usable
 * standalone as a regular {@link Specification}.</p>
 *
 * @param <T> the entity type of the specification
 * @author anyifei
 */
public final class SortSpecification<T> implements Specification<T> {

    private final Sort sort;

    private SortSpecification(Sort sort) {
        this.sort = sort;
    }

    public static <T> SortSpecification<T> of(Sort sort) {
        return new SortSpecification<>(sort);
    }

    @Override
    public Predicate toPredicate(Root<T> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        QueryOrdering.apply(root, query, cb, sort);
        return null;
    }
}
