package io.github.morphling.jpa.processor;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.persistence.Access;
import javax.persistence.AccessType;
import javax.persistence.Basic;
import javax.persistence.Convert;
import javax.persistence.Embeddable;
import javax.persistence.Embedded;
import javax.persistence.EmbeddedId;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.ManyToMany;
import javax.persistence.ManyToOne;
import javax.persistence.MappedSuperclass;
import javax.persistence.OneToMany;
import javax.persistence.OneToOne;
import javax.persistence.Transient;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shared JPA attribute discovery for path validation and generation of
 * {@code <Entity>Fields} constants.
 *
 * @author anyifei
 */
final class EntityModel {

    private static final String JPA_PACKAGE = Id.class.getPackage().getName() + ".";

    private final Elements elements;
    private final Types types;
    private final TypeMirror collectionErasure;
    private final Map<TypeElement, Map<String, Attribute>> attributes = new HashMap<>();

    EntityModel(ProcessingEnvironment env) {
        this.elements = env.getElementUtils();
        this.types = env.getTypeUtils();
        this.collectionErasure = types.erasure(elements.getTypeElement("java.util.Collection").asType());
    }

    Collection<Attribute> persistentAttributes(TypeElement owner) {
        return attributes.computeIfAbsent(owner, this::discoverAttributes).values();
    }

    Attribute findAttribute(TypeElement owner, String name) {
        return attributes.computeIfAbsent(owner, this::discoverAttributes).get(name);
    }

    private Map<String, Attribute> discoverAttributes(TypeElement owner) {
        List<TypeElement> hierarchy = new ArrayList<>();
        for (TypeElement type = owner; type != null; type = declaredType(type.getSuperclass())) {
            if (type.getAnnotation(Entity.class) != null || type.getAnnotation(MappedSuperclass.class) != null) {
                hierarchy.add(type);
            }
        }
        AccessType defaultAccess = defaultAccess(hierarchy);
        Map<String, Attribute> result = new LinkedHashMap<>();
        for (TypeElement type : hierarchy) {
            AccessType explicit = access(type);
            AccessType mode = explicit != null ? explicit : defaultAccess;
            Map<String, Element> selected = new LinkedHashMap<>();
            for (Element member : type.getEnclosedElements()) {
                String name = attributeName(member);
                if (name == null) {
                    continue;
                }
                AccessType kind = memberAccess(member);
                AccessType override = access(member);
                if (override != null ? override != kind : kind != mode) {
                    continue;
                }
                Element previous = selected.get(name);
                if (previous == null || preferred(member, previous, mode)) {
                    selected.put(name, member);
                }
            }
            for (Map.Entry<String, Element> entry : selected.entrySet()) {
                Element member = entry.getValue();
                if (isTransient(member)) {
                    continue;
                }
                String name = entry.getKey();
                Attribute existing = result.get(name);
                // An overriding Java getter still reads the mapping declared by its mapped ancestor.
                if (existing == null || overrides(existing.member, member, owner)) {
                    TypeMirror typeInOwner = types.asMemberOf((DeclaredType) owner.asType(), member);
                    TypeMirror attributeType = member.getKind() == ElementKind.METHOD
                            ? ((ExecutableType) typeInOwner).getReturnType() : typeInOwner;
                    result.put(name, new Attribute(name, member, attributeType));
                }
            }
        }
        return result;
    }

    private static AccessType defaultAccess(List<TypeElement> hierarchy) {
        AccessType mappingAccess = null;
        AccessType explicitIdAccess = null;
        for (int i = hierarchy.size() - 1; i >= 0; i--) {
            TypeElement type = hierarchy.get(i);
            AccessType classAccess = access(type);
            for (Element member : type.getEnclosedElements()) {
                if (attributeName(member) == null || isTransient(member)) {
                    continue;
                }
                AccessType kind = memberAccess(member);
                AccessType override = access(member);
                boolean id = member.getAnnotation(Id.class) != null
                        || member.getAnnotation(EmbeddedId.class) != null;
                if (classAccess == null && override == null) {
                    if (id) {
                        return kind;
                    }
                    if (mappingAccess == null && hasMapping(member)) {
                        mappingAccess = kind;
                    }
                } else if (id && explicitIdAccess == null && kind == (override != null ? override : classAccess)) {
                    explicitIdAccess = classAccess != null ? classAccess : kind;
                }
            }
        }
        if (mappingAccess != null) {
            return mappingAccess;
        }
        return explicitIdAccess != null ? explicitIdAccess : AccessType.FIELD;
    }

    private static boolean hasMapping(Element member) {
        for (AnnotationMirror annotation : member.getAnnotationMirrors()) {
            String name = ((TypeElement) annotation.getAnnotationType().asElement()).getQualifiedName().toString();
            if (name.startsWith(JPA_PACKAGE)) {
                // The caller has already ruled out @Transient and explicit @Access.
                return true;
            }
        }
        return false;
    }

