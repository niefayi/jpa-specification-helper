package io.github.morphling.jpa.processor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.persistence.Entity;
import javax.tools.Diagnostic;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Generated {@code <Entity>Fields} constants tests for {@link EntityConditionProcessor}.
 */
public class EntityConditionProcessorGenerationTest {

    private static final String USER =
            "import javax.persistence.*;\n" +
            "import java.util.*;\n" +
            "@Entity public class User {\n" +
            "    @Id private Long id;\n" +
            "    private String name;\n" +
            "    private Integer age;\n" +
            "    @ManyToOne private Dept dept;\n" +
            "    @OneToOne private Profile profile;\n" +
            "    @ManyToMany private List<Role> roles;\n" +
            "}\n";

    private static final String PROFILE =
            "import javax.persistence.*;\n" +
            "@Entity public class Profile {\n" +
            "    @Id private Long id;\n" +
            "    private String nickname;\n" +
            "    @OneToOne(mappedBy = \"profile\") private User user;\n" +
            "}\n";

    private static final String DEPT =
            "import javax.persistence.*;\n" +
            "import java.util.*;\n" +
            "@Entity public class Dept {\n" +
            "    @Id private Long id;\n" +
            "    private String name;\n" +
            "    @OneToMany(mappedBy = \"dept\") private List<User> users;\n" +
            "}\n";

    private static final String ROLE =
            "import javax.persistence.*;\n" +
            "import java.util.*;\n" +
            "@Entity public class Role {\n" +
            "    @Id private Long id;\n" +
            "    private String code;\n" +
            "    private String name;\n" +
            "    @ManyToMany(mappedBy = \"roles\") private List<User> users;\n" +
            "}\n";

    private static final String CUSTOMER =
            "import javax.persistence.*;\n" +
            "@Entity public class Customer {\n" +
            "    @Id private Long id;\n" +
            "    private String name;\n" +
            "    @Embedded private Address address;\n" +
            "    @ManyToOne private Region region;\n" +
            "}\n";

    private static final String ADDRESS =
            "import javax.persistence.*;\n" +
            "@Embeddable public class Address {\n" +
            "    private String city;\n" +
            "    private String street;\n" +
            "}\n";

    private static final String REGION =
            "import javax.persistence.*;\n" +
            "@Entity public class Region {\n" +
            "    @Id private Long id;\n" +
            "    private String code;\n" +
            "}\n";

    private static String condition(String entity, String fields) {
        return "import io.github.morphling.jpa.annotation.*;\n" +
                "import java.util.*;\n" +
                "@EntityCondition(entity = " + entity + ".class)\n" +
                "public class Cond {\n" +
                fields +
                "}\n";
    }

    @Test
    void generatesUserFieldsWithAssociationsAndCycleGuards() {
        List<CompileTestUtil.Source> sources = new ArrayList<>();
        sources.add(new CompileTestUtil.Source("demo.User", USER));
        sources.add(new CompileTestUtil.Source("demo.Dept", DEPT));
        sources.add(new CompileTestUtil.Source("demo.Profile", PROFILE));
        sources.add(new CompileTestUtil.Source("demo.Role", ROLE));
        sources.add(new CompileTestUtil.Source("demo.Cond", condition("User",
                "    @Select(value = UserFields.dept.name, type = SelectTypeEnum.EQ) private String deptName;\n")));

        CompileTestUtil.Result r = CompileTestUtil.compile(sources);
        assertTrue(r.success, r.allDiagnostics());

        String generated = generated("demo.UserFields", r.generatedSources);
        assertTrue(generated.contains("String id = \"id\";"), generated);
        assertTrue(generated.contains("String name = \"name\";"), generated);
        assertTrue(generated.contains("String age = \"age\";"), generated);
        assertTrue(generated.contains("interface dept {"), generated);
        assertTrue(generated.contains("String name = \"dept.name\";"), generated);
        assertTrue(generated.contains("String users = \"dept.users\";"), generated);
        assertTrue(generated.contains("interface roles {"), generated);
        assertTrue(generated.contains("String code = \"roles.code\";"), generated);
        assertTrue(generated.contains("String users = \"roles.users\";"), generated);
    }

