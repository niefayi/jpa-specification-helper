package io.github.morphling.jpa.builder;

import org.springframework.data.jpa.domain.PredicateSpecification;
import org.springframework.data.jpa.domain.Specification;

/** Keeps Spring Data's predicate-only overloads on the fluent composition path. */
interface PredicateSpecificationSupport<T> extends Specification<T> {

    Specifications<T> and(Object condition);

    Specifications<T> or(Object condition);

    @Override
    default Specifications<T> and(PredicateSpecification<T> other) {
        return and((Object) other);
    }

    @Override
    default Specifications<T> or(PredicateSpecification<T> other) {
        return or((Object) other);
    }

    static <T> Specification<T> adapt(Object condition) {
        if (condition instanceof PredicateSpecification<?> predicate) {
            @SuppressWarnings("unchecked")
            PredicateSpecification<T> typed = (PredicateSpecification<T>) predicate;
            return Specification.where(typed);
        }
        return null;
    }
}
