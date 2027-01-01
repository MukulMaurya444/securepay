package com.securepay.repository;

import com.securepay.domain.Account;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByAccountNo(String accountNo);

    /**
     * SELECT ... FOR UPDATE: locks the row until the transaction commits,
     * so two concurrent transfers can't both spend the same balance.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.accountNo = :accountNo")
    Optional<Account> findByAccountNoForUpdate(@Param("accountNo") String accountNo);

    /** Next value from the account_no_seq sequence (V4). Native SQL: works on Oracle and H2. */
    @Query(value = "SELECT account_no_seq.NEXTVAL FROM dual", nativeQuery = true)
    Number nextAccountNumber();

    /** Finds the account only if it belongs to this user (the core of the IDOR check). */
    Optional<Account> findByAccountNoAndOwnerId(String accountNo, Long ownerId);

    /** All accounts of a user, oldest first, for GET /accounts/me. */
    List<Account> findByOwnerIdOrderByIdAsc(Long ownerId);
}
