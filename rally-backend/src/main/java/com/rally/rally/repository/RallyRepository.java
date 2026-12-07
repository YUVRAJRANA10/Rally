package com.rally.rally.repository;

import com.rally.rally.domain.Rally;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface RallyRepository extends JpaRepository<Rally, UUID>, JpaSpecificationExecutor<Rally> {
}
