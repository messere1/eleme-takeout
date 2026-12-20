package cn.edu.tju.takeout.order;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Order {
    private static final int PAYMENT_WINDOW_MINUTES = 15;
    private String refundStatus = "NONE";
    public String getRefundStatus() { return refundStatus; }
    private String settlementMode = "LEGACY";

    public String getSettlementMode() { return settlementMode; }
    public void setSettlementMode(String mode) { this.settlementMode = mode; }
    public void requireLegacy() {
        if ("WALLET".equals(settlementMode)) {
            throw cn.edu.tju.takeout.common.BusinessException.conflict("请使用钱包结算接口");
        }
    }

    private Long id;
    private String orderNo;
    private Long userId;
    private Long shopId;
    private BigDecimal totalAmount;
    private String status;
    private LocalDateTime createdAt;
    private String address;
    private String recipientName;
    private String recipientPhone;
    private String deliveryAddress;
    private String paymentStatus;
    private LocalDateTime paymentDeadline;
    private LocalDateTime paidAt;
    private Long riderId;

    public static Order created(
            String orderNo, Long userId, Long shopId, BigDecimal totalAmount) {
        return created(orderNo, userId, shopId, totalAmount, LocalDateTime.now());
    }

    static Order created(String orderNo, Long userId, Long shopId, BigDecimal totalAmount,
            LocalDateTime createdAt) {
        Order order = new Order();
        order.orderNo = orderNo;
        order.userId = userId;
        order.shopId = shopId;
        order.totalAmount = totalAmount;
        order.status = OrderStatus.CREATED.name();
        order.createdAt = createdAt;
        order.paymentStatus = "UNPAID";
        order.paymentDeadline = order.createdAt.plusMinutes(PAYMENT_WINDOW_MINUTES);
        return order;
    }

    public static Order restore(
            Long id, String orderNo, Long userId, Long shopId, BigDecimal totalAmount,
            String status, LocalDateTime createdAt) {
        Order order = new Order();
        order.id = id;
        order.orderNo = orderNo;
        order.userId = userId;
        order.shopId = shopId;
        order.totalAmount = totalAmount;
        order.status = status;
        order.createdAt = createdAt;
        return order;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getOrderNo() { return orderNo; }
    public Long getUserId() { return userId; }
    public Long getShopId() { return shopId; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void changeStatus(String status) { this.status = status; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getRecipientName() { return recipientName; }
    public String getRecipientPhone() { return recipientPhone; }
    public String getDeliveryAddress() { return deliveryAddress; }
    public String getPaymentStatus() { return paymentStatus; }
    public LocalDateTime getPaymentDeadline() { return paymentDeadline; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public Long getRiderId() { return riderId; }
    public void setRecipient(String name, String phone, String address) {
        this.recipientName = name; this.recipientPhone = phone; this.deliveryAddress = address;
        this.address = address;
    }
    public void markPaid(LocalDateTime paidAt) { this.paymentStatus = "PAID"; this.paidAt = paidAt; }
    public void setRiderId(Long riderId) { this.riderId = riderId; }
}
