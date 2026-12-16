package com.securepay;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs against the in-memory H2 (Oracle mode) DB with the real Flyway migrations. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional   // each test rolls back, so they don't affect each other
class TransferApiTest {

    private static final String ASHA = "SP1000000001";
    private static final String ROHAN = "SP1000000002";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;

    @Test
    void readsSeededAccount() throws Exception {
        mvc.perform(get("/api/v1/accounts/" + ASHA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.holderName").value("Asha Verma"))
                .andExpect(jsonPath("$.balance").value(50000.0));
    }

    @Test
    void transferMovesMoneyAndWritesLedger() throws Exception {
        mvc.perform(transfer(UUID.randomUUID().toString(), ASHA, ROHAN, "1500.50"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.replayed").value(false));

        assertThat(balance(ASHA)).isEqualByComparingTo("48499.50");
        assertThat(balance(ROHAN)).isEqualByComparingTo("21500.50");
        assertLedgerReconciles();
    }

    @Test
    void sameIdempotencyKeyDoesNotPayTwice() throws Exception {
        String key = UUID.randomUUID().toString();
        mvc.perform(transfer(key, ASHA, ROHAN, "1000")).andExpect(status().isCreated());
        mvc.perform(transfer(key, ASHA, ROHAN, "1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replayed").value(true));

        assertThat(balance(ASHA)).isEqualByComparingTo("49000");
    }

    @Test
    void reusedKeyWithDifferentAmountIsRejected() throws Exception {
        String key = UUID.randomUUID().toString();
        mvc.perform(transfer(key, ASHA, ROHAN, "1000")).andExpect(status().isCreated());
        mvc.perform(transfer(key, ASHA, ROHAN, "2000"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    void insufficientFundsIsRejected() throws Exception {
        mvc.perform(transfer(UUID.randomUUID().toString(), ROHAN, ASHA, "150000"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));

        assertThat(balance(ROHAN)).isEqualByComparingTo("20000");
    }

    @Test
    void invalidInputIsRejected() throws Exception {
        mvc.perform(transfer(UUID.randomUUID().toString(), "BAD", ROHAN, "-5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void missingIdempotencyKeyIsRejected() throws Exception {
        mvc.perform(post("/api/v1/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(ASHA, ROHAN, "10")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_HEADER"));
    }

    // ---------- helpers ----------

    private org.springframework.test.web.servlet.RequestBuilder transfer(String key, String from, String to, String amount) {
        return post("/api/v1/transfers")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(from, to, amount));
    }

    private static String body(String from, String to, String amount) {
        return """
               {"fromAccountNo":"%s","toAccountNo":"%s","amount":%s,"remarks":"test"}
               """.formatted(from, to, amount);
    }

    private BigDecimal balance(String accountNo) {
        em.flush();   // send Hibernate's pending UPDATEs to the DB before reading with plain JDBC
        return jdbc.queryForObject("SELECT balance FROM accounts WHERE account_no = ?", BigDecimal.class, accountNo);
    }

    /** For every non-treasury account: balance == credits - debits in the ledger. */
    private void assertLedgerReconciles() {
        em.flush();
        Integer mismatches = jdbc.queryForObject("""
                SELECT COUNT(*) FROM accounts a
                WHERE a.account_no <> 'SP0000000000'
                  AND a.balance <> (SELECT COALESCE(SUM(CASE WHEN l.direction = 'CREDIT' THEN l.amount ELSE -l.amount END), 0)
                                    FROM ledger_entries l WHERE l.account_id = a.id)
                """, Integer.class);
        assertThat(mismatches).isZero();
    }
}
