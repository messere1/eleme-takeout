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
                BigDecimal price, int stock, boolean enabled, Long pointsPrice, long version, long deliveryFeeCents) {}
    record Redemption(long id, long orderId, long itemId, String itemName, int quantity, long unitPoints,
                      long usedPoints, String settlementAmount, long deliveryFeeCents, Instant createdAt, String status, String refundStatus) {}

    private static final String CATALOG = """
            FROM products p JOIN shops s ON s.id=p.shop_id JOIN merchants m ON m.id=s.merchant_id
            WHERE p.deleted=false
            """;
    private static final String AVAILABLE = """
             AND m.enabled=true AND s.status='OPEN' AND p.status='ON_SALE' AND p.stock>0
             AND p.points_enabled=true AND p.points_price BETWEEN 1 AND p.price*100
            """;
    private static final String SELECT_ITEM = "SELECT p.*,s.shop_name,s.merchant_id,s.redemption_fee " + CATALOG;

    private Item item(ResultSet rs, int index) throws SQLException {
        return new Item(rs.getLong("id"), rs.getLong("shop_id"), rs.getLong("merchant_id"),
                rs.getString("shop_name"), rs.getString("name"), rs.getString("image_url"),
                rs.getBigDecimal("price"), rs.getInt("stock"), rs.getBoolean("points_enabled"),
                rs.getObject("points_price", Long.class), rs.getLong("points_version"),rs.getLong("redemption_fee"));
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
    public Item configure(long merchant, long id, boolean enabled, Long price, long version, Long newPriceCents, boolean proportional) {
        var current = db.query(SELECT_ITEM + " AND s.merchant_id=? AND p.id=? FOR UPDATE", this::item, merchant, id)
                .stream().findFirst().orElseThrow(() -> BusinessException.notFound("商品不存在"));
        if (current.version != version) throw new BusinessException(HttpStatus.CONFLICT, "VERSION_CONFLICT", "请刷新商品");
        Long value = price == null ? current.pointsPrice : price;
        BigDecimal retail=current.price;
        if (newPriceCents!=null) {
            if (!enabled || !current.enabled || newPriceCents<1 || newPriceCents>9999999999L)
                throw BusinessException.validation("请刷新商品并核对新售价");
            retail=BigDecimal.valueOf(newPriceCents,2);
            if (proportional) value=Math.max(1,BigDecimal.valueOf(current.pointsPrice).multiply(retail)
                    .divide(current.price,0,java.math.RoundingMode.HALF_UP).longValueExact());
            else if (price==null) throw BusinessException.validation("请设置新积分价");
        }
        if ((enabled && value == null) || (value != null && (value < 1 || value > 9999999999L ||
                enabled && BigDecimal.valueOf(value, 2).compareTo(retail) > 0))) {
            throw BusinessException.validation("积分价格必须为正且结算金额不得超过商品售价");
        }
        db.update("UPDATE products SET price=?,points_enabled=?,points_price=?,points_version=points_version+1 WHERE id=?",
                retail,enabled, value, id);
        return db.queryForObject(SELECT_ITEM + " AND p.id=?", this::item, id);
    }

    @Transactional
    public Redemption redeem(long user, long id, int qty, long expected, long expectedFee, RedemptionOrderService.Delivery delivery) {
        Item preview=find(id,false);
        orders.lockWallets(user,preview.merchantId);
        Item product = find(id, true);
        if (product.merchantId!=preview.merchantId || product.deliveryFeeCents!=expectedFee)
            throw BusinessException.conflict("商家或配送费已变化，请刷新后重新确认");
        if (product.pointsPrice != expected) throw BusinessException.conflict("兑换价格已变更，请刷新后重试");
        if (qty < 1 || expected > (9999999999L-expectedFee) / qty) throw BusinessException.validation("兑换数量或金额超限");
        if (db.update("UPDATE products SET stock=stock-? WHERE id=? AND stock>=?", qty, id, qty) != 1)
            throw BusinessException.conflict("库存不足");
        var receipt = orders.create(user, product.merchantId, product.shopId, id, product.name, expected, qty, expectedFee, delivery);
        db.update("""
                INSERT INTO point_redemptions(order_id,user_id,merchant_id,product_id,product_name,quantity,
                  unit_points,total_points,spend_id,delivery_fee) VALUES(?,?,?,?,?,?,?,?,?,?)
                """, receipt.orderId(), user, product.merchantId, id, product.name, qty, expected,
                expected * qty, receipt.spendId(),expectedFee);
        return detail(user, receipt.orderId());
    }

    @Transactional
    public Map<String,Object> fee(long merchant,Long value) {
        if (value!=null) {
            if (value<0 || value>9999999999L) throw BusinessException.validation("配送费超限");
            int updated = db.update("UPDATE shops SET redemption_fee=? WHERE merchant_id=?",value,merchant);
            if (updated == 0) throw BusinessException.notFound("店铺不存在");
        }
        List<Long> fees = db.queryForList(
                "SELECT redemption_fee FROM shops WHERE merchant_id=?",Long.class,merchant);
        if (fees.isEmpty()) throw BusinessException.notFound("店铺不存在");
        return Map.of("deliveryFeeCents",fees.get(0));
    }

    Map<String,Object> totals(Long merchant) {
        String filter=merchant==null?"":" WHERE r.merchant_id=?";
        Object[] args=merchant==null?new Object[0]:new Object[]{merchant};
        var result=db.queryForMap("""
                SELECT COUNT(*) AS orders,COALESCE(SUM(r.total_points),0) AS points,
                COALESCE(SUM(p.refunded-r.delivery_refunded),0) AS reversed,
                COALESCE(SUM(r.delivery_fee-r.delivery_refunded),0) AS delivery,
                COALESCE(SUM(CASE WHEN o.status='COMPLETED' THEN 0 ELSE p.paid-p.refunded END),0) AS frozen
                FROM point_redemptions r JOIN wallet_payments p ON p.order_id=r.order_id
                JOIN orders o ON o.id=r.order_id
                """+filter,args);
        long points=((Number)result.get("points")).longValue();
        long reversed=((Number)result.get("reversed")).longValue();
        return Map.of("orderCount",result.get("orders"),"usedPoints",points,"reversedPoints",reversed,
                "platformNet",BigDecimal.valueOf(points-reversed,2).toPlainString(),
                "deliveryNet",BigDecimal.valueOf(((Number)result.get("delivery")).longValue(),2).toPlainString(),
                "frozen",BigDecimal.valueOf(((Number)result.get("frozen")).longValue(),2).toPlainString());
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
                rs.getLong("delivery_fee"),rs.getTimestamp("created_at").toInstant(), rs.getString("status"),
                refunded == 0 ? "NONE" : refunded == used+rs.getLong("delivery_fee") ? "REFUNDED" : "PARTIALLY_REFUNDED");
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
