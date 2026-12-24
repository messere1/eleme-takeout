package cn.edu.tju.takeout.order;

import cn.edu.tju.takeout.cart.CartCheckoutLine;
import cn.edu.tju.takeout.cart.CartMapper;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.ContactMask;
import cn.edu.tju.takeout.common.PageRequest;
import cn.edu.tju.takeout.map.MapService;
import cn.edu.tju.takeout.merchant.MerchantMapper;
import cn.edu.tju.takeout.points.PointRefundService;
import cn.edu.tju.takeout.product.ProductMapper;
import cn.edu.tju.takeout.shop.Shop;
import cn.edu.tju.takeout.shop.ShopMapper;
import cn.edu.tju.takeout.user.User;
import cn.edu.tju.takeout.user.UserMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class OrderService {
    private final OrderMapper orderMapper;
    private final CartMapper cartMapper;
    private final ProductMapper productMapper;
    private final ShopMapper shopMapper;
    private final UserMapper userMapper;
    private final MerchantMapper merchantMapper;
    @org.springframework.beans.factory.annotation.Value("${takeout.wallet.enabled:true}")
    private boolean walletEnabled;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private MapService mapService;

    private final Clock clock;

    public OrderService(
            OrderMapper orderMapper, CartMapper cartMapper,
            ProductMapper productMapper, ShopMapper shopMapper,
            UserMapper userMapper, MerchantMapper merchantMapper, Clock clock) {
        this.orderMapper = orderMapper;
        this.cartMapper = cartMapper;
        this.productMapper = productMapper;
        this.shopMapper = shopMapper;
        this.userMapper = userMapper;
        this.merchantMapper = merchantMapper;
        this.clock = clock;
    }

    @Transactional
    public OrderView create(Long userId, String address) {
        User user = userMapper.findById(userId).orElse(null);
        String resolvedAddress = address != null ? address : (user != null ? user.getAddress() : "未填写地址");
        if (resolvedAddress == null || resolvedAddress.isBlank()) {
            throw BusinessException.validation("收货地址不能为空");
        }
        return create(userId, new CreateOrderRequest(null,
                user != null && user.getNickname() != null ? user.getNickname() : "收货人",
                user != null && user.getPhone() != null ? user.getPhone() : "0000000",
                resolvedAddress, false));
    }

    @Transactional
    public OrderView create(Long userId, CreateOrderRequest request) {
        cartMapper.lockByUserId(userId);
        CheckoutSelection selection = CheckoutSelection.select(
                cartMapper.findCheckoutLinesByUserId(userId), request.shopId());
        Long shopId = selection.shopId();
        Shop shop = requireOpenShop(shopId);
        if (walletEnabled && orderMapper.lockCheckoutWalletStatuses(userId,shop.getMerchantId()).contains("CLOSED"))
            throw BusinessException.conflict("交易一方钱包已注销，无法下单");
        if (walletEnabled && orderMapper.suspendedForDebt(shop.getMerchantId(),clock.instant())>0)
            throw BusinessException.conflict("商家欠款逾期，已暂停接收新订单");
        BigDecimal totalAmount = selection.totalAmount();
        reserveStock(selection.lines());

        Order order = Order.created(generateOrderNo(), userId, shopId, totalAmount, LocalDateTime.now(clock));
        if (walletEnabled) order.setSettlementMode("WALLET");
        order.setRecipient(request.recipientName().trim(), request.recipientPhone().trim(),
                request.deliveryAddress().trim());
        if (Boolean.TRUE.equals(request.saveToProfile())) {
            userMapper.updateAddress(userId, request.deliveryAddress().trim());
        }

        orderMapper.insert(order);
        if (mapService != null) {
            mapService.snapshotOrderCoordinatesIfAvailable(order.getId(), shopId, userId);
        }

        List<OrderItem> orderItems = new ArrayList<>();
        for (CartCheckoutLine line : selection.lines()) {
            OrderItem item = OrderItem.from(order.getId(), line);
            orderMapper.insertItem(item);
            orderItems.add(item);
        }

        if (request.shopId() == null) {
            cartMapper.deleteByUserId(userId);
        } else {
            cartMapper.deleteByUserIdAndShopId(userId, shopId);
        }

        return OrderView.from(order, orderItems);
    }

    private Shop requireOpenShop(Long shopId) {
        Shop shop = shopMapper.findById(shopId).orElseThrow(() -> BusinessException.notFound("店铺不存在"));
        if (!"OPEN".equals(shop.getStatus())) {
            throw BusinessException.conflict("店铺未营业");
        }
        if (!shop.isOpenAt(LocalTime.now(clock))) {
            throw BusinessException.conflict("当前不在店铺营业时间内");
        }
        return shop;
    }

    private void reserveStock(List<CartCheckoutLine> lines) {
        List<CartCheckoutLine> ordered = new ArrayList<>(lines);
        ordered.sort(Comparator.comparing(CartCheckoutLine::getProductId));
        for (CartCheckoutLine line : ordered) {
            if (productMapper.decreaseStockIfAvailable(line.getProductId(), line.getQuantity()) == 0) {
                throw BusinessException.conflict("商品库存不足");
            }
        }
    }

    public OrderPage list(Long userId, OrderQuery query) {
        PageRequest pagination = validatePage(query);
        List<Order> orders = orderMapper.findPageByUserId(
                userId, query.status(), query.startTime(), query.endTime(),
                pagination.size(), pagination.offset());
        long total = orderMapper.countByUserId(userId, query.status(), query.startTime(), query.endTime());
        return pageOf(orders, pagination, total);
    }

    public OrderPage listForMerchant(Long merchantId, OrderQuery query) {
        Shop shop = shopMapper.findByMerchantId(merchantId).orElseThrow(this::forbidden);
        PageRequest pageRequest = validatePage(query);
        List<Order> orders = orderMapper.findPageByShopId(
                shop.getId(), query.status(), query.startTime(), query.endTime(),
                pageRequest.size(), pageRequest.offset());
        long total = orderMapper.countByShopId(
                shop.getId(), query.status(), query.startTime(), query.endTime());
        return pageOf(orders, pageRequest, total);
    }

    @Transactional
    public OrderView cancel(Long userId, Long orderId) {
        Order order = requireOrder(orderId);
        if (!order.getUserId().equals(userId)) {
            throw forbidden();
        }
        if ("PAID".equals(order.getPaymentStatus())) {
            throw BusinessException.conflict("已支付订单不可取消");
        }
        if (OrderStatus.CANCELLED.name().equals(order.getStatus())) {
            throw alreadyCancelled();
        }
        if (!OrderStatus.CREATED.name().equals(order.getStatus())) {
            throw BusinessException.conflict("订单当前状态不可取消");
        }
        if (orderMapper.markCancelledIfAllowed(orderId) == 0) {
            Order current = requireOrder(orderId);
            if (OrderStatus.CANCELLED.name().equals(current.getStatus())) {
                throw alreadyCancelled();
            }
            throw BusinessException.conflict("订单当前状态不可取消");
        }
        List<OrderItem> items = orderMapper.findItemsByOrderId(orderId);
        restoreStock(items);
        order.changeStatus(OrderStatus.CANCELLED.name());
        return OrderView.from(order, items);
    }

    public OrderView getDetail(Long actorId, String role, Long orderId) {
        Order order = requireOrder(orderId);
        requireDetailAccess(order, actorId, role);
        List<OrderItem> items = orderMapper.findItemsByOrderId(orderId);
        Shop shopForPhone = shopMapper.findById(order.getShopId()).orElse(null);
        User buyer = userMapper.findById(order.getUserId()).orElse(null);
        String shopPhone = shopForPhone == null || shopForPhone.getMerchantId() == null ? null
                : merchantMapper.findById(shopForPhone.getMerchantId()).map(merchant -> merchant.getPhone()).orElse(null);
        String recipientPhone = order.getRecipientPhone() != null
                ? order.getRecipientPhone()
                : (buyer != null ? buyer.getPhone() : null);
        String deliveryAddress = order.getDeliveryAddress() != null
                ? order.getDeliveryAddress()
                : (order.getAddress() != null
                        ? order.getAddress()
                        : (buyer != null ? buyer.getAddress() : null));
        return OrderView.from(order, items)
                .withContacts(
                        shopPhone,
                        ContactMask.orderPhone(recipientPhone),
                        ContactMask.orderAddress(deliveryAddress),
                        shopForPhone != null ? shopForPhone.getImageUrl() : null);
    }

    private void requireDetailAccess(Order order, Long actorId, String role) {
        if ("ADMIN".equals(role)) {
            return;
        }
        if ("MERCHANT".equals(role)) {
            Shop shop = shopMapper.findById(order.getShopId()).orElseThrow(() -> BusinessException.notFound("店铺不存在"));
            if (shop.getMerchantId().equals(actorId)) {
                return;
            }
        }
        if ("CUSTOMER".equals(role) && order.getUserId().equals(actorId)) {
            return;
        }
        if ("RIDER".equals(role) && order.getRiderId() != null && order.getRiderId().equals(actorId)) {
            return;
        }
        throw forbidden();
    }

    @Transactional
    public OrderView accept(Long merchantId, Long orderId) {
        Shop shop = shopMapper.findByMerchantId(merchantId).orElseThrow(this::forbidden);
        Order order = requireOrder(orderId);
        if (!shop.getId().equals(order.getShopId())) {
            throw forbidden();
        }
        if (!"PAID".equals(order.getPaymentStatus())) {
            throw BusinessException.conflict("订单尚未支付，不能接单");
        }
        if (orderMapper.transitionStatus(orderId, OrderStatus.CREATED.name(), OrderStatus.ACCEPTED.name()) == 0) {
            throw BusinessException.conflict("订单状态不可接单");
        }
        return updatedView(orderId);
    }

    @Transactional
    public OrderView confirmReceived(Long userId, Long orderId) {
        Order order = requireOrder(orderId);
        if (!order.getUserId().equals(userId)) {
            throw forbidden();
        }
        order.requireLegacy();
        if (orderMapper.transitionStatus(orderId, OrderStatus.DELIVERED.name(), OrderStatus.COMPLETED.name()) == 0) {
            throw BusinessException.conflict("订单状态不可确认收货");
        }
        return updatedView(orderId);
    }

    @Transactional
    public OrderView pay(Long userId, Long orderId) {
        Order order = requireOrder(orderId);
        if (!order.getUserId().equals(userId)) throw forbidden();
        order.requireLegacy();
        if ("PAID".equals(order.getPaymentStatus())) {
            return OrderView.from(order, orderMapper.findItemsByOrderId(orderId));
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (orderMapper.markPaid(orderId, userId, now) == 0) {
            Order latest = requireOrder(orderId);
            if ("PAID".equals(latest.getPaymentStatus())) {
                return OrderView.from(latest, orderMapper.findItemsByOrderId(orderId));
            }
            throw BusinessException.conflict("订单已超时或当前状态不可支付");
        }
        return updatedView(orderId);
    }

    @Scheduled(fixedDelay = 30000)
    @Transactional
    public void cancelExpiredOrders() {
        LocalDateTime now = LocalDateTime.now(clock);
        for (Order order : orderMapper.findExpiredUnpaid(now)) {
            if (orderMapper.cancelExpired(order.getId(), now) == 1) {
                restoreStock(orderMapper.findItemsByOrderId(order.getId()));
            }
        }
    }

    private Order requireOrder(Long orderId) {
        return orderMapper.findById(orderId).orElseThrow(() -> BusinessException.notFound("订单不存在"));
    }

    private OrderView updatedView(Long orderId) {
        return OrderView.from(requireOrder(orderId), orderMapper.findItemsByOrderId(orderId));
    }

    // 钱包在积分调整之后才更新 refunded，提交前复核，失败时整笔退款回滚。
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onFullRefund(PointRefundService.FullyAdjusted event) {
        var order = orderMapper.findByIdForUpdate(event.orderId()).orElse(null);
        if (order == null || !"WALLET".equals(order.getSettlementMode())) return;
        String previous = order.getStatus();
        if ("COMPLETED".equals(previous) || "CANCELLED".equals(previous)) return;
        if (orderMapper.cancelFullyRefunded(order.getId(), previous) != 1) {
            throw BusinessException.conflict("订单退款与钱包结算不一致");
        }
        if ("CREATED".equals(previous)) restoreStock(orderMapper.findItemsByOrderId(order.getId()));
    }

    private void restoreStock(List<OrderItem> items) {
        List<OrderItem> ordered = new ArrayList<>(items);
        ordered.sort(Comparator.comparing(OrderItem::getProductId));
        for (OrderItem item : ordered) {
            productMapper.increaseStock(item.getProductId(), item.getQuantity());
        }
    }

    private String generateOrderNo() {

        return "ORDER"
                + clock.millis()
                + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 8)
                .toUpperCase();
    }

    private BusinessException forbidden() {
        return BusinessException.forbidden("无权访问该订单");
    }

    private PageRequest validatePage(OrderQuery query) {
        int page = query.page() == null ? 1 : query.page();
        int size = query.size() == null ? 20 : query.size();
        PageRequest pagination = new PageRequest(page, size);
        if (query.startTime() != null && query.endTime() != null
                && query.startTime().isAfter(query.endTime())) {
            throw BusinessException.validation("开始时间不能晚于结束时间");
        }
        return pagination;
    }

    private OrderPage pageOf(List<Order> orders, PageRequest pagination, long total) {
        return new OrderPage(orders.stream().map(OrderSummaryView::from).toList(),
                pagination.page(), pagination.size(), total, pagination.totalPages(total));
    }

    private BusinessException alreadyCancelled() {
        return new BusinessException(HttpStatus.CONFLICT, "ORDER_ALREADY_CANCELLED", "订单已取消");
    }
}
