package io.github.morphling.jpa.core;

import javax.persistence.criteria.CriteriaQuery;

/**
 * Distinct stage.
 *
 * <p>Enables {@code distinct(true)} to avoid duplicate rows produced by joins,
 * unless a data query already groups by the root entity.</p>
 *
 * @author anyifei
 */
public final class SetDistinctStage implements SpecificationStage {

    @Override
    public void process(SpecificationContext context) {
        CriteriaQuery<?> query = context.getQuery();
        if (QueryOrdering.isCountQuery(query) || !QueryOrdering.groupsByRoot(context.getRoot(), query.getGroupList())) {
            query.distinct(true);
        }
    }
}
