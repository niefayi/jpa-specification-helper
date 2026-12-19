package io.github.morphling.jpa.core;

import io.github.morphling.jpa.SpecificationHelper;
import io.github.morphling.jpa.annotation.OrderBy;
import io.github.morphling.jpa.annotation.OrderDirection;
import io.github.morphling.jpa.annotation.Select;
import io.github.morphling.jpa.annotation.SelectTypeEnum;
import io.github.morphling.jpa.builder.Specifications;
import io.github.morphling.jpa.test.entity.Address;
import io.github.morphling.jpa.test.entity.Dept;
import io.github.morphling.jpa.test.entity.Role;
import io.github.morphling.jpa.test.entity.User;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;

import javax.persistence.EntityManager;
import javax.persistence.criteria.JoinType;
import java.util.Arrays;
import java.util.List;

import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SpecificationRepositoryIntegrationTest extends AbstractJpaTest {

    static class ActiveUsers {
        @Select(type = SelectTypeEnum.EQ)
        private final Integer status = 1;
    }

    static final class ActiveUsersByRole extends ActiveUsers {
        @OrderBy(value = "roles.name", direction = OrderDirection.DESC, priority = 1)
        private final Boolean sortByRoleName = true;

        @OrderBy("roles.code")
        private final Boolean sortByRoleCode = true;
    }

    static class FilteredActiveUsers extends ActiveUsers {
        @Select(value = "roles.code", type = SelectTypeEnum.IN, joinType = JoinType.INNER)
        private final List<String> includedRoleCodes = Arrays.asList("A", "B", "X", "Y", "Z");
    }

    static final class FilteredActiveUsersByDescendingRole extends FilteredActiveUsers {
        @OrderBy(value = "roles.code", direction = OrderDirection.DESC)
        private final Boolean sortByRole = true;
    }

    private static final Sort ASCENDING_ROLE_CODE_THEN_DESCENDING_NAME =
            Sort.by(Sort.Order.asc("roles.code"), Sort.Order.desc("roles.name"));

    @BeforeAll
    void seed() {
        tx(em -> {
            Dept accounting = new Dept("Accounting");
            Dept marketing = new Dept("Marketing");
            Dept sales = new Dept("Sales");
            em.persist(accounting);
            em.persist(marketing);
            em.persist(sales);
            persistUser(em, "Bob", 1, marketing, new Role("B", "M"), new Role("X", "Y"));
            persistUser(em, "Alice", 1, accounting, new Role("B", "N"), new Role("Y", "X"));
            persistUser(em, "Charlie", 1, sales, new Role("A", "A"), new Role("Z", "Z"));
            persistUser(em, "Diana", 0, sales, new Role("0", "0"));
            persistUser(em, "Eve", 1, accounting, new Role("C", "C"));
        });
    }

    @Test
    void annotationOrderBySortsEveryPageByMinimumAndIndependentSecondaryMaximum() {
        SpecificationHelper helper = SpecificationHelper.builder().orderBy(true).build();
        assertRepositoryResults(helper.buildSpecification(new ActiveUsersByRole()), "Charlie", "Bob", "Alice", "Eve");
    }

    @Test
    void annotationOrderBySortsFilteredPagesByMaximumWithExplicitDistinct() {
        SpecificationHelper helper = SpecificationHelper.builder().distinct(true).orderBy(true).build();
        assertRepositoryResults(helper.buildSpecification(new FilteredActiveUsersByDescendingRole()),
                "Charlie", "Alice", "Bob");
    }

    @Test
    void builderSortSortsEveryPageByMinimumAndIndependentSecondaryMaximumWithDefaultHelper() {
        Specification<User> specification = Specifications.<User>where(new ActiveUsers())
                .orderBy(ASCENDING_ROLE_CODE_THEN_DESCENDING_NAME)
                .build();
        assertRepositoryResults(specification, "Charlie", "Bob", "Alice", "Eve");
    }

    @Test
    void builderSortSortsEveryPageByMaximumWithoutDistinctStage() {
        SpecificationHelper helper = SpecificationHelper.builder().build();
        Specification<User> specification = Specifications.<User>where(new FilteredActiveUsers(), helper)
                .orderBy(Sort.by(Sort.Direction.DESC, "roles.code"))
                .build();
        assertRepositoryResults(specification, "Charlie", "Alice", "Bob");
    }

    @Test
    void builderSortGroupsNestedCollectionPathWithToOneAndRootTieBreakers() {
        Specification<User> specification = Specifications.<User>where(new ActiveUsers())
                .orderBy(Sort.by("dept.users.status", "dept.name", "name"))
                .build();
        assertRepositoryResults(specification, "Charlie", "Alice", "Eve", "Bob");
    }

    @Test
    void builderSortBeforeConditionKeepsRootGroupingAndDistinctCount() {
        Specification<User> active = (root, query, cb) -> cb.equal(root.get("status"), 1);
        Specification<User> specification = Specifications.where(active)
                .orderBy(ASCENDING_ROLE_CODE_THEN_DESCENDING_NAME)
                .and(new FilteredActiveUsers())
                .build();
        assertRepositoryResults(specification, "Charlie", "Bob", "Alice");
    }

    @Test
    void builderSortReplacesExistingRootGroupingForDataAndCount() {
        Specification<User> groupedByRoot = (root, query, cb) -> {
            query.groupBy(root);
            return null;
        };
        Specification<User> specification = Specifications.where(groupedByRoot)
                .orderBy(ASCENDING_ROLE_CODE_THEN_DESCENDING_NAME)
                .and(new FilteredActiveUsers())
                .build();
        assertRepositoryResults(specification, "Charlie", "Bob", "Alice");
    }

    @Test
    void collectionSortRejectsIncompatibleExistingGrouping() {
        Specification<User> groupedByStatus = (root, query, cb) -> {
            query.groupBy(root.get("status"));
            return null;
        };
        Specification<User> specification = Specifications.where(groupedByStatus)
                .orderBy(Sort.by("roles.code"))
                .build();
        EntityManager em = newEntityManager();
        try {
            SimpleJpaRepository<User, Long> repository = new SimpleJpaRepository<>(User.class, em);
            assertThrows(IllegalStateException.class, () -> repository.findAll(specification, PageRequest.of(0, 1)));
        } finally {
            em.close();
        }
    }

    private void assertRepositoryResults(Specification<User> specification, String... expectedNames) {
        EntityManager em = newEntityManager();
        try {
            SimpleJpaRepository<User, Long> repository = new SimpleJpaRepository<>(User.class, em);
            assertEquals(expectedNames.length, repository.count(specification));
            for (int i = 0; i < expectedNames.length; i++) {
                Page<User> page = repository.findAll(specification, PageRequest.of(i, 1));
                assertEquals(singletonList(expectedNames[i]), page.map(User::getName).getContent());
                assertEquals(expectedNames.length, page.getTotalElements());
                assertEquals(i + 1 < expectedNames.length, page.hasNext());
            }
            Page<User> pastEnd = repository.findAll(specification, PageRequest.of(expectedNames.length, 1));
            assertEquals(0, pastEnd.getNumberOfElements());
            assertEquals(expectedNames.length, pastEnd.getTotalElements());
        } finally {
            em.close();
        }
    }

    private static void persistUser(EntityManager em, String name, int status, Dept dept, Role... roles) {
        User user = new User(name, null, status, null, null, dept);
        user.setAddress(new Address(dept.getName(), name));
        for (Role role : roles) {
            em.persist(role);
            user.getRoles().add(role);
        }
        em.persist(user);
    }
}
