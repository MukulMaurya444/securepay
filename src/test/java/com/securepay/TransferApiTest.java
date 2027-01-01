package com.securepay;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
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
    private static final String ASHA_ID = "2";    // seed order: treasury=1, Asha=2, Rohan=3
    private static final String ROHAN_ID = "3";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;

    // ---------- security ----------

    @Test
    void requestWithoutTokenIsRejected() throws Exception {
        mvc.perform(get("/api/v1/accounts/" + ASHA))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cannotReadSomeoneElsesAccount() throws Exception {
        mvc.perform(get("/api/v1/accounts/" + ROHAN).with(as(ASHA_ID)))
                .andExpect(status().isNotFound());
    }

    @Test
    void cannotTransferFromSomeoneElsesAccount() throws Exception {
        mvc.perform(transfer(UUID.randomUUID().toString(), ROHAN, ASHA, "100").with(as(ASHA_ID)))
                .andExpect(status().isNotFound());

        assertThat(balance(ROHAN)).isEqualByComparingTo("20000");
    }

    // ---------- accounts ----------

    @Test
    void readsOwnAccount() throws Exception {
        mvc.perform(get("/api/v1/accounts/" + ASHA).with(as(ASHA_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.holderName").value("Asha Verma"))
                .andExpect(jsonPath("$.balance").value(50000.0));
    }

    @Test
    void listsOnlyMyAccounts() throws Exception {
        mvc.perform(get("/api/v1/accounts/me").with(as(ASHA_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].accountNo").value(ASHA));
    }

    // ---------- transfers ----------

    @Test
    void transferMovesMoneyAndWritesLedger() throws Exception {
        mvc.perform(transfer(UUID.randomUUID().toString(), ASHA, ROHAN, "1500.50").with(as(ASHA_ID)))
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
        mvc.perform(transfer(key, ASHA, ROHAN, "1000").with(as(ASHA_ID))).andExpect(status().isCreated());
        mvc.perform(transfer(key, ASHA, ROHAN, "1000").with(as(ASHA_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replayed").value(true));

        assertThat(balance(ASHA)).isEqualByComparingTo("49000");
    }

    @Test
    void reusedKeyWithDifferentAmountIsRejected() throws Exception {
        String key = UUID.randomUUID().toString();
        mvc.perform(transfer(key, ASHA, ROHAN, "1000").with(as(ASHA_ID))).andExpect(status().isCreated());
        mvc.perform(transfer(key, ASHA, ROHAN, "2000").with(as(ASHA_ID)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    void insufficientFundsIsRejected() throws Exception {
        mvc.perform(transfer(UUID.randomUUID().toString(), ROHAN, ASHA, "150000").with(as(ROHAN_ID)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));

        assertThat(balance(ROHAN)).isEqualByComparingTo("20000");
    }

    @Test
    void invalidInputIsRejected() throws Exception {
        mvc.perform(transfer(UUID.randomUUID().toString(), "BAD", ROHAN, "-5").with(as(ASHA_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void missingIdempotencyKeyIsRejected() throws Exception {
        mvc.perform(post("/api/v1/transfers")
                        .with(as(ASHA_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(ASHA, ROHAN, "10")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_HEADER"));
    }

    // ---------- helpers ----------

    /** Pretends the request carries a valid JWT for this user id, without a real login. */
    private static RequestPostProcessor as(String userId) {
        return jwt().jwt(token -> token.subject(userId));
    }

    private MockHttpServletRequestBuilder transfer(String key, String from, String to, String amount) {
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