package io.github.morphling.jpa.core;

import javax.persistence.criteria.From;
import javax.persistence.criteria.Join;
import javax.persistence.criteria.JoinType;
import javax.persistence.criteria.Root;
import javax.persistence.metamodel.Attribute;
import javax.persistence.metamodel.ManagedType;
import javax.persistence.metamodel.SingularAttribute;
import javax.persistence.metamodel.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Shared resolver for dotted paths (e.g. {@code "dept.name"}).
 *
 * <p>Resolves a dotted path into the {@link From} owning the leaf field, creating
 * (and caching) one {@link Join} per parent, association and join type. Used by
 * the condition processor, the ordering stage and the {@code Sort} adapter so
 * every path-aware feature shares the same join semantics.</p>
 *
 * @author anyifei
 */
public final class JoinResolver {

    private static final JoinType[] DEFAULT_JOIN_TYPES = {JoinType.LEFT};

    private JoinResolver() {
    }

    /**
     * Resolves a dotted path and returns the {@code From} owning the leaf field
     * (the root for single-segment paths).
     *
     * @param root      the query root the path starts from
     * @param joinCache per-query join cache, shared across callers for the same root
     * @param dottedPath the path, e.g. {@code "dept.name"}
     * @param joinTypes per-association join types; defaults to LEFT when empty or
     *                  null, and uses the first type at every hop when the number
     *                  of types does not match the number of association hops
     */
    public static From<?, ?> resolve(Root<?> root, Map<String, Join<?, ?>> joinCache,
                                     String dottedPath, JoinType[] joinTypes) {
        List<String> segments = split(dottedPath);
        if (segments.size() < 2) {
            return root;
        }
        JoinType[] types = joinTypes == null || joinTypes.length == 0 ? DEFAULT_JOIN_TYPES : joinTypes;
        From<?, ?> current = root;
        boolean useSingleJoinType = types.length != segments.size() - 1;
        JoinType defaultJoinType = types[0];
        StringBuilder prefix = new StringBuilder();

        for (int i = 0; i < segments.size() - 1; i++) {
            String association = segments.get(i);
            JoinType joinType = useSingleJoinType ? defaultJoinType : types[i];
            // Include the typed ancestors, not only the type of this hop.
            prefix.append(joinType.name()).append(':').append(association).append('.');
            String joinKey = prefix.toString();
            Join<?, ?> join = joinCache.get(joinKey);
            if (join == null || join.getParent() != current || join.getJoinType() != joinType) {
                join = current.join(association, joinType);
                joinCache.put(joinKey, join);
            }
            current = join;
        }
        return current;
    }

    /**
     * Detects collection joins on a sort path without changing the query.
     */
    static boolean hasPluralJoin(Root<?> root, String dottedPath) {
        if (dottedPath.indexOf('.') < 0) {
            return false;
        }
        List<String> segments = split(dottedPath);
        ManagedType<?> model = root.getModel();
        for (int i = 0; i < segments.size() - 1; i++) {
            Attribute<?, ?> attribute = model.getAttribute(segments.get(i));
            if (attribute.isCollection()) {
                return true;
            }
            Type<?> type = ((SingularAttribute<?, ?>) attribute).getType();
            if (!(type instanceof ManagedType<?>)) {
                return false;
            }
            model = (ManagedType<?>) type;
        }
        return false;
    }

    /**
     * Returns the last segment of a dotted path (the leaf field name).
     */
    public static String lastSegment(String dottedPath) {
        int idx = dottedPath.lastIndexOf('.');
        return idx >= 0 ? dottedPath.substring(idx + 1) : dottedPath;
    }

    /**
     * Splits a path by {@code .}, ignoring empty segments.
     */
    public static List<String> split(String value) {
        List<String> result = new ArrayList<>();
        if (value == null || value.isEmpty()) {
            return result;
        }
        for (String part : value.split("\\.")) {
            if (!part.isEmpty()) {
                result.add(part);
            }
        }
        return result;
    }
}
