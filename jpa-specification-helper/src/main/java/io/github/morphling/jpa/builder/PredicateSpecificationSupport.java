package io.github.morphling.jpa.builder;

import org.springframework.data.jpa.domain.Specification;

/** Spring Data JPA 2 has no predicate-only specification type. */
interface PredicateSpecificationSupport<T> extends Specification<T> {

    Specifications<T> and(Object condition);

    Specifications<T> or(Object condition);

    static <T> Specification<T> adapt(Object condition) {
        return null;
    }
}
