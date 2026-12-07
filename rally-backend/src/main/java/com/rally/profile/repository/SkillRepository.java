package com.rally.profile.repository;

import com.rally.profile.domain.Skill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SkillRepository extends JpaRepository<Skill, Integer> {

    List<Skill> findAllByOrderByNameAsc();

    List<Skill> findByNameContainingIgnoreCaseOrderByNameAsc(String query);

    List<Skill> findAllByIdIn(Collection<Integer> ids);
}
