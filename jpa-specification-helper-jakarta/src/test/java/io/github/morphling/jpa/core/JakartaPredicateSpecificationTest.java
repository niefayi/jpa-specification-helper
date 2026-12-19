package io.github.morphling.jpa.core;

import io.github.morphling.jpa.builder.Specifications;
import io.github.morphling.jpa.test.entity.User;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.PredicateSpecification;
import org.springframework.data.jpa.domain.Specification;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JakartaPredicateSpecificationTest extends AbstractJpaTest {

    @BeforeAll
    void seed() {
        tx(em -> {
            em.persist(new User("Alice", 30, 1, null, null, null));
            em.persist(new User("Bob", 25, 1, null, null, null));
            em.persist(new User("Charlie", 35, 1, null, null, null));
        });
    }

    @Test
    void where_shouldFilterWithTypedAndObjectOperands() {
        PredicateSpecification<User> alice = byName("Alice");
        Object bob = byName("Bob");
        assertEquals(Set.of("Alice"), query(Specifications.<User>where(alice)));
        assertEquals(Set.of("Bob"), query(Specifications.<User>where(bob)));
    }

    @Test
    void typedAndOr_shouldFilterAndRemainFluent() {
        PredicateSpecification<User> alice = byName("Alice");
        PredicateSpecification<User> bob = byName("Bob");
        Specifications<User> filtered = Specifications.<User>where(null).and(alice);
        assertEquals(Set.of("Alice"), query(filtered));
        assertEquals(Set.of("Alice", "Bob"), query(filtered.or(bob).build()));
    }

    @Test
    void objectAndOr_shouldFilter() {
        Object alice = byName("Alice");
        Object bob = byName("Bob");
        Specifications<User> filtered = Specifications.<User>where(null).and(alice);
        assertEquals(Set.of("Alice"), query(filtered));
        assertEquals(Set.of("Alice", "Bob"), query(filtered.or(bob).build()));
    }

    @Test
    void typedNullAndOr_shouldLeaveTheCurrentFilterUnchanged() {
        PredicateSpecification<User> missing = null;
        assertEquals(Set.of("Alice"), query(Specifications.<User>where(byName("Alice"))
                .and(missing).or(missing).build()));
    }

    private static PredicateSpecification<User> byName(String name) {
        return (from, cb) -> cb.equal(from.get("name"), name);
    }

    private Set<String> query(Specification<User> spec) {
        return names(findAll(User.class, spec));
    }
}
