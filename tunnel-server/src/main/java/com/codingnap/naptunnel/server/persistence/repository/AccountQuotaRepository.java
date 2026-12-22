package com.codingnap.naptunnel.server.persistence.repository;

import com.codingnap.naptunnel.server.persistence.entity.AccountQuotaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountQuotaRepository extends JpaRepository<AccountQuotaEntity, Long> {
}
