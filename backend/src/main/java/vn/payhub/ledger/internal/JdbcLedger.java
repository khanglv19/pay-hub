package vn.payhub.ledger.internal;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.ledger.AccountRef;
import vn.payhub.ledger.InsufficientFundsException;
import vn.payhub.ledger.JournalRequest;
import vn.payhub.ledger.JournalRequest.Line;
import vn.payhub.ledger.JournalRequest.Side;
import vn.payhub.ledger.Ledger;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;

/** Dùng SQL trực tiếp để thấy rõ từng câu lệnh và từng khóa. */
@Service
class JdbcLedger implements Ledger {

    private static final int ORA_LOCK_WAIT_TIMEOUT = 30006;

    private final JdbcClient jdbc;

    JdbcLedger(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void openWallet(long userId) {
        jdbc.sql("""
                INSERT INTO lg_accounts (code, account_type, normal_side, owner_user_id, balance)
                VALUES (:code, 'USER_WALLET', 'C', :userId, 0)""")
                .param("code", AccountRef.wallet(userId).code())
                .param("userId", userId)
                .update();
    }

    @Override
    @Transactional(readOnly = true)
    public Money walletBalance(long userId) {
        return jdbc.sql("SELECT balance FROM lg_accounts WHERE owner_user_id = :userId")
                .param("userId", userId)
                .query(BigDecimal.class)
                .optional()
                .map(Money::new)
                .orElseThrow(() -> ApiException.notFound("WALLET_NOT_FOUND", "Không tìm thấy ví."));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockWallets(Collection<Long> userIds) {
        Map<String, Wallet> wallets = lock(userIds.stream().map(AccountRef::wallet).toList());
        if (wallets.values().stream().anyMatch(wallet -> !"ACTIVE".equals(wallet.status))) {
            throw ApiException.forbidden("WALLET_LOCKED", "Ví đang bị khóa, không thể giao dịch.");
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void post(JournalRequest request) {
        Map<String, Long> systemAccounts = new HashMap<>();
        Map<String, Wallet> wallets = lock(request.lines().stream().map(Line::account)
                .filter(AccountRef.Wallet.class::isInstance).toList());

        GeneratedKeyHolder journalKey = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO lg_journals (reference, kind) VALUES (:reference, :kind)")
                .param("reference", request.reference())
                .param("kind", request.kind())
                .update(journalKey, "ID");
        long journalId = journalKey.getKeyAs(BigDecimal.class).longValueExact();

        for (Line line : request.lines()) {
            String code = line.account().code();
            Wallet wallet = wallets.get(code);
            if (wallet == null) {
                long accountId = systemAccounts.computeIfAbsent(code, this::accountId);
                insertEntry(journalId, accountId, line, null);
            } else {
                wallet.apply(line);
                insertEntry(journalId, wallet.id, line, wallet.balance);
            }
        }
        wallets.values().forEach(this::saveBalance);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isWalletLocked(long userId) {
        return "LOCKED".equals(jdbc.sql("SELECT status FROM lg_accounts WHERE owner_user_id = :userId")
                .param("userId", userId).query(String.class).single());
    }

    @Override
    @Transactional
    public void setWalletLocked(long userId, boolean locked) {
        jdbc.sql("UPDATE lg_accounts SET status = :status WHERE owner_user_id = :userId")
                .param("status", locked ? "LOCKED" : "ACTIVE")
                .param("userId", userId)
                .update();
    }

    /** Khóa từng dòng một theo id tăng dần: hai người chuyển cho nhau cùng lúc sẽ xếp hàng, không deadlock. */
    private Map<String, Wallet> lock(List<AccountRef> refs) {
        List<String> codes = refs.stream().map(AccountRef::code).distinct().toList();
        if (codes.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = jdbc.sql("SELECT id FROM lg_accounts WHERE code IN (:codes) ORDER BY id")
                .param("codes", codes)
                .query(Long.class)
                .list();
        if (ids.size() != codes.size()) {
            throw ApiException.notFound("WALLET_NOT_FOUND", "Không tìm thấy ví.");
        }
        Map<String, Wallet> locked = new HashMap<>();
        for (Long id : ids) {
            Wallet wallet = lockOne(id);
            locked.put(wallet.code, wallet);
        }
        return locked;
    }

    private Wallet lockOne(long id) {
        try {
            return jdbc.sql("SELECT id, code, status, balance FROM lg_accounts WHERE id = :id FOR UPDATE WAIT 10")
                    .param("id", id)
                    .query((rs, row) -> new Wallet(rs.getLong("id"), rs.getString("code"), rs.getString("status"),
                            new Money(rs.getBigDecimal("balance"))))
                    .single();
        } catch (DataAccessException e) {
            if (e.getMostSpecificCause() instanceof SQLException sql && sql.getErrorCode() == ORA_LOCK_WAIT_TIMEOUT) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "WALLET_BUSY",
                        "Ví đang có nhiều giao dịch cùng lúc, vui lòng thử lại.");
            }
            throw e;
        }
    }

    private long accountId(String code) {
        return jdbc.sql("SELECT id FROM lg_accounts WHERE code = :code").param("code", code).query(Long.class).single();
    }

    private void insertEntry(long journalId, long accountId, Line line, Money balanceAfter) {
        jdbc.sql("""
                INSERT INTO lg_entries (journal_id, account_id, side, amount, balance_after)
                VALUES (:journalId, :accountId, :side, :amount, :balanceAfter)""")
                .param("journalId", journalId)
                .param("accountId", accountId)
                .param("side", line.side().dbValue())
                .param("amount", line.amount().value())
                .param("balanceAfter", balanceAfter == null ? null : balanceAfter.value(), java.sql.Types.NUMERIC)
                .update();
    }

    private void saveBalance(Wallet wallet) {
        jdbc.sql("UPDATE lg_accounts SET balance = :balance WHERE id = :id")
                .param("balance", wallet.balance.value())
                .param("id", wallet.id)
                .update();
    }

    private static final class Wallet {

        private final long id;
        private final String code;
        private final String status;
        private Money balance;

        private Wallet(long id, String code, String status, Money balance) {
            this.id = id;
            this.code = code;
            this.status = status;
            this.balance = balance;
        }

        /** Ví là khoản PayHub nợ khách: ghi Có thì tăng, ghi Nợ thì giảm. */
        private void apply(Line line) {
            balance = line.side() == Side.CREDIT ? balance.plus(line.amount()) : balance.minus(line.amount());
            if (balance.isNegative()) {
                throw new InsufficientFundsException();
            }
        }
    }
}
