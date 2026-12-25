package cn.edu.tju.takeout.refund;

import cn.edu.tju.takeout.admin.AdminMapper;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import cn.edu.tju.takeout.order.Order;
import cn.edu.tju.takeout.order.OrderMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefundService {
    private static final Set<String> DECISION_STATUSES = Set.of("APPROVED", "REJECTED");

    private final RefundMapper refunds;
    private final OrderMapper orders;
    private final AdminMapper admins;

    public RefundService(RefundMapper refunds, OrderMapper orders, AdminMapper admins) {
        this.refunds = refunds;
        this.orders = orders;
        this.admins = admins;
    }

    @Transactional
    public RefundRequest create(Long actorId, Long orderId, CreateRefundRequest body) {
        Order order = orders.findByIdForUpdate(orderId)
                .orElseThrow(() -> BusinessException.notFound("订单不存在"));
        if (!order.getUserId().equals(actorId)) {
            throw BusinessException.forbidden("无权申请该订单退款");
        }
        order.requireLegacy();
        if (!"PAID".equals(order.getPaymentStatus())) {
            throw BusinessException.conflict("仅已支付订单可退款");
        }
        if (body == null || body.amount() == null || body.amount().compareTo(BigDecimal.ZERO) <= 0
                || body.amount().scale() > 2) {
            throw BusinessException.validation("退款金额必须大于0且最多两位小数");
        }

        BigDecimal remaining = order.getTotalAmount().subtract(refunds.reserved(orderId));
        if (remaining.compareTo(BigDecimal.ZERO) <= 0
                || body.amount().compareTo(remaining) > 0) {
            throw BusinessException.conflict("退款金额超过可退金额");
        }

        String reason = body.reason() == null ? "" : body.reason().trim();
        if (reason.isEmpty() || reason.length() > 255) {
            throw BusinessException.validation("退款原因不能为空");
        }
        List<String> evidence = body.evidenceUrls();
        if (evidence != null && evidence.stream().anyMatch(url -> url == null || url.isBlank())) {
            throw BusinessException.validation("退款证据地址不能为空");
        }

        RefundRequest refund = RefundRequest.pending(
                orderId,
                actorId,
                body.amount(),
                reason,
                evidence == null || evidence.isEmpty() ? null : String.join(",", evidence));
        refunds.insert(refund);
        return refund;
    }

    public List<RefundRequest> mine(Long actorId) {
        return refunds.findByUser(actorId);
    }

    public Map<String, Object> all(int page, int size) {
        PageRequest pagination = new PageRequest(page, size);
        return pagination.result(
                refunds.findPageForAdmin(size, pagination.offset()), refunds.countAll());
    }

    @Transactional
    public RefundRequest decide(Long actorId, Long id, String status) {
        requirePendingDecision(id, status);
        if (refunds.decide(id, status) == 0) {
            throw BusinessException.conflict("退款已处理");
        }
        // SRS §7：管理员写操作必须留痕（该端点由 SecurityConfig 限制为 ADMIN，principal 非空）。
        admins.audit(actorId, "SET_STATUS", "REFUND", id);
        return refunds.findById(id)
                .orElseThrow(() -> BusinessException.notFound("退款申请不存在"));
    }

    public List<RefundRequest> merchant(Long actorId) {
        return refunds.findByMerchant(actorId);
    }

    @Transactional
    public RefundRequest merchantDecide(Long actorId, Long id, String status) {
        if (status == null || !DECISION_STATUSES.contains(status)) {
            throw BusinessException.validation("退款处理状态不合法");
        }
        if (refunds.isWalletRefund(id)) {
            throw BusinessException.conflict("请使用钱包退款接口");
        }
        RefundRequest current = refunds.findById(id)
                .orElseThrow(() -> BusinessException.notFound("退款申请不存在"));
        if (!"PENDING".equals(current.getStatus())) {
            if (!refunds.belongsToMerchant(id, actorId)) {
                throw BusinessException.forbidden("退款申请不属于本店");
            }
            orders.findById(current.getOrderId()).ifPresent(Order::requireLegacy);
            throw BusinessException.conflict("退款已处理");
        }
        orders.findById(current.getOrderId()).ifPresent(Order::requireLegacy);
        if (refunds.decideForMerchant(id, actorId, status) == 0) {
            RefundRequest latest = refunds.findById(id)
                    .orElseThrow(() -> BusinessException.notFound("退款申请不存在"));
            if (!"PENDING".equals(latest.getStatus()) && refunds.belongsToMerchant(id, actorId)) {
                throw BusinessException.conflict("退款已处理");
            }
            throw BusinessException.forbidden("退款申请不属于本店");
        }
        return refunds.findById(id)
                .orElseThrow(() -> BusinessException.notFound("退款申请不存在"));
    }

    private void requirePendingDecision(Long id, String status) {
        // DECISION_STATUSES 由 Set.of 构造，是不可变集合：contains(null) 会抛 NPE 而不是返回 false。
        if (status == null || !DECISION_STATUSES.contains(status)) {
            throw BusinessException.validation("退款处理状态不合法");
        }
        if (refunds.isWalletRefund(id)) throw BusinessException.conflict("请使用钱包退款接口");
        RefundRequest current = refunds.findById(id)
                .orElseThrow(() -> BusinessException.notFound("退款申请不存在"));
        orders.findById(current.getOrderId()).ifPresent(Order::requireLegacy);
        if (!"PENDING".equals(current.getStatus())) {
            throw BusinessException.conflict("退款已处理");
        }
    }
}
