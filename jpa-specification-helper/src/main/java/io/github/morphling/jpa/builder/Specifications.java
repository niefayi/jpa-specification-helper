package io.github.morphling.jpa.builder;

import io.github.morphling.jpa.SpecificationHelper;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.CriteriaQuery;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;
import java.util.Objects;

/**
 * Spring-style composable entry point for building {@link Specification}s.
 *
 * <p>Mirrors {@code Specification.where(...).and(...).or(...)} but accepts plain
 * condition POJOs (translated through a {@link SpecificationHelper}) as well as
 * hand-written {@link Specification}s. A {@code null} operand contributes no
 * predicate, even under {@code or} or {@code not}. A non-null condition POJO
 * with no effective filters still contributes a predicate that matches everything.</p>
 *
 * <p>With Spring Data JPA 4, {@code PredicateSpecification} operands are also
 * accepted. Pass a typed variable to {@code where}, since it does not declare
 * a two-argument functional overload. For {@code and} and {@code or}, use a
 * typed null or {@code (Object) null}: Spring Data's two overloads make a bare
 * null ambiguous.</p>
 *
 * <pre>
 * Specification&lt;User&gt; spec = Specifications.&lt;User&gt;where(userCond)
 *         .and(otherCond)
 *         .or(Specification.not(existing))
 *         .orderBy(Sort.by(Sort.Direction.DESC, "age"))
 *         .build();
 * </pre>
 *
 * <p>Chained calls do not modify the original instance. The result is a
 * {@link Specification} usable directly with {@code JpaSpecificationExecutor}.</p>
 *
 * @param <T> the entity type of the built specification
 * @author anyifei
 */
public final class Specifications<T> implements PredicateSpecificationSupport<T> {

    private final SpecificationHelper helper;
    private final Specification<T> delegate;

    private Specifications(SpecificationHelper helper, Specification<T> delegate) {
        this.helper = Objects.requireNonNull(helper, "helper");
        this.delegate = delegate;
    }

    /**
     * Starts a composition from a condition object (or a {@link Specification}).
     */
    public static <T> Specifications<T> where(Object condition) {
        return where(condition, SpecificationHelper.DEFAULT);
    }

    /**
     * Starts a composition from a condition object, using the given helper.
     */
    public static <T> Specifications<T> where(Object condition, SpecificationHelper helper) {
        return where(toSpec(condition, Objects.requireNonNull(helper, "helper")), helper);
    }

    /**
     * Starts a composition from a hand-written specification.
     */
    public static <T> Specifications<T> where(Specification<T> spec) {
        return where(spec, SpecificationHelper.DEFAULT);
    }

    /**
     * Starts a composition from a hand-written specification, using the given helper.
     */
    public static <T> Specifications<T> where(Specification<T> spec, SpecificationHelper helper) {
        return new Specifications<>(helper, spec != null ? spec : (root, query, cb) -> null);
    }

    @Override
    public Specifications<T> and(Object condition) {
        return and(toSpec(condition, helper));
    }

    @Override
    public Specifications<T> and(Specification<T> other) {
        return other == null ? this : new Specifications<>(helper, delegate.and(other));
    }

    @Override
    public Specifications<T> or(Object condition) {
        return or(toSpec(condition, helper));
    }

    @Override
    public Specifications<T> or(Specification<T> other) {
        return other == null ? this : new Specifications<>(helper, delegate.or(other));
    }

    public Specifications<T> not() {
        Specification<T> operand = delegate;
        return new Specifications<>(helper, (root, query, cb) -> {
            Predicate predicate = operand.toPredicate(root, query, cb);
            return predicate != null ? cb.not(predicate) : null;
        });
    }

    /**
     * Applies a Spring Data {@link Sort} to the query.
     */
    public Specifications<T> orderBy(Sort sort) {
        return new Specifications<>(helper, delegate.and(SortSpecification.of(sort)));
    }

    /**
     * The composed {@link Specification} (never {@code null}).
     */
    public Specification<T> build() {
        return delegate;
    }

    @Override
    public Predicate toPredicate(Root<T> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        return delegate.toPredicate(root, query, cb);
    }

    @SuppressWarnings("unchecked")
    private static <T> Specification<T> toSpec(Object condition, SpecificationHelper helper) {
        if (condition == null) {
            return null;
        }
        if (condition instanceof Specification) {
            return (Specification<T>) condition;
        }
        Specification<T> adapted = PredicateSpecificationSupport.adapt(condition);
        return adapted != null ? adapted : helper.buildSpecification(condition);
    }
}
