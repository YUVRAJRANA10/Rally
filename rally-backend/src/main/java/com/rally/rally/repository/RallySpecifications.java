package com.rally.rally.repository;

import com.rally.rally.domain.OpenRole;
import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public final class RallySpecifications {

    private RallySpecifications() {
    }

    public static Specification<Rally> publicDiscovery(
            String search,
            RallyCategory category,
            RallyStatus status,
            RecruitmentStatus recruitmentStatus,
            Collection<Integer> skillIds) {

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            predicates.add(cb.isTrue(root.get("isPublic")));
            predicates.add(cb.equal(root.get("status"), status != null ? status : RallyStatus.ACTIVE));

            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }

            if (recruitmentStatus != null) {
                predicates.add(cb.equal(root.get("recruitmentStatus"), recruitmentStatus));
            }

            if (StringUtils.hasText(search)) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }

            if (skillIds != null && !skillIds.isEmpty()) {
                Subquery<Integer> subquery = query.subquery(Integer.class);
                Root<OpenRole> roleRoot = subquery.from(OpenRole.class);
                Join<OpenRole, Integer> skillJoin = roleRoot.join("requiredSkillIds");
                subquery.select(cb.literal(1))
                        .where(
                                cb.equal(roleRoot.get("rally"), root),
                                skillJoin.in(skillIds)
                        );
                predicates.add(cb.exists(subquery));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