    @Test
    void generatesDeepAssociationPathConstants() {
        List<CompileTestUtil.Source> sources = new ArrayList<>();
        sources.add(new CompileTestUtil.Source("demo.User", USER));
        sources.add(new CompileTestUtil.Source("demo.Dept", DEPT));
        sources.add(new CompileTestUtil.Source("demo.Profile", PROFILE));
        sources.add(new CompileTestUtil.Source("demo.Role", ROLE));
        sources.add(new CompileTestUtil.Source("demo.Cond", condition("Dept",
                "    @Select(value = DeptFields.users.profile.nickname, type = SelectTypeEnum.EQ) private String nick;\n")));

        CompileTestUtil.Result r = CompileTestUtil.compile(sources);
        assertTrue(r.success, r.allDiagnostics());

        String generated = generated("demo.DeptFields", r.generatedSources);
        assertTrue(generated.contains("interface users {"), generated);
        assertTrue(generated.contains("interface profile {"), generated);
        assertTrue(generated.contains("String nickname = \"users.profile.nickname\";"), generated);
    }

    @Test
    void generatesAssociationNestedConstantsButSkipsEmbedded() {
        List<CompileTestUtil.Source> sources = new ArrayList<>();
        sources.add(new CompileTestUtil.Source("demo.Customer", CUSTOMER));
        sources.add(new CompileTestUtil.Source("demo.Address", ADDRESS));
        sources.add(new CompileTestUtil.Source("demo.Region", REGION));
        sources.add(new CompileTestUtil.Source("demo.Cond", condition("Customer",
                "    @Select(value = \"region.code\") private String regionCode;\n")));

        CompileTestUtil.Result r = CompileTestUtil.compile(sources);
        assertTrue(r.success, r.allDiagnostics());

        String generated = generated("demo.CustomerFields", r.generatedSources);
        assertTrue(generated.contains("String name = \"name\";"), generated);
        assertTrue(generated.contains("interface region {"), generated);
        assertTrue(generated.contains("String code = \"region.code\";"), generated);
        assertTrue(!generated.contains("address"), "embedded attributes must not be emitted as constants: " + generated);
    }

    @Test
    void generatesDistinctFieldsForSameNamedNestedEntitiesWithoutConditions(@TempDir Path workspace)
            throws IOException, InterruptedException, URISyntaxException, ReflectiveOperationException {
        List<CompileTestUtil.Source> sources = Arrays.asList(
                new CompileTestUtil.Source("demo.Alpha",
                        "import javax.persistence.*;\n" +
                        "public class Alpha {\n" +
                        "    @Entity(name = \"AlphaUser\") public static class User {\n" +
                        "        @Id private Long id;\n" +
                        "        private String username;\n" +
                        "    }\n" +
                        "}\n"),
                new CompileTestUtil.Source("demo.Beta",
                        "import javax.persistence.*;\n" +
                        "public class Beta {\n" +
                        "    @Entity(name = \"BetaUser\") public static class User {\n" +
                        "        @Id private Long id;\n" +
                        "        private String email;\n" +
                        "    }\n" +
                        "}\n"));
        Path jpaApi = artifactPath(Entity.class);
        CompileTestUtil.Result result = CompileTestUtil.compileWithProcessorPath(sources, workspace,
                Collections.singletonList(jpaApi), Arrays.asList(artifactPath(EntityConditionProcessor.class), jpaApi));
        assertTrue(result.success, result.allDiagnostics());
        try (URLClassLoader loader = new URLClassLoader(new URL[]{result.classes.toUri().toURL()})) {
            assertEquals("username", loader.loadClass("demo.Alpha$UserFields").getField("username").get(null));
            assertEquals("email", loader.loadClass("demo.Beta$UserFields").getField("email").get(null));
        }
    }

