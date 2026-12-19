# jpa-specification-helper

**English** · [中文](README.zh-CN.md)

Annotation-driven dynamic JPA Specification builder.

Write a query once, reuse it everywhere. Define conditions declaratively on a plain
POJO, and this library turns it into a type-safe
`org.springframework.data.jpa.domain.Specification` for you.

The examples and behavior below describe the repository's **2.0.0 target**.
For the stable **1.3.1** line, see the [v1.3.1 documentation](https://github.com/niefayi/jpa-specification-helper/tree/v1.3.1).

## Run it

See [jpa-specification-helper-demo](https://github.com/niefayi/jpa-specification-helper-demo):
a runnable Spring Boot reference app — a filter page whose JSON drives the query,
with compile-time type-safe paths, join filtering and join-aware sorting.

## Why this library?

### 1. Writing a `Specification` by hand is painful

A typical Spring Data dynamic query needs a lot of ceremony:

```java
Specification<User> spec = (root, query, cb) -> {
    List<Predicate> predicates = new ArrayList<>();
    if (name != null) {
        predicates.add(cb.like(root.get("name"), "%" + name + "%"));
    }
    if (age != null) {
        predicates.add(cb.greaterThanOrEqualTo(root.get("age"), age));
    }
    // ... every field repeats the same null-check + predicate pattern
    return cb.and(predicates.toArray(new Predicate[0]));
};
```

- Field names are magic strings the compiler cannot check.
- Null-checking and predicate composition are manual, repetitive and easy to get wrong.
- Adding a condition means touching the query method again.

With this library, the same query is just an annotated POJO:

```java
public class UserCondition {
    @Select(type = SelectTypeEnum.LIKE) private String name;
    @Select(type = SelectTypeEnum.GTE) private Integer age;
}

Specification<User> spec = SpecificationHelper.DEFAULT.buildSpecification(condition);
```

### 2. Reuse the queries you have already built

The condition object *is* the reusable artifact:

- **One definition, many entry points** — the same condition drives list, count,
  export, etc., with zero duplicated logic.
- **Frontend → backend** — conditions are plain POJOs, so the JSON the frontend
  sends deserializes straight into them.
- **Compose & nest** — `@ConditionGroup` builds AND / OR trees out of conditions
  without writing a single predicate.
- **Extend** — plug in custom predicate operators via `@Select.resolver()` or add
  build steps through a custom `SpecificationPipeline`; no forking required.

### 3. Specifications are type-unsafe

`root.get("name")` is just a magic string — the compiler cannot tell whether
`"name"` exists on `User`, whether it matches the entity attribute's type, or
whether the value you compare it with is compatible. A typo like `"nem"` only
fails at query time (or silently matches nothing); a `LIKE` on a `Date` field
blows up at runtime too.

With `@EntityCondition(entity = User.class)` the same paths are validated against
the entity at **compile time**, and the generated `UserFields` constants make them
refactor-safe and IDE auto-completable:

```java
@EntityCondition(entity = User.class)
public class UserCondition {
    @Select(value = UserFields.name, type = SelectTypeEnum.LIKE)
    private String name;

    @Select(value = UserFields.dept.name, type = SelectTypeEnum.LIKE)
    private String deptName;
}
```

## Features

- One `@Select` annotation describes the query semantics; `SelectTypeEnum` covers all common operations
- Optional filters skip null values and empty collections; empty `IN` / `NOT_IN` arrays are also skipped
- `@ConditionGroup` nested classes express multi-condition `AND` / `OR` grouping, arbitrarily nested
- `@Select(value = "a.b.c")` dotted paths auto-join associations, with join caching
- **Ordering** — `@OrderBy` on a condition field (dotted path + direction + priority), or a Spring
  `Sort` via `Specifications.orderBy(Sort)`
- **Spring-style composition** — `Specifications.where(c).and(c).or(spec).not().build()` chains condition
  POJOs and hand-written `Specification`s and can omit null operands
- **Type-safe**: enable the bundled compile-time processor and bind a condition using
  `@EntityCondition(entity = ...)`. The processor checks `@Select` and `@OrderBy` paths and
  built-in operator types, and generates `<Entity>Fields` constants for IDE auto-completion.
  String paths and generated constants have the same runtime behavior.
- Dual variants: JPA 2 (`javax.persistence`) and JPA 3 (`jakarta.persistence`), sharing one source
- The application supplies JPA, a JPA provider, and Spring Data JPA.
- Field caching, performance friendly

## Quick Start

### Dependency

Pick one artifact in group `io.github.niefayi`. These are the dependency versions
used to compile and test each line, not a claim that every release of a Spring Boot
major version was tested.

| Line | Spring Boot | Artifact | JPA API (`provided`) | Java target | Spring Data JPA (`provided`) | Test stack |
| --- | --- | --- | --- | --- | --- | --- |
| 1.3.1 (stable), 2.0.0 (repository target) | 2 | `jpa-specification-helper` | `javax.persistence-api` 2.2 | 8 | 2.3.5.RELEASE | Hibernate 5.6.15.Final, H2 1.4.200 |
| 1.3.1 (stable; Jakarta 1.3.x line) | 3 | `jpa-specification-helper-jakarta` | `jakarta.persistence-api` 3.1.0 | 17 | 3.2.5 | Hibernate 6.4.4.Final, H2 2.2.224 |
| 2.0.0 (repository target) | 4 | `jpa-specification-helper-jakarta` | `jakarta.persistence-api` 3.2.0 | 17 | 4.1.1 | Hibernate 7.4.7.Final, H2 2.3.232 |

For example, a Spring Boot 3 application uses:

```xml
<dependency>
    <groupId>io.github.niefayi</groupId>
    <artifactId>jpa-specification-helper-jakarta</artifactId>
    <version>1.3.1</version>
</dependency>
```

For Spring Boot 2, use `jpa-specification-helper` instead. The Spring Boot 4
coordinate is `io.github.niefayi:jpa-specification-helper-jakarta:2.0.0`;
to try the repository target, build and install it locally first (see [Build](#build)).

Both variants come from one Maven reactor and one set of sources and tests.
The Jakarta module generates its build inputs from the `javax` module by replacing
`javax.persistence` with `jakarta.persistence`. Each variant builds against the JPA
and Spring Data APIs for its stack.

### Migrating to 2.0

- **Boot 2 / `javax`**: keep `jpa-specification-helper` and `javax.persistence` imports.
- **Boot 3 / Jakarta**: stay on `jpa-specification-helper-jakarta` 1.3.x until you
  migrate your application to Boot 4. **Boot 4** keeps the Jakarta artifact name and
  imports but moves to JPA 3.2, Spring Data JPA 4.x and Hibernate 7.
- Update the dependency and annotation processor together, select the JPA API
  matching your stack on the processor path, and clean-rebuild generated `*Fields`.
  Review composition with null vs. empty DTOs, collection operator inputs, and
  sort/count behavior below before upgrading.
- On Jakarta 2.0 you can also combine Spring Data `PredicateSpecification` values:
  use a typed variable and `Specifications.<User>where(predicate)` to start a chain.
  If passing a literal null to `.and` or `.or`, cast it to `Object` to disambiguate
  the overloads.

### Define a condition

```java
public class UserCondition {
    @Select(type = SelectTypeEnum.LIKE)
    private String name;

    @Select(type = SelectTypeEnum.GTE)
    private Integer age;

    public void setName(String name) { this.name = name; }
    public void setAge(Integer age) { this.age = age; }
}
```

### Build a query

```java
UserCondition condition = new UserCondition();
condition.setName("Zhang");
condition.setAge(18);

Specification<User> specification = SpecificationHelper.DEFAULT.buildSpecification(condition);
List<User> list = userRepository.findAll(specification);
```

Null `@Select` values are skipped; see the operator rules below for empty inputs.
Unannotated scalar fields do not filter; condition groups can contribute nested
filters and `@OrderBy` fields can contribute sorting.

### From frontend JSON

Because conditions are plain POJOs, the JSON a frontend sends can be deserialized
directly and then built into a query:

```java
// {"name":"Zhang","age":18}
UserCondition condition = objectMapper.readValue(json, UserCondition.class);
Specification<User> spec = SpecificationHelper.DEFAULT.buildSpecification(condition);
```

### Compose & order (Spring-style)

`Specifications` mirrors Spring Data's `Specification.where(...).and(...).or(...)`
but accepts condition POJOs alongside hand-written specifications. The chain is
immutable. A `null` operand or a specification returning no predicate contributes
nothing, including under `or` and `not`. A non-null condition object with no active
filters is different: it matches all rows, so OR with it matches all rows and
negating it matches none. Empty nested groups are ignored.

```java
Specification<User> spec = Specifications.<User>where(userCondition)
        .and(anotherCondition)
        .or((root, q, cb) -> cb.equal(root.get("status"), 1))
        .not()
        .orderBy(Sort.by(Sort.Direction.DESC, "age"))
        .build();
```

The result is a plain `Specification`, usable directly with
`JpaSpecificationExecutor`.

Ordering can also be declared on the condition itself with `@OrderBy`. Enable it
on the helper via the fluent builder:

```java
public class UserCondition {
    @Select(type = SelectTypeEnum.LIKE)
    private String name;

    @OrderBy(value = UserFields.dept.name, direction = OrderDirection.ASC, priority = 0)
    private Boolean sortByDept;   // any non-null value turns the ordering on

    @OrderBy(value = "age", direction = OrderDirection.DESC, priority = 1)
    private Boolean sortByAge;
}

SpecificationHelper helper = SpecificationHelper.builder()
        .distinct(true)   // optional: prepend SetDistinctStage
        .orderBy(true)    // optional: apply @OrderBy fields
        .build();
Specification<User> spec = helper.buildSpecification(condition);
```

`@OrderBy` fields participate only when non-null, apply dotted join paths, and
multiple fields sort by `priority` (lower first, then declaration order). Both
`@Select` and `@OrderBy` paths are validated at compile time when the condition is
bound with `@EntityCondition` and processing is enabled. Prefer a scalar ordering
leaf; a path ending at a collection (e.g. `roles`) is rejected by the processor,
but you can traverse a join to order by an attribute (e.g. `roles.code`).

Both sorting entry points use left joins for association paths. When a sort path
traverses a to-many association, the result is grouped by root entity, with one
row per root. Each sort property that traverses a to-many association is
aggregated independently: ascending order uses the minimum associated value,
and descending order uses the maximum. If no stable tie-breaker is specified,
the root ID may be appended as a secondary sort key.

Repository count queries (`Long`/`long` result type) omit ordering and joins used
only for sorting. When the requested sort traverses a to-many association, the
count is distinct by root entity. Sorting is also skipped when there is no
`CriteriaQuery`; this does not add support for bulk updates or deletes.

The `Sort` adapter uses property and direction only, not `ignoreCase` or null
ordering hints. Sorting sets the query's order list; it does not append to an
existing list.

`SortSpecification` contributes no predicate. In contrast,
`helper.buildSpecification(condition)` with a non-null condition that applies only
`@OrderBy` still returns a true predicate: combining it with a filter using OR
matches all rows, and negating it matches none.

## Type-safe conditions (entity binding)

Bind a condition to its JPA entity with `@EntityCondition(entity = ...)` on the root
condition class and [configure the bundled annotation processor](#configure-annotation-processing).
The processor then:

- **Validates `@Select` and `@OrderBy` paths** against the entity. For built-in
  filter operators it also checks whether the condition field type is compatible
  with the entity attribute. For example:

  ```
  @Select path "dept.nam" — field "nam" not found on entity User, did you mean "name"?
  @Select LIKE on path "age" requires a String attribute, but the entity attribute is java.lang.Integer
  ```
- **generates `<Entity>Fields` constants** (one interface per `@Entity`, in the entity's
  package) whose members mirror the persistent attributes and association paths, so the
  IDE auto-completes and refactor-safe paths are typed:

```java
@EntityCondition(entity = User.class)
public class UserCondition {
    @Select(value = UserFields.name, type = SelectTypeEnum.LIKE)
    private String name;

    @Select(value = UserFields.dept.name, type = SelectTypeEnum.LIKE)
    private String deptName;

    @Select(value = UserFields.roles.code, type = SelectTypeEnum.IN)
    private List<String> roleCodes;
}
```

The generated constants look like:

```java
public interface UserFields {
    String id = "id";
    String name = "name";
    String age = "age";
    interface dept {
        String id = "dept.id";
        String name = "dept.name";
        // ...
    }
    interface roles {
        String code = "roles.code";
        // ...
    }
}
```

Deep association paths auto-complete one segment at a time — bind the condition to the
entity that **owns** the path (here `users` belongs to `Dept`, not `User`):

```java
@EntityCondition(entity = Dept.class)
public class DeptUserNicknameCondition {
    // type DeptFields. -> users -> profile -> nickname
    @Select(value = DeptFields.users.profile.nickname, type = SelectTypeEnum.EQ)
    private String nickname;
}
```

Notes:

- Nested `@ConditionGroup` classes are validated against the same entity root, so the
  annotation is only needed on the root class.
- Conditions without `@EntityCondition` are not checked against an entity.
- The processor models Java annotation mappings, not XML metadata. It infers
  field/property access from `@Id`/`@EmbeddedId` placement in the mapped hierarchy,
  or from mapping annotation placement when there is no such ID; `@Access` on
  classes or members can override access. It includes mapped ancestors, not
  ordinary superclasses. Field access ignores static, final, Java `transient`, and
  JPA `@Transient` fields. Property access uses public/protected JavaBeans `getX()`
  or primitive-boolean `isX()` getters and their mapping annotations, excluding
  `@Transient` getters.
- Intermediate path segments must be joinable associations. Embedded attributes
  do not generate constants and are not supported as intermediate path steps
  (e.g. `address.city`). Use a string path if the JPA attribute name is a Java
  keyword and cannot be a constant name.

### Configure annotation processing

Configure processing explicitly in each module that generates constants or validates
conditions. Starting with JDK 23, having the library on the ordinary compile
classpath is not enough to trigger annotation processing by default. Put both
the chosen helper and its matching JPA API on the **processor path**: the library's
`provided` JPA dependency is not pulled onto that path. The application still
needs its ordinary dependencies (for example, Spring Boot's Data JPA starter).

**Maven 3** — add the following to the module's `<build><plugins>`. This example
uses Jakarta 2.0.0 from a local reactor build:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-compiler-plugin</artifactId>
    <version>3.14.1</version>
    <configuration>
        <annotationProcessorPaths>
            <path>
                <groupId>io.github.niefayi</groupId>
                <artifactId>jpa-specification-helper-jakarta</artifactId>
                <version>2.0.0</version>
            </path>
            <path>
                <groupId>jakarta.persistence</groupId>
                <artifactId>jakarta.persistence-api</artifactId>
                <version>3.2.0</version>
            </path>
        </annotationProcessorPaths>
    </configuration>
</plugin>
```

**Gradle** (Kotlin DSL) — the same explicit path is declared in `dependencies`:

```kotlin
dependencies {
    implementation("io.github.niefayi:jpa-specification-helper-jakarta:2.0.0")
    annotationProcessor("io.github.niefayi:jpa-specification-helper-jakarta:2.0.0")
    annotationProcessor("jakarta.persistence:jakarta.persistence-api:3.2.0")
}
```

For the `javax` variant, use `jpa-specification-helper` and
`javax.persistence:javax.persistence-api:2.2`; for Jakarta 1.3.1 use
`jakarta.persistence:jakarta.persistence-api:3.1.0` and the 1.3.1 helper.
Keep the processor and dependency versions in sync. To resolve a local reactor
build in Gradle, include `mavenLocal()` in the consumer's repositories.
After building, have your IDE recognize the generated source directory (typically
`target/generated-sources/annotations` on Maven).

### Cross-module example

In 2.0, if `domain` owns `com.example.domain.User`, configure its processor path
even if it contains no `@EntityCondition`. Compilation generates `UserFields`
and packages the compiled constants in `domain`'s jar. In `queries`, add a regular
dependency on `domain` (e.g. `implementation(project(":domain"))` in Gradle), add
the helper dependency, and configure the processor path there too:

```java
import com.example.domain.User;
import com.example.domain.UserFields;
import io.github.morphling.jpa.annotation.EntityCondition;
import io.github.morphling.jpa.annotation.Select;

@EntityCondition(entity = User.class)
public class UserCondition {
    @Select(UserFields.name)
    private String name;
}
```

`queries` validates paths against the dependency entity, but does not regenerate
its constants. If the dependency jar does not contain `UserFields`, use
`@Select("name")`; the processor still validates that path.

The generated interface stays in the entity's package. A top-level `User` gets
`UserFields`; a static nested entity such as `Alpha.User` gets `Alpha$UserFields`
(`Beta.User` gets `Beta$UserFields`).

## Query types supported by @Select

Specified via `type()`, see `SelectTypeEnum`:

| Type | Description |
| ---- | ----------- |
| `EQ` / `NE` | equals / not equals |
| `LIKE` / `L_LIKE` / `R_LIKE` | fuzzy match (both / left / right) |
| `GT` / `GTE` / `LT` / `LTE` | greater than / greater or equal / less than / less or equal |
| `IN` / `NOT_IN` | membership in a `Collection` or an array (including primitive arrays) |
| `BETWEEN` | inclusive range; a `List` of exactly two non-null, comparable endpoints, in the supplied order |
| `IS_NULL` / `NOT_NULL` | is null / is not null; use a non-null field value to activate |
| `IGNORE` | ignored; no predicate or join is generated unless a custom resolver overrides it |

The helper skips null field values and empty collections (including empty
`BETWEEN` lists), as well as empty `IN` / `NOT_IN` arrays. For entity-bound
conditions, use collection/array elements compatible with the target attribute;
pass a `List` with compatible comparable elements for `BETWEEN`. Null elements in
non-empty `IN` / `NOT_IN` inputs are passed through, not converted into `IS NULL`.

- `value()`: when empty it targets the current field directly; when a dotted path
  (e.g. `"dept.name"`) it auto-joins the association, with `joinType()` selecting
  `LEFT`/`INNER`/`RIGHT` (default `LEFT`). One type applies to every join.
  For multiple types, supply one per association segment (not counting the leaf).
  The processor rejects a length mismatch; without compile-time validation, the
  runtime falls back to the first type. Joins are reused only for the same parent,
  association segment, and join type. An `INNER` join still restricts the query's
  rows even when its predicate is combined with `OR`.
- `resolver()`: custom operator strategy, takes precedence over `type()`, see below.

> **Note on `distinct`**: `SpecificationHelper.DEFAULT` enables `distinct(true)`
> to deduplicate results from joins. To keep duplicates, use
> `SpecificationHelper.builder().distinct(false).build()` or omit `SetDistinctStage`
> from your custom pipeline.

## Extensibility

The library is built around a few extension points, so you can grow it without forking.

### 1. Custom predicate operators

`SelectTypeEnum` only ships common SQL operators. Business-specific operators (such
as date-range filtering by day / month) are injected by implementing
`SelectPredicateResolver` and referenced via `@Select.resolver()`:

```java
@Select(value = "birthday", resolver = AroundDayResolver.class)
private Date birthdayDay;
```

A custom strategy is just a class with a no-arg constructor:

```java
public class MyResolver implements SelectPredicateResolver {
    @Override
    public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
        // from.get(fieldName), cb.*, ...
    }
}
```

Strategies are stateless singletons, cached by class and thread-safe. If a resolver
needs dependencies or shared state, register concrete instances on a
`SelectPredicateResolverRegistry` and inject it into the helper:

```java
SelectPredicateResolverRegistry registry = new SelectPredicateResolverRegistry();
registry.register(MyResolver.class, myResolverWithDependencies);

SpecificationHelper helper = SpecificationHelper.builder().registry(registry).build();
```

### 2. Custom pipeline stages

The whole build process is a pipeline of stages sharing a `SpecificationContext`.
Implement `SpecificationStage` and assemble your own `SpecificationPipeline`, then
inject it into `SpecificationHelper`:

```java
SpecificationPipeline pipeline = new SpecificationPipeline(Arrays.asList(
        new SetDistinctStage(),
        new MyStage(),      // your custom stage
        new ConditionProcessor()
));
SpecificationHelper helper = new SpecificationHelper(pipeline);
```

```java
public class MyStage implements SpecificationStage {
    @Override
    public void process(SpecificationContext context) {
        // read / mutate the shared context, e.g. context.getQuery(), context.getResult()
    }
}
```

**Condition processing is protected.** Turning the condition object into predicates
can never be silently skipped:

- The constructor **auto-appends** a `ConditionProcessor` when the given list contains
  no `ConditionProcessorStage` — the marker interface that every processor implements,
  so a custom processor is protected too.
- `SpecificationPipeline.requireConditionProcessor(stages)` is the strict variant: it
  throws `IllegalArgumentException` when no such stage is present.

`SetDistinctStage` is deliberately optional — leave it out to keep duplicate rows (see
the note on `distinct` above).

### 3. Customise the traversal (template method)

`ConditionProcessor` inherits its algorithm from `AbstractConditionProcessor`. To
customise *how* conditions are turned into predicates — without losing the pipeline
protection — extend the base class and override its protected hooks:

```java
public class NameOnlyProcessor extends AbstractConditionProcessor {
    @Override
    protected boolean shouldProcessField(Field field, Object value) {
        return field.getName().equals("name");
    }
}
```

Available hooks: `shouldProcessField`, `isMeaningful`, `combinePredicates`,
`resolveJoinTarget`, `resolveResolver`, `resolveFieldName`. The overall traversal
(`process`) is final, so a subclass can tune every step but not break the pipeline
contract.

### 4. Fluent helper builder

`SpecificationHelper.builder()` assembles a helper from declarative flags and custom
stages — a convenient alternative to building a `SpecificationPipeline` by hand:

```java
SpecificationHelper helper = SpecificationHelper.builder()
        .distinct(true)                    // prepend SetDistinctStage
        .orderBy(true)                     // append OrderByStage (@OrderBy support)
        .stage(new MyStage())              // custom stages run after condition processing
        .registry(customRegistry)          // resolver registry
        .build();
```

For most use cases the built-in pipeline is enough — just use the shared singleton
`SpecificationHelper.DEFAULT`.

### Extension points at a glance

| Extension point | Interface / entry | What it extends |
| --------------- | ----------------- | --------------- |
| Predicate operator | `SelectPredicateResolver` + `@Select.resolver()` | new query operators |
| Resolver instances | `SelectPredicateResolverRegistry` | resolver dependency / shared state |
| Pipeline stage | `SpecificationStage` + `SpecificationPipeline` | new build steps (distinct, transformation, ...) |
| Condition traversal | `AbstractConditionProcessor` (template method) | how the condition object becomes predicates |
| Helper assembly | `SpecificationHelper.builder()` | declarative pipeline configuration |
| Query composition | `Specifications` | chaining conditions / specifications, sorting |
| Entry point | `SpecificationHelper` (or `SpecificationHelper.DEFAULT`) | how a query is built |

## Grouping example

A field belongs to a group simply by being declared inside a `@ConditionGroup`
nested class; nesting between groups is expressed through object composition, with
no string naming required:

```java
public class DemoCondition {
    @Select(type = SelectTypeEnum.LIKE)
    private String name;

    @ConditionGroup(GroupTypeEnum.OR)
    public static class AgeRange {
        @Select(value = "age", type = SelectTypeEnum.GTE)
        private Integer min;

        @Select(value = "age", type = SelectTypeEnum.LTE)
        private Integer max;
    }

    private AgeRange ageRange = new AgeRange();
}
```

Semantics: `name LIKE ? AND (age >= ? OR age <= ?)`. Nesting is unlimited:

```java
@ConditionGroup(GroupTypeEnum.OR)
public static class Outer {
    @Select(value = "name")
    private String name;

    @ConditionGroup(GroupTypeEnum.AND)
    public static class AgeStatus {
        @Select(value = "age", type = SelectTypeEnum.GTE)
        private Integer ageMin;

        @Select(value = "status", type = SelectTypeEnum.NE)
        private Integer statusNot;
    }

    private AgeStatus ageStatus = new AgeStatus();
}
```

i.e. `name = ? OR (age >= ? AND status != ?)`.

## Build

Build both variants from the reactor with JDK 17 or later. The `javax` artifact
still targets Java 8; the Jakarta artifact and its Hibernate 7 test stack need
Java 17.

```bash
mvn clean install
```

## License

[Apache License 2.0](LICENSE)
