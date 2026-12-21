package cn.edu.tju.takeout.points;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
interface PointSettlementMapper {
    record Event(long orderId, long userId, BigDecimal paid, Instant occurredAt, String state, int attempts) {}
    record Receipt(long refundId, long orderId, long userId, BigDecimal paid, BigDecimal amount,
                   long returned, long revoked, BigDecimal recovered, BigDecimal credit) {}
    record Allocation(long spendEntryId, long lotId, long usedPoints, long returnedPoints,
                      long recoveredPoints, BigDecimal discountAmount, BigDecimal recoveredAmount,
                      Instant expiresAt) {}

    @Insert("INSERT INTO point_reward_events(order_id,user_id,paid,occurred_at,next_attempt) "
            + "VALUES(#{order},#{user},#{paid},#{at},#{at})")
    void enqueue(long order, long user, BigDecimal paid, Instant at);

    @Select("SELECT order_id,user_id,paid,occurred_at,state,attempts FROM point_reward_events WHERE order_id=#{id}")
    Event event(long id);

    @Select("SELECT order_id,user_id,paid,occurred_at,state,attempts FROM point_reward_events "
            + "WHERE state='PENDING' AND next_attempt<=#{now} "
            + "ORDER BY next_attempt,order_id LIMIT 50")
    List<Event> due(Instant now);

    @Select("SELECT order_id FROM point_reward_events WHERE order_id=#{order} AND state='PENDING' "
            + "AND next_attempt<=#{now} FOR UPDATE")
    Long lockDue(long order, Instant now);

    @Update("UPDATE point_reward_events SET state='DONE' WHERE order_id=#{id}")
    void done(long id);

    @Update("UPDATE point_reward_events SET attempts = attempts + 1, next_attempt = #{next},"
            + "state=CASE WHEN attempts>=4 THEN 'FAILED' ELSE 'PENDING' END "
            + "WHERE order_id=#{id} AND state='PENDING' AND attempts=#{attempts}")
    void retry(long id, int attempts, Instant next);

    @Select("SELECT refund_id,order_id,user_id,paid,amount,returned,revoked,recovered,credit "
            + "FROM point_refunds WHERE refund_id=#{id}")
    Receipt receipt(long id);

    @Select("SELECT COALESCE(SUM(amount),0) FROM point_refunds WHERE order_id=#{order}")
    BigDecimal total(long order);

    @Select("SELECT COUNT(*) FROM point_refunds WHERE order_id=#{order} AND (paid<>#{paid} OR user_id<>#{user})")
    int mismatches(long order, long user, BigDecimal paid);

    @Insert("""
            INSERT INTO point_refunds(refund_id,order_id,user_id,paid,amount,returned,revoked,recovered,credit,created_at)
            VALUES(#{r.refundId},#{r.orderId},#{r.userId},#{r.paid},#{r.amount},#{r.returned},#{r.revoked},
                   #{r.recovered},#{r.credit},#{now})
            """)
    void save(Receipt r, Instant now);

    String ALLOCATIONS = """
            SELECT a.spend_entry_id,a.lot_id,a.used_points,a.returned_points,a.recovered_points,
                   a.discount_amount,a.recovered_amount,l.expires_at
            FROM point_allocations a JOIN point_lots l ON l.id=a.lot_id
            """;

    @Select(ALLOCATIONS + " WHERE a.spend_entry_id=#{entry} ORDER BY l.expires_at,l.id")
    List<Allocation> spent(long entry);

    @Select(ALLOCATIONS + " WHERE a.lot_id=#{lot} ORDER BY a.spend_entry_id")
    List<Allocation> consumed(long lot);

    @Select("SELECT id,source_entry_id,granted_points,remaining_points,expires_at FROM point_lots "
            + "WHERE source_entry_id=#{entry} FOR UPDATE")
    PointMapper.Lot reward(long entry);

    @Update("UPDATE point_allocations SET returned_points=returned_points+#{count} "
            + "WHERE spend_entry_id=#{entry} AND lot_id=#{lot}")
    void markReturned(long entry, long lot, long count);

    @Update("UPDATE point_lots SET remaining_points=remaining_points+#{count} WHERE id=#{lot}")
    void restore(long lot, long count);

    @Update("UPDATE point_allocations SET recovered_points = #{count}, recovered_amount = #{amount} "
            + "WHERE spend_entry_id=#{entry} AND lot_id=#{lot}")
    void recover(long entry, long lot, long count, BigDecimal amount);
}