    @Test
    void respectsSourceVersionForRestrictedAssociationTypeNames() throws IOException, ReflectiveOperationException {
        List<CompileTestUtil.Source> sources = Arrays.asList(
                new CompileTestUtil.Source("demo.HR",
                        "import javax.persistence.*;\n" +
                        "@Entity public class HR {\n" +
                        "    @Id public Long getId() { return null; }\n" +
                        "    @ManyToOne public Region getVar() { return null; }\n" +
                        "    @ManyToOne public Region getYield() { return null; }\n" +
                        "    @ManyToOne public Region getRecord() { return null; }\n" +
                        "    @ManyToOne public Region getSealed() { return null; }\n" +
                        "    @ManyToOne public Region getPermits() { return null; }\n" +
                        "    @ManyToOne public Region getHRFields() { return null; }\n" +
                        "    @ManyToOne public Team getOwner() { return null; }\n" +
                        "}\n"),
                new CompileTestUtil.Source("demo.Team",
                        "import javax.persistence.*;\n" +
                        "@Entity public class Team {\n" +
                        "    @Id public Long getId() { return null; }\n" +
                        "    @ManyToOne public Region getOwner() { return null; }\n" +
                        "    public String getName() { return null; }\n" +
                        "}\n"),
                new CompileTestUtil.Source("demo.Region", REGION));
        CompileTestUtil.Result result = CompileTestUtil.compile(sources, "-source", "17");
        assertTrue(result.success, result.allDiagnostics());
        try (URLClassLoader loader = new URLClassLoader(new URL[]{result.classes.toUri().toURL()})) {
            Class<?> fields = loader.loadClass("demo.HRFields");
            for (String name : Arrays.asList("var", "yield", "record", "sealed", "permits", "HRFields")) {
                assertEquals(name, fields.getField(name).get(null), name);
            }
            Class<?> owner = loader.loadClass("demo.HRFields$owner");
            assertEquals("owner.owner", owner.getField("owner").get(null));
            assertEquals("owner.name", owner.getField("name").get(null));
        }

        List<CompileTestUtil.Source> java8Sources = new ArrayList<>(sources);
        java8Sources.add(new CompileTestUtil.Source("demo.RecordPath",
                "public class RecordPath { public static final String CODE = HRFields.record.code; }"));
        CompileTestUtil.Result java8 = CompileTestUtil.compile(java8Sources, "-source", "8");
        assertTrue(java8.success, java8.allDiagnostics());
        try (URLClassLoader loader = new URLClassLoader(new URL[]{java8.classes.toUri().toURL()})) {
            assertEquals("record.code", loader.loadClass("demo.RecordPath").getField("CODE").get(null));
        }
    }

    @Test
    void preservesExistingTopLevelFieldsType() {
        CompileTestUtil.Result result = CompileTestUtil.compile(Arrays.asList(
                new CompileTestUtil.Source("demo.Region", REGION),
                new CompileTestUtil.Source("demo.RegionFields", "public interface RegionFields {}")));
        assertTrue(result.success, result.allDiagnostics());
        assertTrue(result.allDiagnostics().contains("demo.RegionFields already exists"), result.allDiagnostics());
        assertFalse(result.generatedSources.containsKey("demo.RegionFields"));
    }

    @Test
    void preservesExistingSiblingFieldsType() throws IOException, ReflectiveOperationException {
        CompileTestUtil.Result result = CompileTestUtil.compile(Collections.singletonList(
                new CompileTestUtil.Source("demo.Alpha",
                        "import javax.persistence.*;\n" +
                        "public class Alpha {\n" +
                        "    @Entity public static class User {\n" +
                        "        @Id private Long id;\n" +
                        "        private String name;\n" +
                        "    }\n" +
                        "    public interface UserFields { String manual = \"name\"; }\n" +
                        "}\n")));
        assertTrue(result.success, result.allDiagnostics());
        assertTrue(result.allDiagnostics().contains("WARNING: @EntityCondition: demo.Alpha$UserFields already exists"),
                result.allDiagnostics());
        assertFalse(result.generatedSources.containsKey("demo.Alpha$UserFields"));
        try (URLClassLoader loader = new URLClassLoader(new URL[]{result.classes.toUri().toURL()})) {
            assertEquals("name", loader.loadClass("demo.Alpha$UserFields").getField("manual").get(null));
        }
    }

