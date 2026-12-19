# jpa-specification-helper

[English](README.md) · **中文**

注解驱动的动态 JPA Specification 构建器。

查询只写一次，到处复用。把查询条件声明式地定义在一个普通 POJO 上，由本库自动生成类型安全的
`org.springframework.data.jpa.domain.Specification`。

本页示例和行为说明对应仓库的 **2.0.0 目标版本**。**1.3.1 稳定线**请参考
[v1.3.1 文档](https://github.com/niefayi/jpa-specification-helper/tree/v1.3.1)。

## 跑起来看看

参考 [jpa-specification-helper-demo](https://github.com/niefayi/jpa-specification-helper-demo)：
一个可运行的 Spring Boot 示例应用——筛选页面的 JSON 直接驱动查询，包含编译期类型安全路径、
关联字段过滤与关联排序。

## 为什么需要这个库？

### 1. 手写 Specification 非常痛苦

一个典型的 Spring Data 动态查询需要大量样板代码：

```java
Specification<User> spec = (root, query, cb) -> {
    List<Predicate> predicates = new ArrayList<>();
    if (name != null) {
        predicates.add(cb.like(root.get("name"), "%" + name + "%"));
    }
    if (age != null) {
        predicates.add(cb.greaterThanOrEqualTo(root.get("age"), age));
    }
    // ... 每个字段都重复同样的判空 + 拼谓词
    return cb.and(predicates.toArray(new Predicate[0]));
};
```

- 字段名是魔法字符串，编译器检查不了
- 判空和谓词拼接全靠手写，重复且容易出错
- 每加一个条件就要改查询方法

同样的查询，用本库只是一个带注解的 POJO：

```java
public class UserCondition {
    @Select(type = SelectTypeEnum.LIKE) private String name;
    @Select(type = SelectTypeEnum.GTE) private Integer age;
}

Specification<User> spec = SpecificationHelper.DEFAULT.buildSpecification(condition);
```

### 2. 重用已经构造好的查询

条件对象本身就是可复用的资产：

- **一处定义，多处使用** —— 同一个条件同时驱动列表 / 计数 / 导出，零重复逻辑
- **前端 → 后端** —— 条件是普通 POJO，前端传回来的 JSON 直接反序列化进条件对象
- **组合与嵌套** —— `@ConditionGroup` 用条件对象拼出 AND / OR 布尔树，不用写一行谓词
- **可扩展** —— 通过 `@Select.resolver()` 注入自定义操作符，或通过自定义 `SpecificationPipeline`
  增加构建步骤，都不用改库本身

### 3. Specification 类型不安全

`root.get("name")` 只是魔法字符串 —— 编译器无法知道 `"name"` 在 `User` 上是否存在、类型是否匹配实体属性、
比较的值是否兼容。拼错成 `"nem"` 只能等到查询时才报错（甚至静默查不到任何结果）；在 `Date` 字段上用 `LIKE`
也是运行时才炸。

用 `@EntityCondition(entity = User.class)` 之后，同样的路径会在**编译期**对照实体校验，生成的 `UserFields`
常量让路径可重构、可被 IDE 自动补全：

```java
@EntityCondition(entity = User.class)
public class UserCondition {
    @Select(value = UserFields.name, type = SelectTypeEnum.LIKE)
    private String name;

    @Select(value = UserFields.dept.name, type = SelectTypeEnum.LIKE)
    private String deptName;
}
```

## 特性

- 一个 `@Select` 注解描述查询语义，`SelectTypeEnum` 覆盖全部常用操作
- 空值和空集合不参与过滤；`IN` / `NOT_IN` 的空数组也会跳过
- `@ConditionGroup` 嵌套类表达多条件 `AND` / `OR` 分组，任意嵌套
- `@Select(value = "a.b.c")` 点号路径自动关联查询，join 结果缓存
- **排序** —— 条件字段上加 `@OrderBy`（点号路径 + 方向 + 优先级），或通过 `Specifications.orderBy(Sort)` 直接传 Spring `Sort`
- **Spring 风格组合** —— `Specifications.where(c).and(c).or(spec).not().build()` 链式组合条件对象与手写 `Specification`，可跳过 `null` 操作数
- **类型安全** —— 启用随 jar 打包的编译期处理器，通过 `@EntityCondition(entity = ...)` 把条件绑定到实体。
  处理器校验 `@Select` / `@OrderBy` 路径及内置操作符的类型，并生成 `<Entity>Fields` 常量供 IDE 补全。
  字符串路径和生成的常量在运行时行为相同。
- 双版本：JPA 2（`javax.persistence`）与 JPA 3（`jakarta.persistence`），共享一份源码
- 应用负责提供 JPA API、JPA 实现和 Spring Data JPA
- 字段缓存，性能友好

## 快速开始

### 引入依赖

在 `io.github.niefayi` 下按应用技术栈选择一个构件。表中列的是各版本构建和测试使用的依赖，
并不表示已测试对应 Spring Boot 大版本的每个发行版。

| 版本线 | Spring Boot | 构件 | JPA API（`provided`） | Java 编译目标 | Spring Data JPA（`provided`） | 测试栈 |
| --- | --- | --- | --- | --- | --- | --- |
| 1.3.1（稳定版）、2.0.0（仓库目标） | 2 | `jpa-specification-helper` | `javax.persistence-api` 2.2 | 8 | 2.3.5.RELEASE | Hibernate 5.6.15.Final、H2 1.4.200 |
| 1.3.1（稳定版，Jakarta 1.3.x 线） | 3 | `jpa-specification-helper-jakarta` | `jakarta.persistence-api` 3.1.0 | 17 | 3.2.5 | Hibernate 6.4.4.Final、H2 2.2.224 |
| 2.0.0（仓库目标） | 4 | `jpa-specification-helper-jakarta` | `jakarta.persistence-api` 3.2.0 | 17 | 4.1.1 | Hibernate 7.4.7.Final、H2 2.3.232 |

例如，Spring Boot 3 应用使用：

```xml
<dependency>
    <groupId>io.github.niefayi</groupId>
    <artifactId>jpa-specification-helper-jakarta</artifactId>
    <version>1.3.1</version>
</dependency>
```

Spring Boot 2 改用 `jpa-specification-helper`。Spring Boot 4 的目标坐标为
`io.github.niefayi:jpa-specification-helper-jakarta:2.0.0`；试用仓库目标版本时，
先[构建并安装到本地 Maven 仓库](#构建)。

两个变体在同一个 Maven reactor 中构建，共用一套源码和测试。Jakarta 模块在构建时
从 `javax` 模块生成输入，将 `javax.persistence` 替换为 `jakarta.persistence`；
每个变体按其技术栈对应的 JPA 和 Spring Data API 编译。

### 迁移到 2.0

- **Boot 2 / `javax`**：继续使用 `jpa-specification-helper` 和 `javax.persistence` 导入。
- **Boot 3 / Jakarta**：升级应用到 Boot 4 之前，请继续使用 `jpa-specification-helper-jakarta` 1.3.x。
  **Boot 4** 保留 Jakarta 构件名与导入，但改用 JPA 3.2、Spring Data JPA 4.x 和 Hibernate 7。
- 同步升级普通依赖与注解处理器，在处理器路径中选择与技术栈匹配的 JPA API，
  清理构建目录后重新生成 `*Fields`。升级时留意下文的 `null` 和空条件对象、
  集合操作符输入、排序及计数行为。
- Jakarta 2.0 还支持组合 Spring Data 的 `PredicateSpecification`，可先声明有类型的变量，
  再用 `Specifications.<User>where(predicate)` 开始组合；直接给 `.and` 或 `.or`
  传入 `null` 字面量时，将它转为 `Object` 可消除重载歧义。

### 定义查询条件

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

### 构建查询

```java
UserCondition condition = new UserCondition();
condition.setName("张");
condition.setAge(18);

Specification<User> specification = SpecificationHelper.DEFAULT.buildSpecification(condition);
List<User> list = userRepository.findAll(specification);
```

值为 `null` 的 `@Select` 字段会跳过，其他空输入规则见下文。未标注 `@Select` 的普通字段不参与过滤；
条件组可以提供嵌套过滤条件，`@OrderBy` 字段可以提供排序。

### 直接接前端 JSON

因为条件是普通 POJO，前端传来的 JSON 可以直接反序列化再构建查询：

```java
// {"name":"张","age":18}
UserCondition condition = objectMapper.readValue(json, UserCondition.class);
Specification<User> spec = SpecificationHelper.DEFAULT.buildSpecification(condition);
```

### 组合与排序（Spring 风格）

`Specifications` 复刻 Spring Data 的 `Specification.where(...).and(...).or(...)`，
但既接受条件 POJO，也接受手写 `Specification`。链式调用是不可变的。
`null` 操作数和返回 `null` 谓词的 `Specification` 不产生约束，应用 `or` / `not` 时也是如此。
非 `null` 但无有效过滤项的条件对象则会匹配所有记录：与它做 OR 会匹配全部，取反会匹配零条。
没有有效过滤项的嵌套条件组会跳过。

```java
Specification<User> spec = Specifications.<User>where(userCondition)
        .and(anotherCondition)
        .or((root, q, cb) -> cb.equal(root.get("status"), 1))
        .not()
        .orderBy(Sort.by(Sort.Direction.DESC, "age"))
        .build();
```

结果仍是普通 `Specification`，可直接交给 `JpaSpecificationExecutor`。

排序也可以直接声明在条件上，用 `@OrderBy`，再通过 fluent builder 开启：

```java
public class UserCondition {
    @Select(type = SelectTypeEnum.LIKE)
    private String name;

    @OrderBy(value = UserFields.dept.name, direction = OrderDirection.ASC, priority = 0)
    private Boolean sortByDept;   // 值非空即启用该排序

    @OrderBy(value = "age", direction = OrderDirection.DESC, priority = 1)
    private Boolean sortByAge;
}

SpecificationHelper helper = SpecificationHelper.builder()
        .distinct(true)   // 可选：前置 SetDistinctStage
        .orderBy(true)    // 可选：应用 @OrderBy 字段
        .build();
Specification<User> spec = helper.buildSpecification(condition);
```

`@OrderBy` 字段非空才生效、支持点号 join 路径；多个排序字段按 `priority`（小者优先，同级按声明顺序）。
绑定 `@EntityCondition` 并开启处理器后，`@Select` 与 `@OrderBy` 的路径都会被编译期校验。
排序路径宜以标量属性结束。处理器会拒绝集合末段（如 `roles`），但可以穿过关联按其属性排序（如 `roles.code`）。

两种排序方式均对关联路径使用 LEFT JOIN。排序路径经过多值关联时，结果按根实体归并，每个根实体只占一行。
每个经过多值关联的排序属性分别聚合：升序取最小关联值，降序取最大关联值。
若未指定能稳定打破并列的排序键，可以追加根实体 ID 作为次级排序键。

仓储计数查询（结果类型为 `Long` / `long`）不应用排序，也不包含仅用于排序的 JOIN。
若请求的排序经过多值关联，计数按根实体去重。没有 `CriteriaQuery` 时也会跳过排序；这不表示支持批量更新或删除。

Spring `Sort` 只读取属性名和方向，不支持 `ignoreCase` 或空值顺序提示。
排序会设置查询的排序列表，而非追加到已有列表。

`SortSpecification` 不产生谓词。相比之下，传给 `helper.buildSpecification(condition)` 的非空条件对象
若只应用 `@OrderBy`，仍会返回恒真谓词：与过滤条件做 OR 会匹配所有行，取反则不会匹配任何行。

## 类型安全的条件（实体绑定）

在根条件类上用 `@EntityCondition(entity = ...)` 绑定 JPA 实体，并[配置随 jar 打包的注解处理器](#配置注解处理器)。
处理器会：

- **校验 `@Select` 和 `@OrderBy` 路径**。对于内置过滤操作符，还会检查条件字段类型是否与实体属性兼容。例如：

  ```
  @Select path "dept.nam" — field "nam" not found on entity User, did you mean "name"?
  @Select LIKE on path "age" requires a String attribute, but the entity attribute is java.lang.Integer
  ```
- **生成 `<Entity>Fields` 常量**（每个 `@Entity` 一个接口，放在实体所在包），成员镜像实体的持久化属性与关联路径，
  让 IDE 自动补全、路径可重构：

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

生成的常量大致如下：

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

深关联路径也是一段一段自动补全的 —— 条件要绑定到**拥有该路径起点**的实体（这里 `users` 属于 `Dept`，不属于 `User`）：

```java
@EntityCondition(entity = Dept.class)
public class DeptUserNicknameCondition {
    // 输入 DeptFields. -> users -> profile -> nickname 逐段自动补全
    @Select(value = DeptFields.users.profile.nickname, type = SelectTypeEnum.EQ)
    private String nickname;
}
```

说明：

- 嵌套的 `@ConditionGroup` 沿用同一实体根进行校验，注解只需标在根类上。
- 未标注 `@EntityCondition` 的条件不会对照实体进行校验。
- 处理器识别 Java 注解映射，不读取 XML 映射。它按映射继承层级中 `@Id` / `@EmbeddedId` 的位置
  推断字段或属性访问；没有这类 ID 时参考映射注解的位置。类级和成员级 `@Access` 可以覆盖访问方式。
  映射的父类会提供属性，普通父类不会。字段访问忽略 `static`、`final`、Java `transient` 和 JPA `@Transient` 字段；
  属性访问识别 `public` / `protected` 的 JavaBeans `getX()` 或返回基本类型 `boolean` 的 `isX()`，
  使用 getter 上的映射注解并忽略 `@Transient` getter。
- 路径的中间段只能是可 join 的关联。嵌入属性不生成常量，也不能作为路径的中间段（如 `address.city`）。
  JPA 属性名若恰好是 Java 关键字、无法作为常量名，可改用字符串路径。

### 配置注解处理器

在每个需要生成常量或校验条件的模块中显式配置注解处理器。自 JDK 23 起，
仅把库放在普通编译类路径上默认不会触发注解处理。
请把所选 helper 和匹配的 JPA API 都加入**处理器路径**：库的 `provided` JPA 依赖不会传递到这个路径。
应用仍需声明自己的普通依赖（例如 Spring Boot Data JPA starter）。

**Maven 3**：在模块的 `<build><plugins>` 下添加以下配置。以从仓库构建并安装到本地的 Jakarta 2.0.0 为例：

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

**Gradle**（Kotlin DSL）：在 `dependencies` 中显式声明处理器路径：

```kotlin
dependencies {
    implementation("io.github.niefayi:jpa-specification-helper-jakarta:2.0.0")
    annotationProcessor("io.github.niefayi:jpa-specification-helper-jakarta:2.0.0")
    annotationProcessor("jakarta.persistence:jakarta.persistence-api:3.2.0")
}
```

`javax` 变体使用 `jpa-specification-helper` 与 `javax.persistence:javax.persistence-api:2.2`；
Jakarta 1.3.1 使用 `jakarta.persistence:jakarta.persistence-api:3.1.0` 与 1.3.1 的 helper。
处理器版本应与普通依赖中的 helper 版本一致。Gradle 如需解析安装到本地 Maven 仓库的构件，
请在消费端的仓库配置中加入 `mavenLocal()`。编译完成后，可让 IDE 识别生成源码目录
（Maven 通常为 `target/generated-sources/annotations`）以启用补全。

### 跨模块示例

在 2.0 中，若 `domain` 模块定义了 `com.example.domain.User`，即使没有 `@EntityCondition`，
也应为该模块配置处理器路径。编译会生成 `UserFields` 并将编译后的常量打包到 `domain` 的 jar。
`queries` 模块正常依赖 `domain`（例如 Gradle 中的 `implementation(project(":domain"))`），
同时声明 helper 依赖并配置处理器路径：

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

`queries` 会对照依赖中的实体校验路径，不会为该实体重新生成常量。如果依赖 jar 不包含 `UserFields`，
可以改写成 `@Select("name")`，处理器仍会校验路径。

生成的接口与实体同包。顶层实体 `User` 生成 `UserFields`；静态嵌套实体 `Alpha.User` 生成
`Alpha$UserFields`，而 `Beta.User` 生成 `Beta$UserFields`。

## @Select 支持的查询类型

通过 `type()` 指定，见 `SelectTypeEnum`：

| 类型 | 说明 |
| ---- | ---- |
| `EQ` / `NE` | 等于 / 不等于 |
| `LIKE` / `L_LIKE` / `R_LIKE` | 模糊匹配（双侧 / 左侧 / 右侧） |
| `GT` / `GTE` / `LT` / `LTE` | 大于 / 大于等于 / 小于 / 小于等于 |
| `IN` / `NOT_IN` | 是否包含于 `Collection` 或数组（含基本类型数组） |
| `BETWEEN` | 闭区间，传入恰含两个非 `null`、可比较端点的 `List`，按传入顺序使用 |
| `IS_NULL` / `NOT_NULL` | 为 `null` / 不为 `null`；条件字段必须赋非 `null` 值才能启用 |
| `IGNORE` | 不生成谓词或关联，除非被自定义 resolver 覆盖 |

helper 跳过 `null` 字段值、空集合（包括空 `BETWEEN` 列表）和 `IN` / `NOT_IN` 空数组。
绑定实体后，集合或数组的元素类型应与目标属性兼容；`BETWEEN` 则需要元素可比较且类型兼容的 `List`。
非空 `IN` / `NOT_IN` 输入中的 `null` 元素按原值交给 JPA，不会转成 `IS NULL`。

- `value()`：为空时使用条件字段名；为点号路径（如 `"dept.name"`）时自动关联查询。
  `joinType()` 支持 `LEFT` / `INNER` / `RIGHT`，默认为 `LEFT`。传入一种类型时应用到每一段，
  传入多种时应为每个关联段指定一种（不含末段）。长度不符会导致编译校验失败；未经编译校验的条件在运行时
  会使用第一种类型。只有父节点、关联段和 join 类型都相同才复用 join。即使谓词用 OR 组合，
  INNER JOIN 仍会限制整个查询的结果行。
- `resolver()`：自定义操作符策略，设置后优先于 `type()`，见下节。

> **去重**：`SpecificationHelper.DEFAULT` 启用 `distinct(true)`，避免关联查询返回重复记录。
> 若要保留重复记录，可用 `SpecificationHelper.builder().distinct(false).build()`，
> 或在自定义流水线中不加入 `SetDistinctStage`。

## 扩展性

本库围绕几个扩展点设计，无需 fork 即可按需生长。

### 1. 自定义操作符

`SelectTypeEnum` 只内置通用 SQL 操作符。业务相关的操作符（如按天 / 月过滤的日期区间）
通过实现 `SelectPredicateResolver` 注入，用 `@Select.resolver()` 引用：

```java
@Select(value = "birthday", resolver = AroundDayResolver.class)
private Date birthdayDay;
```

自定义策略只需实现接口的无参构造类：

```java
public class MyResolver implements SelectPredicateResolver {
    @Override
    public Predicate getPredicate(From<?, ?> from, CriteriaBuilder cb, String fieldName, Object fieldObject) {
        // from.get(fieldName)、cb.* 等
    }
}
```

策略为无状态单例，按类缓存、线程安全。若 resolver 需要依赖或共享状态，可在
`SelectPredicateResolverRegistry` 上注册具体实例并注入 helper：

```java
SelectPredicateResolverRegistry registry = new SelectPredicateResolverRegistry();
registry.register(MyResolver.class, myResolverWithDependencies);

SpecificationHelper helper = SpecificationHelper.builder().registry(registry).build();
```

### 2. 自定义流水线阶段

整个构建过程是一条共享 `SpecificationContext` 的流水线。实现 `SpecificationStage`
并组装自己的 `SpecificationPipeline`，再注入 `SpecificationHelper`：

```java
SpecificationPipeline pipeline = new SpecificationPipeline(Arrays.asList(
        new SetDistinctStage(),
        new MyStage(),      // 你的自定义阶段
        new ConditionProcessor()
));
SpecificationHelper helper = new SpecificationHelper(pipeline);
```

```java
public class MyStage implements SpecificationStage {
    @Override
    public void process(SpecificationContext context) {
        // 读取 / 修改共享上下文，如 context.getQuery()、context.getResult()
    }
}
```

**条件处理是受保护的。** 把条件对象转成谓词这一步不能被悄悄跳过：

- 构造函数在传入列表里没有 `ConditionProcessorStage`（所有处理器都实现的标记接口，自定义处理器同样被保护）
  时会**自动在末尾追加**一个 `ConditionProcessor`。
- 想要严格校验可用 `SpecificationPipeline.requireConditionProcessor(stages)`：缺少该阶段会抛 `IllegalArgumentException`。

`SetDistinctStage` 是刻意可选的——去掉它即可保留重复行（见上文 `distinct` 的说明）。

### 3. 定制遍历过程（模板方法）

`ConditionProcessor` 的算法继承自 `AbstractConditionProcessor`。想定制「条件如何转成谓词」
又不想失去流水线保护，就继承基类、覆盖受保护的钩子：

```java
public class NameOnlyProcessor extends AbstractConditionProcessor {
    @Override
    protected boolean shouldProcessField(Field field, Object value) {
        return field.getName().equals("name");
    }
}
```

可用钩子：`shouldProcessField`、`isMeaningful`、`combinePredicates`、`resolveJoinTarget`、
`resolveResolver`、`resolveFieldName`。整体遍历（`process`）是 `final` 的——子类可调每一步，但不会破坏流水线契约。

### 4. Fluent 构建 helper

`SpecificationHelper.builder()` 用声明式开关 + 自定义阶段组装 helper，是手写
`SpecificationPipeline` 的便捷替代：

```java
SpecificationHelper helper = SpecificationHelper.builder()
        .distinct(true)                    // 前置 SetDistinctStage
        .orderBy(true)                     // 追加 OrderByStage（@OrderBy 支持）
        .stage(new MyStage())              // 自定义阶段在条件处理后运行
        .registry(customRegistry)          // resolver 注册表
        .build();
```

大多数场景内置流水线就够用——直接用共享单例 `SpecificationHelper.DEFAULT`。

### 扩展点一览

| 扩展点 | 接口 / 入口 | 扩展什么 |
| ------ | ----------- | -------- |
| 谓词操作符 | `SelectPredicateResolver` + `@Select.resolver()` | 新的查询操作符 |
| resolver 实例 | `SelectPredicateResolverRegistry` | resolver 的依赖注入 / 共享状态 |
| 流水线阶段 | `SpecificationStage` + `SpecificationPipeline` | 新的构建步骤（去重、转换……） |
| 条件遍历 | `AbstractConditionProcessor`（模板方法） | 条件对象如何变成谓词 |
| helper 组装 | `SpecificationHelper.builder()` | 声明式流水线配置 |
| 查询组合 | `Specifications` | 链式组合条件 / 规格、排序 |
| 入口 | `SpecificationHelper`（或 `SpecificationHelper.DEFAULT`） | 查询如何被构建 |

## 分组示例

字段归组的方式是「把字段放进一个 `@ConditionGroup` 嵌套类」，组间嵌套通过对象组合表达，无需任何字符串命名：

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

语义：`name LIKE ? AND (age >= ? OR age <= ?)`。嵌套不限层数：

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

即 `name = ? OR (age >= ? AND status != ?)`。

## 构建

使用 JDK 17 或更高版本从 reactor 一次构建两个变体。`javax` 构件的编译目标仍是 Java 8；
Jakarta 构件及其 Hibernate 7 测试栈需要 Java 17。

```bash
mvn clean install
```

## License

[Apache License 2.0](LICENSE)