    private static AccessType access(Element member) {
        Access annotation = member.getAnnotation(Access.class);
        return annotation == null ? null : annotation.value();
    }

    private static AccessType memberAccess(Element member) {
        return member.getKind() == ElementKind.FIELD ? AccessType.FIELD : AccessType.PROPERTY;
    }

    private static boolean preferred(Element candidate, Element previous, AccessType mode) {
        boolean opposite = memberAccess(candidate) != mode;
        if (memberAccess(candidate) != memberAccess(previous)) {
            // An explicitly selected member takes precedence over the class default.
            return opposite;
        }
        if (access(candidate) != access(previous)) {
            return access(candidate) != null;
        }
        return candidate.getSimpleName().toString().startsWith("is")
                && !previous.getSimpleName().toString().startsWith("is");
    }

    private boolean overrides(Element sub, Element ancestor, TypeElement owner) {
        return sub.getKind() == ElementKind.METHOD && ancestor.getKind() == ElementKind.METHOD
                && elements.overrides((ExecutableElement) sub, (ExecutableElement) ancestor, owner);
    }

    private static boolean isTransient(Element member) {
        return member.getModifiers().contains(Modifier.TRANSIENT) || member.getAnnotation(Transient.class) != null;
    }

    private static String attributeName(Element member) {
        Set<Modifier> modifiers = member.getModifiers();
        if (modifiers.contains(Modifier.STATIC) || modifiers.contains(Modifier.FINAL)) {
            return null;
        }
        if (member.getKind() == ElementKind.FIELD) {
            return member.getSimpleName().toString();
        }
        if (member.getKind() != ElementKind.METHOD
                || !(modifiers.contains(Modifier.PUBLIC) || modifiers.contains(Modifier.PROTECTED))) {
            return null;
        }
        ExecutableElement method = (ExecutableElement) member;
        TypeKind returnKind = method.getReturnType().getKind();
        if (!method.getParameters().isEmpty() || returnKind == TypeKind.VOID) {
            return null;
        }
        String name = method.getSimpleName().toString();
        int prefix;
        if (name.startsWith("get") && name.length() > 3) {
            prefix = 3;
        } else if (name.startsWith("is") && name.length() > 2 && returnKind == TypeKind.BOOLEAN) {
            prefix = 2;
        } else {
            return null;
        }
        // JavaBeans decapitalization preserves initialisms such as getURL() -> URL.
        if (name.length() > prefix + 1 && Character.isUpperCase(name.charAt(prefix))
                && Character.isUpperCase(name.charAt(prefix + 1))) {
            return name.substring(prefix);
        }
        return Character.toLowerCase(name.charAt(prefix)) + name.substring(prefix + 1);
    }

    boolean isAssociation(Attribute attribute) {
        Element member = attribute.member;
        return member.getAnnotation(OneToOne.class) != null
                || member.getAnnotation(ManyToOne.class) != null
                || member.getAnnotation(OneToMany.class) != null
                || member.getAnnotation(ManyToMany.class) != null;
    }

    boolean isEmbedded(Attribute attribute) {
        Element member = attribute.member;
        if (member.getAnnotation(Embedded.class) != null || member.getAnnotation(EmbeddedId.class) != null) {
            return true;
        }
        TypeElement type = declaredType(attribute.type);
        if (type == null || type.getAnnotation(Embeddable.class) == null || member.getAnnotation(Basic.class) != null) {
            return false;
        }
        Convert convert = member.getAnnotation(Convert.class);
        return convert == null || convert.disableConversion() || !convert.attributeName().isEmpty();
    }

    /** Returns the target of an association, when its declared type can be resolved. */
    TypeElement navigate(Attribute attribute) {
        TypeMirror type = attribute.type;
        if (type.getKind() == TypeKind.ARRAY) {
            return declaredType(((ArrayType) type).getComponentType());
        }
        if (isCollection(type)) {
            List<? extends TypeMirror> arguments = ((DeclaredType) type).getTypeArguments();
            return arguments.isEmpty() ? null : declaredType(arguments.get(0));
        }
        return declaredType(type);
    }

    boolean isCollection(TypeMirror type) {
        return type.getKind() == TypeKind.DECLARED && types.isAssignable(types.erasure(type), collectionErasure);
    }

    private static TypeElement declaredType(TypeMirror type) {
        return type.getKind() == TypeKind.DECLARED ? (TypeElement) ((DeclaredType) type).asElement() : null;
    }

    static final class Attribute {
        private final String name;
        private final Element member;
        private final TypeMirror type;

        private Attribute(String name, Element member, TypeMirror type) {
            this.name = name;
            this.member = member;
            this.type = type;
        }

        String name() {
            return name;
        }

        TypeMirror type() {
            return type;
        }
    }
}
