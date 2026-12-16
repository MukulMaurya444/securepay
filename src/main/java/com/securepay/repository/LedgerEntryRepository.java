package com.securepay.repository;

import com.securepay.domain.LedgerEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    /** Account statement, newest first. EntityGraph avoids an N+1 query for each transfer. */
    @EntityGraph(attributePaths = "transfer")
    Page<LedgerEntry> findByAccountIdOrderByIdDesc(Long accountId, Pageable pageable);
}
