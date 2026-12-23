package vn.banksim;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sao kê tài khoản đảm bảo thanh toán theo ngày, dạng CSV. Có thể cài sẵn dòng sai để thử đối soát. */
@Service
class Statements {

    enum ErrorKind {
        /** Mất một dòng. */
        MISSING,
        /** Sai số tiền. */
        WRONG_AMOUNT,
        /** Thừa một dòng không có thật. */
        EXTRA
    }

    record InjectedError(String reference, ErrorKind kind) {
    }

    private static final long WRONG_BY = 1_000;
    private static final long EXTRA_AMOUNT = 123_000;

    private final JdbcClient jdbc;
    private final FaultInjector faults;

    Statements(JdbcClient jdbc, FaultInjector faults) {
        this.jdbc = jdbc;
        this.faults = faults;
    }

    @Transactional
    String csv(LocalDate date) {
        List<Orders.Order> orders = completedOn(date);
        if (faults.current().statementErrors() && errors(date).isEmpty() && orders.size() >= 2) {
            inject(date, orders);
        }
        Map<String, ErrorKind> errors = new HashMap<>();
        errors(date).forEach(error -> errors.put(error.reference(), error.kind()));

        StringBuilder csv = new StringBuilder("reference,kind,amount,completed_at\n");
        for (Orders.Order order : orders) {
            ErrorKind error = errors.get(order.reference());
            if (error != ErrorKind.MISSING) {
                line(csv, order.reference(), order.kind(),
                        order.amount() + (error == ErrorKind.WRONG_AMOUNT ? WRONG_BY : 0),
                        DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(order.completedAt()));
            }
        }
        errors.forEach((reference, kind) -> {
            if (kind == ErrorKind.EXTRA) {
                line(csv, reference, "DEBIT", EXTRA_AMOUNT, date + "T12:00:00+07:00");
            }
        });
        return csv.toString();
    }

    List<InjectedError> errors(LocalDate date) {
        return jdbc.sql("SELECT reference, kind FROM statement_errors WHERE statement_date = ? ORDER BY kind")
                .param(date).query(InjectedError.class).list();
    }

    private List<Orders.Order> completedOn(LocalDate date) {
        return jdbc.sql("""
                SELECT reference, kind, account_no, amount, status, reason, completed_at FROM orders
                WHERE status = 'SUCCEEDED' AND completed_at >= ? AND completed_at < ? ORDER BY completed_at""")
                .params(date.atStartOfDay(BankSimulatorApplication.VIETNAM).toOffsetDateTime(),
                        date.plusDays(1).atStartOfDay(BankSimulatorApplication.VIETNAM).toOffsetDateTime())
                .query(Orders.Order.class).list();
    }

    private void inject(LocalDate date, List<Orders.Order> orders) {
        List<Orders.Order> shuffled = new ArrayList<>(orders);
        Collections.shuffle(shuffled);
        save(date, shuffled.get(0).reference(), ErrorKind.MISSING);
        save(date, shuffled.get(1).reference(), ErrorKind.WRONG_AMOUNT);
        save(date, "BANK-" + UUID.randomUUID().toString().substring(0, 8), ErrorKind.EXTRA);
    }

    private void save(LocalDate date, String reference, ErrorKind kind) {
        jdbc.sql("INSERT INTO statement_errors (statement_date, reference, kind) VALUES (?, ?, ?)")
                .params(date, reference, kind.name()).update();
    }

    private static void line(StringBuilder csv, String reference, String kind, long amount, String completedAt) {
        csv.append(reference).append(',').append(kind).append(',').append(amount).append(',').append(completedAt)
                .append('\n');
    }
}
