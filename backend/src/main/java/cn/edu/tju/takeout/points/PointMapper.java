package cn.edu.tju.takeout.points;

import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
interface PointMapper {
    record Lot(long id, long sourceEntryId, long grantedPoints, long remainingPoints, Instant expiresAt) {}
    record Entry(long id, String type, long delta, long balanceAfter, String businessId, Integer ruleVersion,
                 Instant createdAt) {}

    @Select("SELECT nextval('point_ids')")
    long nextId();

    // 首次开户也必须串行，锁定已存在的用户行。
    @Select("SELECT id FROM users WHERE id=#{user} FOR UPDATE")
    Long lockUser(long user);

    @Insert("INSERT INTO point_accounts(user_id) SELECT #{user} WHERE NOT EXISTS "
            + "(SELECT 1 FROM point_accounts WHERE user_id=#{user})")
    void ensureAccount(long user);

    @Select("SELECT COALESCE(SUM(remaining_points),0) FROM point_lots WHERE user_id=#{user} AND expires_at>#{now}")
    long balance(long user, Instant now);

    @Select("SELECT COALESCE(SUM(remaining_points),0) FROM point_lots WHERE user_id=#{user} "
            + "AND expires_at>#{now} AND expires_at<=#{until}")
    long expiring(long user, Instant now, Instant until);

    @Select("SELECT MIN(expires_at) FROM point_lots WHERE user_id=#{user} AND remaining_points>0 AND expires_at>#{now}")
    Instant nextExpiry(long user, Instant now);

    @Select("SELECT COALESCE(MAX(pending_offset_points),0) FROM point_accounts WHERE user_id=#{user}")
    long pending(long user);

    @Select("SELECT id,source_entry_id,granted_points,remaining_points,expires_at FROM point_lots "
            + "WHERE user_id=#{user} ORDER BY expires_at,id LIMIT #{size} OFFSET #{offset}")
    List<Lot> lots(long user, int size, int offset);

    @Select("SELECT COUNT(*) FROM point_lots WHERE user_id=#{user}")
    long countLots(long user);

    String FILTER = """
            FROM point_entries WHERE user_id=#{user}
            <if test="type != null"> AND type=#{type}</if>
            <if test="from != null"> AND created_at &gt;= #{from}</if>
            <if test="to != null"> AND created_at &lt; #{to}</if>
            """;

    @Select("<script>SELECT id,type,delta,balance_after,business_id,rule_version,created_at " + FILTER
            + " ORDER BY created_at DESC,id DESC LIMIT #{size} OFFSET #{offset}</script>")
    List<Entry> entries(long user, String type, Instant from, Instant to, int size, int offset);

    @Select("<script>SELECT COUNT(*) " + FILTER + "</script>")
    long countEntries(long user, String type, Instant from, Instant to);

    @Select("SELECT id,type,delta,balance_after,business_id,rule_version,created_at FROM point_entries "
            + "WHERE user_id=#{user} AND type=#{type} AND business_id=#{business}")
    Entry existing(long user, String type, String business);

    @Insert("""
            INSERT INTO point_entries(id,user_id,type,delta,balance_after,business_id,rule_id,rule_version,created_at)
            VALUES(#{id},#{user},#{type},#{delta},#{balance},#{business},#{ruleId},#{version},#{now})
            """)
    void entry(long id, long user, String type, long delta, long balance, String business,
               Long ruleId, Integer version, Instant now);

    @Insert("INSERT INTO point_lots(id,user_id,source_entry_id,granted_points,remaining_points,expires_at) "
            + "VALUES(#{id},#{user},#{entry},#{points},#{points},#{expires})")
    void grant(long id, long user, long entry, long points, Instant expires);

    @Select("SELECT id,source_entry_id,granted_points,remaining_points,expires_at FROM point_lots "
            + "WHERE user_id=#{user} AND remaining_points>0 ORDER BY expires_at,id FOR UPDATE")
    List<Lot> lockLots(long user);

    @Update("UPDATE point_lots SET remaining_points=remaining_points-#{points} WHERE id=#{id} AND remaining_points>=#{points}")
    int deduct(long id, long points);

    @Insert("INSERT INTO point_allocations(spend_entry_id,lot_id,used_points,discount_amount) "
            + "VALUES(#{entry},#{lot},#{points},#{discount})")
    void allocate(long entry, long lot, long points, java.math.BigDecimal discount);

    @Select("SELECT DISTINCT user_id FROM point_lots WHERE remaining_points>0 AND expires_at<=#{now} ORDER BY user_id LIMIT 200")
    List<Long> expiredUsers(Instant now);
}
