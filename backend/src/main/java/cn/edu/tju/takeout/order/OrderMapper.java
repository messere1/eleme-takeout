package cn.edu.tju.takeout.order;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface OrderMapper {
    // 旧版本已全额退款但仍处于履约状态的订单也不得继续推进。
    String NOT_FULLY_REFUNDED = """
             AND NOT EXISTS (SELECT 1 FROM wallet_payments p WHERE p.order_id=orders.id AND p.refunded=p.paid)
            """;

    // 退款进度使用累计批准原额，不扣除奖励回收金额。
    String REFUND_STATUS = """
            COALESCE((SELECT CASE WHEN w.refunded = w.paid THEN 'REFUNDED'
                    WHEN w.refunded > 0 THEN 'PARTIALLY_REFUNDED' ELSE 'NONE' END
                    FROM wallet_payments w WHERE w.order_id = orders.id), 'NONE') AS refund_status
            """;

    @Update("""
            UPDATE orders SET status='CANCELLED'
            WHERE id=#{id} AND settlement_mode='WALLET' AND status=#{previous}
              AND status IN ('CREATED','ACCEPTED','DELIVERING','DELIVERED')
              AND EXISTS (SELECT 1 FROM wallet_payments p WHERE p.order_id=orders.id AND p.paid=p.refunded)
            """)
    int cancelFullyRefunded(long id, String previous);

    @Insert("""
            INSERT INTO orders(order_no, user_id, shop_id, total_amount, status, address,
              recipient_name, recipient_phone, delivery_address, payment_status, payment_deadline, paid_at, rider_id, created_at, settlement_mode)
            VALUES(#{orderNo}, #{userId}, #{shopId}, #{totalAmount}, #{status}, #{address},
              #{recipientName}, #{recipientPhone}, #{deliveryAddress}, #{paymentStatus}, #{paymentDeadline}, #{paidAt}, #{riderId}, #{createdAt}, #{settlementMode})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Order order);

    @Insert("""
            INSERT INTO order_items(
                order_id, product_id, product_name, unit_price, quantity, subtotal)
            VALUES(#{orderId}, #{productId}, #{productName}, #{unitPrice}, #{quantity}, #{subtotal})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insertItem(OrderItem item);

    @Select("""
            <script>
            SELECT orders.*,
            """ + REFUND_STATUS + """
            FROM orders WHERE user_id = #{userId}
            <if test='status != null and status != ""'> AND status = #{status} </if>
            <if test='startTime != null'> AND created_at &gt;= #{startTime} </if>
            <if test='endTime != null'> AND created_at &lt;= #{endTime} </if>
            ORDER BY created_at DESC, id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Order> findPageByUserId(
            Long userId, String status, LocalDateTime startTime, LocalDateTime endTime,
            Integer limit, Integer offset);

    @Select("""
            <script>
            SELECT COUNT(*) FROM orders WHERE user_id = #{userId}
            <if test='status != null and status != ""'> AND status = #{status} </if>
            <if test='startTime != null'> AND created_at &gt;= #{startTime} </if>
            <if test='endTime != null'> AND created_at &lt;= #{endTime} </if>
            </script>
            """)
    long countByUserId(
            Long userId, String status, LocalDateTime startTime, LocalDateTime endTime);

    @Select("""
            <script>
            SELECT orders.*,
            """ + REFUND_STATUS + """
            FROM orders WHERE shop_id = #{shopId}
            <if test='status != null and status != ""'> AND status = #{status} </if>
            <if test='startTime != null'> AND created_at &gt;= #{startTime} </if>
            <if test='endTime != null'> AND created_at &lt;= #{endTime} </if>
            ORDER BY created_at DESC, id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Order> findPageByShopId(
            Long shopId, String status, LocalDateTime startTime, LocalDateTime endTime,
            Integer limit, Integer offset);

    @Select("""
            <script>
            SELECT COUNT(*) FROM orders WHERE shop_id = #{shopId}
            <if test='status != null and status != ""'> AND status = #{status} </if>
            <if test='startTime != null'> AND created_at &gt;= #{startTime} </if>
            <if test='endTime != null'> AND created_at &lt;= #{endTime} </if>
            </script>
            """)
    long countByShopId(
            Long shopId, String status, LocalDateTime startTime, LocalDateTime endTime);

    @Select("SELECT orders.*, " + REFUND_STATUS + " FROM orders WHERE id = #{id}")
    Optional<Order> findById(Long id);

    @Select("SELECT * FROM orders WHERE id = #{id} FOR UPDATE")
    Optional<Order> findByIdForUpdate(Long id);

    // 订单明细带上商品图：order_items 快照不存图，所以关联 products 取当前图片
    // （商品是软删除，历史订单仍能取到）。
    @Select("""
            SELECT oi.*, p.image_url
            FROM order_items oi
            LEFT JOIN products p ON p.id = oi.product_id
            WHERE oi.order_id = #{orderId}
            ORDER BY oi.id ASC
            """)
    List<OrderItem> findItemsByOrderId(Long orderId);

    @Update("""
            UPDATE orders SET status = 'CANCELLED'
            WHERE id = #{orderId} AND status = 'CREATED' AND payment_status = 'UNPAID'
            """)
    int markCancelledIfAllowed(Long orderId);

    @Update("""
            UPDATE orders SET status = #{to}
            WHERE id = #{id} AND status = #{from}
            """ + NOT_FULLY_REFUNDED)
    int transitionStatus(Long id, String from, String to);

    @Update("""
            UPDATE orders SET payment_status = 'PAID', paid_at = #{paidAt}
            WHERE id = #{id} AND user_id = #{userId} AND status = 'CREATED'
              AND payment_status = 'UNPAID' AND payment_deadline > #{paidAt}
            """)
    int markPaid(Long id, Long userId, LocalDateTime paidAt);

    @Select("SELECT * FROM orders WHERE status = 'CREATED' AND payment_status = 'UNPAID' AND payment_deadline <= #{now}")
    List<Order> findExpiredUnpaid(LocalDateTime now);

    @Update("""
            UPDATE orders SET status = 'CANCELLED'
            WHERE id = #{id} AND status = 'CREATED' AND payment_status = 'UNPAID' AND payment_deadline <= #{now}
            """)
    int cancelExpired(Long id, LocalDateTime now);

    @Update("""
            UPDATE orders SET rider_id = #{riderId}, status = 'DELIVERING'
            WHERE id = #{orderId} AND status = 'ACCEPTED' AND payment_status = 'PAID' AND rider_id IS NULL
            """ + NOT_FULLY_REFUNDED)
    int claimForDelivery(Long orderId, Long riderId);

    @Select("SELECT * FROM orders WHERE status = 'ACCEPTED' AND payment_status = 'PAID' AND rider_id IS NULL "
            + NOT_FULLY_REFUNDED + " ORDER BY created_at ASC, id ASC")
    List<Order> findReadyForDelivery();

    @Select("SELECT * FROM orders WHERE rider_id = #{riderId} ORDER BY created_at DESC, id DESC")
    List<Order> findByRiderId(Long riderId);

    @Update("UPDATE orders SET status = 'DELIVERED' WHERE id = #{orderId} AND rider_id = #{riderId} AND status = 'DELIVERING' " + NOT_FULLY_REFUNDED)
    int markDelivered(Long orderId, Long riderId);

    // FR-016：管理员侧同样要能按状态、时间查询（此前只支持分页）。
    @Select("""
            <script>
            SELECT * FROM orders
            <where>
              <if test='status != null and status != ""'> AND status = #{status} </if>
              <if test='startTime != null'> AND created_at &gt;= #{startTime} </if>
              <if test='endTime != null'> AND created_at &lt;= #{endTime} </if>
            </where>
            ORDER BY created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Order> findPageForAdmin(
            String status, LocalDateTime startTime, LocalDateTime endTime, int limit, int offset);

    @Select("""
            <script>
            SELECT COUNT(*) FROM orders
            <where>
              <if test='status != null and status != ""'> AND status = #{status} </if>
              <if test='startTime != null'> AND created_at &gt;= #{startTime} </if>
              <if test='endTime != null'> AND created_at &lt;= #{endTime} </if>
            </where>
            </script>
            """)
    long countForAdmin(String status, LocalDateTime startTime, LocalDateTime endTime);
    @Update("UPDATE orders SET status = #{status} WHERE id = #{id}") int setStatusForAdmin(Long id, String status);
    @Select("SELECT COUNT(*) FROM orders WHERE user_id=#{userId} AND status NOT IN ('COMPLETED','CANCELLED')")
    long countActiveByUser(Long userId);
}