    @Test
    void discoversProcessorAndConsumesFieldsFromSeparateDomainCompilation(@TempDir Path workspace)
            throws IOException, InterruptedException, URISyntaxException {
        Path helper = artifactPath(EntityConditionProcessor.class);
        Path jpaApi = artifactPath(Entity.class);
        List<Path> helperProcessorPath = Arrays.asList(helper, jpaApi);

        // Register a second processor after the helper to check that it can still see @Entity.
        Path observerServices = workspace.resolve("observer");
        Path descriptor = observerServices.resolve("META-INF/services/javax.annotation.processing.Processor");
        Files.createDirectories(descriptor.getParent());
        Files.write(descriptor, Collections.singletonList(EntityObserver.class.getName()), StandardCharsets.UTF_8);

        List<CompileTestUtil.Source> domainSources = Arrays.asList(
                new CompileTestUtil.Source("domain.User", USER),
                new CompileTestUtil.Source("domain.Dept", DEPT),
                new CompileTestUtil.Source("domain.Profile", PROFILE),
                new CompileTestUtil.Source("domain.Role", ROLE));
        Path observerClasses = artifactPath(EntityObserver.class);
        CompileTestUtil.Result domain = CompileTestUtil.compileWithProcessorPath(
                domainSources, workspace.resolve("domain"), Collections.singletonList(jpaApi),
                Arrays.asList(helper, jpaApi, observerServices, observerClasses));
        assertTrue(domain.success, domain.allDiagnostics());
        assertTrue(domain.allDiagnostics().contains("Observed JPA entity domain.User"), domain.allDiagnostics());

        // Having the helper on the compilation classpath must not enable it as a processor.
        CompileTestUtil.Result withoutHelper = CompileTestUtil.compileWithProcessorPath(
                domainSources, workspace.resolve("without-helper"), Arrays.asList(helper, jpaApi),
                Arrays.asList(jpaApi, observerServices, observerClasses));
        assertTrue(withoutHelper.success, withoutHelper.allDiagnostics());
        assertTrue(withoutHelper.allDiagnostics().contains("Observed JPA entity domain.User"),
                withoutHelper.allDiagnostics());
        assertTrue(withoutHelper.generatedSources.isEmpty(), withoutHelper.generatedSources.keySet().toString());

        List<Path> consumerClassPath = Arrays.asList(domain.classes, helper, jpaApi);
        String domainImports = "import domain.User;\nimport domain.UserFields;\n";
        CompileTestUtil.Result valid = CompileTestUtil.compileWithProcessorPath(
                Collections.singletonList(new CompileTestUtil.Source("consumer.Cond", domainImports
                        + condition("User", "    @Select(value = UserFields.dept.name, type = SelectTypeEnum.LIKE)"
                                + " private String deptName;\n"))),
                workspace.resolve("valid"), consumerClassPath, helperProcessorPath);
        assertTrue(valid.success, valid.allDiagnostics());
        assertTrue(valid.generatedSources.isEmpty(), valid.generatedSources.keySet().toString());

        CompileTestUtil.Result invalid = CompileTestUtil.compileWithProcessorPath(
                Collections.singletonList(new CompileTestUtil.Source("consumer.Cond", domainImports
                        + condition("User", "    @Select(value = UserFields.age, type = SelectTypeEnum.LIKE)"
                                + " private Integer age;\n"))),
                workspace.resolve("invalid"), consumerClassPath, helperProcessorPath);
        assertFalse(invalid.success, invalid.allDiagnostics());
        assertTrue(invalid.allDiagnostics().contains("requires a String attribute"), invalid.allDiagnostics());
    }

    private static Path artifactPath(Class<?> type) throws URISyntaxException {
        return Paths.get(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    public static final class EntityObserver extends AbstractProcessor {
        @Override
        public Set<String> getSupportedAnnotationTypes() {
            return Collections.singleton(Entity.class.getName());
        }

        @Override
        public SourceVersion getSupportedSourceVersion() {
            return SourceVersion.latestSupported();
        }

        @Override
        public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
            for (TypeElement annotation : annotations) {
                for (Element entity : roundEnv.getElementsAnnotatedWith(annotation)) {
                    processingEnv.getMessager().printMessage(Diagnostic.Kind.NOTE, "Observed JPA entity " + entity);
                }
            }
            return true;
        }
    }

    private static String generated(String fqn, Map<String, String> generatedSources) {
        String content = generatedSources.get(fqn);
        assertNotNull(content, "expected generated type " + fqn + ", got " + generatedSources.keySet());
        return content;
    }
}
