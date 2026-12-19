package io.github.morphling.jpa.processor;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntityConditionProcessorAccessTest {

    private static final CompileTestUtil.Source DEPT = entitySource("Dept",
            "@Entity public class Dept {\n" +
            "    @Id private Long id;\n" +
            "    private String code;\n" +
            "}\n");

    private static final CompileTestUtil.Source MAPPED = entitySource("Mapped",
            "@MappedSuperclass public class Mapped<T> {\n" +
            "    private Long key;\n" +
            "    private T link;\n" +
            "    private java.util.List<T> links;\n" +
            "    @Id protected Long getId() { return key; }\n" +
            "    protected void setId(Long id) { key = id; }\n" +
            "    @ManyToOne public T getDepartment() { return link; }\n" +
            "    public void setDepartment(T department) { link = department; }\n" +
            "    @OneToMany public java.util.List<T> getDepartments() { return links; }\n" +
            "    public void setDepartments(java.util.List<T> departments) { links = departments; }\n" +
            "}\n");

    private static final CompileTestUtil.Source PLAIN = entitySource("Plain",
            "public class Plain extends Mapped<Dept> {\n" +
            "    protected String ordinaryField;\n" +
            "    public String getOrdinaryGetter() { return ordinaryField; }\n" +
            "    public void setOrdinaryGetter(String value) { ordinaryField = value; }\n" +
            "}\n");

    private static final CompileTestUtil.Source ACCOUNT = entitySource("Account",
            "@Entity public class Account extends Plain {\n" +
            "    private String backingUrl;\n" +
            "    private transient boolean current;\n" +
            "    private String fallback;\n" +
            "    public String getURL() { return backingUrl; }\n" +
            "    public void setURL(String url) { backingUrl = url; }\n" +
            "    public boolean isActive() { return current; }\n" +
            "    public void setActive(boolean active) { current = active; }\n" +
            "    public String getDefault() { return fallback; }\n" +
            "    public void setDefault(String value) { fallback = value; }\n" +
            "    @Override public Dept getDepartment() { return super.getDepartment(); }\n" +
            "    @Transient public String getDerived() { return \"derived\"; }\n" +
            "    public static String getStaticOnly() { return \"static\"; }\n" +
            "    public String getWithArgument(int i) { return \"argument\"; }\n" +
            "    public void getVoidResult() {}\n" +
            "    public Boolean isBoxedOnly() { return Boolean.TRUE; }\n" +
            "    private String getPrivateOnly() { return \"private\"; }\n" +
            "}\n");

    private static final CompileTestUtil.Source RECORD = entitySource("RecordEntity",
            "@Entity @Access(AccessType.FIELD) public class RecordEntity extends Account {\n" +
            "    private Integer count;\n" +
            "    private transient String javaTransient;\n" +
            "    @Transient private String jpaTransient;\n" +
            "    private static String staticField;\n" +
            "    private final String finalField = \"constant\";\n" +
            "    private transient Dept primaryDepartment;\n" +
            "    @Access(AccessType.PROPERTY) @ManyToOne\n" +
            "    public Dept getPrimaryDepartment() { return primaryDepartment; }\n" +
            "    public void setPrimaryDepartment(Dept department) { primaryDepartment = department; }\n" +
            "    public String getUnmappedGetter() { return \"ignored\"; }\n" +
            "}\n");

    private static final CompileTestUtil.Source SNAPSHOT = entitySource("Snapshot",
            "@Entity @Access(AccessType.PROPERTY) public class Snapshot {\n" +
            "    private Long key;\n" +
            "    @Access(AccessType.FIELD) @ManyToOne private Dept billing;\n" +
            "    @Id public Long getId() { return key; }\n" +
            "    public void setId(Long id) { key = id; }\n" +
            "    @Transient public Dept getBilling() { return billing; }\n" +
            "    public void setBilling(Dept dept) { billing = dept; }\n" +
            "}\n");

    private static final CompileTestUtil.Source LOCATION = entitySource("Location",
            "@Embeddable public class Location implements java.io.Serializable {\n" +
            "    private String city;\n" +
            "    public String getCity() { return city; }\n" +
            "    public void setCity(String value) { city = value; }\n" +
            "}\n");

    private static final CompileTestUtil.Source PLACE = entitySource("Place",
            "@Entity public class Place {\n" +
            "    private Location key;\n" +
            "    private Location address;\n" +
            "    private String label;\n" +
            "    @EmbeddedId public Location getId() { return key; }\n" +
            "    public void setId(Location id) { key = id; }\n" +
            "    public Location getLocation() { return address; }\n" +
            "    public void setLocation(Location location) { address = location; }\n" +
            "    public String getName() { return label; }\n" +
            "    public void setName(String name) { label = name; }\n" +
            "}\n");

    @Test
    void inheritedPropertyAccessUsesLogicalNamesAndResolvedGetterTypes() {
        CompileTestUtil.Result result = compile("Account",
                "    @Select(value = AccountFields.id) private Long id;\n" +
                "    @Select(value = AccountFields.URL) private String url;\n" +
                "    @Select(value = AccountFields.active) private Boolean active;\n" +
                "    @Select(value = AccountFields.department.code) private String departmentCode;\n" +
                "    @Select(value = AccountFields.departments.code) private String departmentsCode;\n" +
                "    @Select(value = \"default\") private String fallback;\n" +
                "    @OrderBy(value = AccountFields.department.code) private Boolean sortDepartment;\n",
                DEPT, MAPPED, PLAIN, ACCOUNT);
        assertTrue(result.success, result.allDiagnostics());
        String generated = result.generatedSources.get("demo.AccountFields");
        assertFalse(generated.contains("backingUrl"), generated);
        assertFalse(generated.contains("ordinaryGetter"), generated);
    }

    @Test
    void propertyAccessRejectsOrdinaryAncestorsAndNonpersistentGetters() {
        String[] invalid = {"ordinaryField", "ordinaryGetter", "backingUrl", "derived", "staticOnly",
                "withArgument", "voidResult", "boxedOnly", "privateOnly", "getURL", "class"};
        CompileTestUtil.Result result = compile("Account", invalidSelections(invalid) +
                "    @OrderBy(value = \"departments\") private Boolean sortDepartments;\n" +
                "    @Select(value = \"URL\") private Integer incompatibleUrl;\n",
                DEPT, MAPPED, PLAIN, ACCOUNT);
        assertMissing(result, invalid);
        assertTrue(result.allDiagnostics().contains("to-many collection attribute \"departments\""),
                result.allDiagnostics());
        assertTrue(result.diagnostics.stream().anyMatch(d -> d.contains("not compatible") && d.contains("path \"URL\"")),
                result.allDiagnostics());
    }

    @Test
    void explicitFieldAndPropertyAccessCanBeMixedWithoutLosingInheritedMappings() {
        CompileTestUtil.Source snapshotCondition = condition("Snapshot",
                "    @Select(value = SnapshotFields.billing.code) private String billingCode;\n");
        CompileTestUtil.Result result = compile("RecordEntity",
                "    @Select(value = RecordEntityFields.count) private Integer count;\n" +
                "    @Select(value = RecordEntityFields.URL) private String url;\n" +
                "    @Select(value = RecordEntityFields.primaryDepartment.code) private String departmentCode;\n",
                DEPT, MAPPED, PLAIN, ACCOUNT, RECORD, SNAPSHOT, snapshotCondition);
        assertTrue(result.success, result.allDiagnostics());
        String generated = result.generatedSources.get("demo.RecordEntityFields");
        assertFalse(generated.contains("javaTransient"), generated);
        assertFalse(generated.contains("unmappedGetter"), generated);
    }

    @Test
    void fieldAccessRejectsJavaAndJpaTransientFieldsAndUnselectedGetters() {
        String[] invalid = {"javaTransient", "jpaTransient", "staticField", "finalField",
                "ordinaryField", "unmappedGetter"};
        assertMissing(compile("RecordEntity", invalidSelections(invalid), DEPT, MAPPED, PLAIN, ACCOUNT, RECORD),
                invalid);
    }

    @Test
    void embeddedIdGetterInfersPropertyAccessWithoutGeneratingEmbeddedConstants() {
        CompileTestUtil.Result result = compile("Place",
                "    @Select(value = PlaceFields.name) private String name;\n", LOCATION, PLACE);
        assertTrue(result.success, result.allDiagnostics());
        String generated = result.generatedSources.get("demo.PlaceFields");
        assertFalse(generated.contains(" = \"id\";"), generated);
        assertFalse(generated.contains(" = \"location\";"), generated);
    }

    @Test
    void embeddedGetterCannotBeAnIntermediatePathSegment() {
        CompileTestUtil.Result result = compile("Place",
                "    @Select(value = \"id.city\") private String keyCity;\n" +
                "    @Select(value = \"location.city\") private String city;\n", LOCATION, PLACE);
        assertFalse(result.success, result.allDiagnostics());
        for (String path : Arrays.asList("id.city", "location.city")) {
            assertTrue(result.diagnostics.stream().anyMatch(d -> d.contains("path \"" + path + "\"")
                    && d.contains("embedded paths are not supported")), result.allDiagnostics());
        }
    }

    private static CompileTestUtil.Source entitySource(String name, String body) {
        return new CompileTestUtil.Source("demo." + name, "import javax.persistence.*;\n" + body);
    }

    private static CompileTestUtil.Source condition(String entity, String body) {
        return new CompileTestUtil.Source("demo." + entity + "Condition",
                "import io.github.morphling.jpa.annotation.*;\n" +
                "@EntityCondition(entity = " + entity + ".class) public class " + entity + "Condition {\n" +
                body + "}\n");
    }

    private static CompileTestUtil.Result compile(String entity, String body, CompileTestUtil.Source... sources) {
        List<CompileTestUtil.Source> inputs = new ArrayList<>(Arrays.asList(sources));
        inputs.add(condition(entity, body));
        return CompileTestUtil.compile(inputs);
    }

    private static String invalidSelections(String[] names) {
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < names.length; i++) {
            body.append("    @Select(value = \"").append(names[i]).append("\") private String invalid")
                    .append(i).append(";\n");
        }
        return body.toString();
    }

    private static void assertMissing(CompileTestUtil.Result result, String... names) {
        assertFalse(result.success, result.allDiagnostics());
        for (String name : names) {
            assertTrue(result.allDiagnostics().contains("field \"" + name + "\" not found"), result.allDiagnostics());
        }
    }
}
