package io.github.morphling.jpa.core;

import io.github.morphling.jpa.SelectPredicateResolver;
import io.github.morphling.jpa.SpecificationHelper;
import io.github.morphling.jpa.annotation.Select;
import io.github.morphling.jpa.annotation.SelectTypeEnum;
import io.github.morphling.jpa.test.condition.UserCondition;
import io.github.morphling.jpa.test.entity.Dept;
import io.github.morphling.jpa.test.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;

import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.From;
import javax.persistence.criteria.JoinType;
import javax.persistence.criteria.Predicate;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies the {@link AbstractConditionProcessor} template-method hooks.
 */
public class AbstractConditionProcessorTemplateTest extends AbstractJpaTest {

    /**
     * Processor that only processes fields named {@code name} (via the
     * {@code shouldProcessField} hook), so {@code ageGte} conditions are ignored.
     */
    static final class NameOnlyProcessor extends AbstractConditionProcessor {

        @Override
        protected boolean shouldProcessField(Field field, Object value) {
            return field.getName().equals("name");
        }
    }

    @BeforeEach
    void seed() {
        tx(em -> {
            em.createQuery("delete from User").executeUpdate();
            em.createQuery("delete from Dept").executeUpdate();
            Dept dept = new Dept("Engineering");
            em.persist(dept);
            Dept sales = new Dept("Sales");
            em.persist(sales);
            em.persist(new User("Alice", 30, 1, null, date("2020-06-15 10:00"), dept));
            em.persist(new User("Bob", 25, 0, "bob@x.com", date("2020-06-15 18:00"), sales));
            em.persist(new User("Charlie", 35, 1, null, date("2020-07-01 12:00"), null));
        });
    }

    @Test
    void shouldProcessFieldHook_shouldGateLeaves() {
        SpecificationPipeline pipeline = new SpecificationPipeline(
                Collections.singletonList(new NameOnlyProcessor()));
        SpecificationHelper helper = new SpecificationHelper(pipeline);

        UserCondition condition = new UserCondition();
        condition.setName("Alice");
        condition.setAgeGte(35); // ignored by the hook
        Specification<User> spec = helper.buildSpecification(condition);

        // ageGte=35 would exclude Alice (30) without the hook; the hook keeps only name
        assertEquals(Collections.singleton("Alice"), names(findAll(User.class, spec)));
    }

    @Test
    void ignore_shouldNotJoinAnOptionalAssociation() {
        Specification<User> spec = SpecificationHelper.DEFAULT.buildSpecification(new IgnoredDepartmentCondition());
        assertEquals(new HashSet<>(Arrays.asList("Alice", "Bob", "Charlie")), names(findAll(User.class, spec)));
    }

    @Test
    void customResolver_shouldOverrideIgnoreAndFilterOnTheJoin() {
        Specification<User> spec = SpecificationHelper.DEFAULT.buildSpecification(new CustomDepartmentCondition());
        assertEquals(Collections.singleton("Alice"), names(findAll(User.class, spec)));
    }

    static class IgnoredDepartmentCondition {
        @Select(value = "dept.name", type = SelectTypeEnum.IGNORE, joinType = JoinType.INNER)
        private final String department = "Engineering";
    }

    static class CustomDepartmentCondition {
        @Select(value = "dept.name", type = SelectTypeEnum.IGNORE, joinType = JoinType.INNER,
                resolver = DepartmentNameResolver.class)
        private final String department = "Engineering";
    }

    public static class DepartmentNameResolver implements SelectPredicateResolver {
        @Override
        public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
            return cb.equal(from.get(fieldName), fieldObject);
        }
    }
 }
