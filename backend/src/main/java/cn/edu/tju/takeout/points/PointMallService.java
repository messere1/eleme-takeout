package cn.edu.tju.takeout.points;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import cn.edu.tju.takeout.order.RedemptionOrderService;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PointMallService {
    private final JdbcTemplate db;
    private final RedemptionOrderService orders;

    PointMallService(JdbcTemplate db, RedemptionOrderService orders) {
        this.db = db;
        this.orders = orders;
    }

    record Item(long itemId, long shopId, long merchantId, String shopName, String name, String imageUrl,
                BigDecimal price, int stock, boolean enabled, Long pointsPrice, long version) {}
    record Redemption(long id, long orderId, long itemId, String itemName, int quantity, long unitPoints,
                      long usedPoints, String settlementAmount, Instant createdAt, String status, String refundStatus) {}

    private static final String CATALOG = """
            FROM products p JOIN shops s ON s.id=p.shop_id JOIN merchants m ON m.id=s.merchant_id
            WHERE p.deleted=false
            """;
    private static final String AVAILABLE = """
             AND m.enabled=true AND s.status='OPEN' AND p.status='ON_SALE' AND p.stock>0
             AND p.points_enabled=true AND p.points_price BETWEEN 1 AND p.price*100
            """;
    private static final String SELECT_ITEM = "SELECT p.*,s.shop_name,s.merchant_id " + CATALOG;

    private Item item(ResultSet rs, int index) throws SQLException {
        return new Item(rs.getLong("id"), rs.getLong("shop_id"), rs.getLong("merchant_id"),
                rs.getString("shop_name"), rs.getString("name"), rs.getString("image_url"),
                rs.getBigDecimal("price"), rs.getInt("stock"), rs.getBoolean("points_enabled"),
                rs.getObject("points_price", Long.class), rs.getLong("points_version"));
    }

    Map<String,Object> items(Long merchant, PageRequest page) {
        String filter = merchant == null ? AVAILABLE : " AND s.merchant_id=?";
        List<Object> args = new ArrayList<>();
        if (merchant != null) args.add(merchant);
        long count = db.queryForList("SELECT COUNT(*) " + CATALOG + filter, Long.class, args.toArray()).get(0);
        args.add(page.size());
        args.add(page.offset());
        return page.result(db.query(SELECT_ITEM + filter + " ORDER BY p.id LIMIT ? OFFSET ?",
                this::item, args.toArray()), count);
    }

    Item find(long id, boolean lock) {
        return db.query(SELECT_ITEM + AVAILABLE + " AND p.id=?" + (lock ? " FOR UPDATE" : ""), this::item, id)
                .stream().findFirst().orElseThrow(() -> BusinessException.notFound("商品不可兑换或已售罄"));
    }

    Item own(long merchant, long id) {
        return db.query(SELECT_ITEM + " AND s.merchant_id=? AND p.id=?", this::item, merchant, id)
                .stream().findFirst().orElseThrow(() -> BusinessException.notFound("商品不存在"));
    }

    @Transactional
    public Item configure(long merchant, long id, boolean enabled, Long price, long version) {
        var current = db.query(SELECT_ITEM + " AND s.merchant_id=? AND p.id=? FOR UPDATE", this::item, merchant, id)
                .stream().findFirst().orElseThrow(() -> BusinessException.notFound("商品不存在"));
        if (current.version != version) throw new BusinessException(HttpStatus.CONFLICT, "VERSION_CONFLICT", "请刷新商品");
        Long value = price == null ? current.pointsPrice : price;
        if ((enabled && value == null) || (value != null && (value < 1 ||
                enabled && BigDecimal.valueOf(value, 2).compareTo(current.price) > 0))) {
            throw BusinessException.validation("积分价格必须为正且结算金额不得超过商品售价");
        }
        db.update("UPDATE products SET points_enabled=?,points_price=?,points_version=points_version+1 WHERE id=?",
                enabled, value, id);
        return db.queryForObject(SELECT_ITEM + " AND p.id=?", this::item, id);
    }

    @Transactional
    public Redemption redeem(long user, long id, int qty, long expected, RedemptionOrderService.Delivery delivery) {
        Item product = find(id, true);
        if (product.pointsPrice != expected) throw BusinessException.conflict("兑换价格已变更，请刷新后重试");
        if (qty < 1 || expected > 9999999999L / qty) throw BusinessException.validation("兑换数量或金额超限");
        if (db.update("UPDATE products SET stock=stock-? WHERE id=? AND stock>=?", qty, id, qty) != 1)
            throw BusinessException.conflict("库存不足");
        var receipt = orders.create(user, product.merchantId, product.shopId, id, product.name, expected, qty, delivery);
        db.update("""
                INSERT INTO point_redemptions(order_id,user_id,merchant_id,product_id,product_name,quantity,
                  unit_points,total_points,spend_id) VALUES(?,?,?,?,?,?,?,?,?)
                """, receipt.orderId(), user, product.merchantId, id, product.name, qty, expected,
                expected * qty, receipt.spendId());
        return detail(user, receipt.orderId());
    }

    private static final String HISTORY = """
            FROM point_redemptions r JOIN orders o ON o.id=r.order_id
            JOIN wallet_payments w ON w.order_id=r.order_id WHERE
            """;
    private static final String SELECT_RECORD = "SELECT r.*,o.status,w.refunded " + HISTORY;

    private Redemption record(ResultSet rs, int index) throws SQLException {
        long order = rs.getLong("order_id"), used = rs.getLong("total_points"), refunded = rs.getLong("refunded");
        return new Redemption(order, order, rs.getLong("product_id"), rs.getString("product_name"),
                rs.getInt("quantity"), rs.getLong("unit_points"), used, BigDecimal.valueOf(used, 2).toPlainString(),
                rs.getTimestamp("created_at").toInstant(), rs.getString("status"),
                refunded == 0 ? "NONE" : refunded == used ? "REFUNDED" : "PARTIALLY_REFUNDED");
    }

    Redemption detail(long user, long order) {
        return db.query(SELECT_RECORD + " r.user_id=? AND r.order_id=?", this::record, user, order)
                .stream().findFirst().orElseThrow(() -> BusinessException.notFound("兑换记录不存在"));
    }

    Map<String,Object> history(long actor, boolean merchant, PageRequest page) {
        String where = merchant ? " r.merchant_id=?" : " r.user_id=?";
        long total = db.queryForList("SELECT COUNT(*) " + HISTORY + where, Long.class, actor).get(0);
        return page.result(db.query(SELECT_RECORD + where + " ORDER BY r.created_at DESC,r.order_id DESC LIMIT ? OFFSET ?",
                this::record, actor, page.size(), page.offset()), total);
    }
}
