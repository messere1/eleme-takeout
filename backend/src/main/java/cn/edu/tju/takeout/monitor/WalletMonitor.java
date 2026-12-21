package cn.edu.tju.takeout.monitor;

import cn.edu.tju.takeout.common.PageRequest;
import java.time.*;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** 业务告警独立于接口 TPS 规则，管理员看到当前仍需处理的异常。 */
@Service
public class WalletMonitor {
    private final JdbcTemplate db;
    private final Clock clock;
    WalletMonitor(JdbcTemplate db,Clock clock) { this.db=db; this.clock=clock; }

    public record Alert(String walletId,String role,long ownerId,String issues,
                        String principal,String debtLimit,Instant deadline,boolean suspended) {}

    private static final String SOURCE="""
            FROM wallets w LEFT JOIN wallet_checks c ON c.wallet_id=w.id
            LEFT JOIN merchant_wallet_risk r ON r.wallet_id=w.id
            WHERE c.issues<>'' OR r.breached_at IS NOT NULL
            """;

    public Map<String,Object> report(PageRequest page) {
        Instant now = clock.instant();
        long count=db.queryForObject("SELECT COUNT(*) "+SOURCE,Long.class);
        var rows=db.query("""
                SELECT w.id,w.owner_type,w.owner_id,w.principal,c.issues,r.debt_limit,r.suspend_at
                """+SOURCE+" ORDER BY r.suspend_at NULLS LAST,w.id LIMIT ? OFFSET ?",(rs,index)->{
            var time=rs.getTimestamp("suspend_at");
            var deadline=time==null?null:time.toInstant();
            Long limit=rs.getObject("debt_limit", Long.class);
            return new Alert(rs.getString("id"),rs.getString("owner_type"),rs.getLong("owner_id"),
                    rs.getString("issues"),rs.getBigDecimal("principal").movePointLeft(2).toPlainString(),
                    limit==null?null:java.math.BigDecimal.valueOf(limit,2).toPlainString(),deadline,
                    deadline!=null && !now.isBefore(deadline));
        },page.size(),page.offset());
        return page.result(rows,count);
    }
}
