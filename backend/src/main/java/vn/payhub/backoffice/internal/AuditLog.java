package vn.payhub.backoffice.internal;

import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Ai đã làm gì, lúc nào. User Oracle của backend chỉ có quyền thêm, không sửa hay xóa được. */
@Repository
class AuditLog {

    record Entry(long id, String staffName, String action, String target, String detail, Instant createdAt) {
    }

    private final JdbcClient jdbc;
    private final Clock clock;

    AuditLog(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Cùng transaction với việc được ghi: việc hủy thì nhật ký cũng không có. */
    @Transactional(propagation = Propagation.MANDATORY)
    void record(long staffId, String action, String target, String detail) {
        jdbc.sql("""
                INSERT INTO bo_audit_logs (id, staff_id, action, target, detail, created_at)
                VALUES (bo_audit_logs_seq.NEXTVAL, :staffId, :action, :target, :detail, :now)""")
                .param("staffId", staffId)
                .param("action", action)
                .param("target", target)
                .param("detail", detail, Types.VARCHAR)
                .param("now", clock.instant().atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
    }

    List<Entry> latest(Long before, int limit) {
        return jdbc.sql("""
                SELECT l.id, s.full_name, l.action, l.target, l.detail, l.created_at
                FROM bo_audit_logs l JOIN bo_staff s ON s.id = l.staff_id
                WHERE l.id < :before ORDER BY l.id DESC FETCH FIRST :limit ROWS ONLY""")
                .param("before", before == null ? Long.MAX_VALUE : before)
                .param("limit", limit)
                .query((rs, row) -> new Entry(rs.getLong("id"), rs.getString("full_name"), rs.getString("action"),
                        rs.getString("target"), rs.getString("detail"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }
}
