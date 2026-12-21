package cn.edu.tju.takeout.admin;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.ContactMask;
import cn.edu.tju.takeout.common.PageRequest;
import cn.edu.tju.takeout.merchant.Merchant;
import cn.edu.tju.takeout.merchant.MerchantMapper;
import cn.edu.tju.takeout.order.Order;
import cn.edu.tju.takeout.order.OrderMapper;
import cn.edu.tju.takeout.order.OrderStatus;
import cn.edu.tju.takeout.product.ProductMapper;
import cn.edu.tju.takeout.user.User;
import cn.edu.tju.takeout.user.UserMapper;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminService {
    private static final Set<String> PRODUCT_STATUSES = Set.of("ON_SALE", "OFF_SALE");

    private final UserMapper users;
    private final MerchantMapper merchants;
    private final ProductMapper products;
    private final OrderMapper orders;
    private final AdminMapper admins;

    public AdminService(
            UserMapper users,
            MerchantMapper merchants,
            ProductMapper products,
            OrderMapper orders,
            AdminMapper admins) {
        this.users = users;
        this.merchants = merchants;
        this.products = products;
        this.orders = orders;
        this.admins = admins;
    }

    public Map<String, Object> users(int page, int size) {
        PageRequest pagination = new PageRequest(page, size);
        List<Map<String, Object>> items = users.findPage(size, pagination.offset()).stream()
                .map(this::userView)
                .toList();
        return pagination.result(items, users.countAll());
    }

    public Map<String, Object> merchants(int page, int size) {
        PageRequest pagination = new PageRequest(page, size);
        List<Map<String, Object>> items = merchants.findPage(size, pagination.offset()).stream()
                .map(this::merchantView)
                .toList();
        return pagination.result(items, merchants.countAll());
    }

    public Map<String, Object> products(int page, int size) {
        PageRequest pagination = new PageRequest(page, size);
        return pagination.result(
                products.findPageForAdmin(size, pagination.offset()), products.countForAdmin());
    }

    public Map<String, Object> orders(
            String status, LocalDateTime startTime, LocalDateTime endTime, int page, int size) {
        PageRequest pagination = new PageRequest(page, size);
        String normalizedStatus = normalizeOrderStatus(status);
        validateTimeRange(startTime, endTime);
        List<AdminOrderView> items = orders
                .findPageForAdmin(normalizedStatus, startTime, endTime, size, pagination.offset())
                .stream()
                .map(this::orderView)
                .toList();
        return pagination.result(
                items, orders.countForAdmin(normalizedStatus, startTime, endTime));
    }

    @Transactional
    public void userStatus(Long actorId, Long id, String status) {
        boolean enabled = parseEnabled(status);
        if (users.setEnabled(id, enabled) == 0) {
            throw notFound();
        }
        admins.audit(actorId, "SET_STATUS", "USER", id);
    }

    @Transactional
    public void merchantStatus(Long actorId, Long id, String status) {
        boolean enabled = parseEnabled(status);
        if (merchants.setEnabled(id, enabled) == 0) {
            throw notFound();
        }
        admins.audit(actorId, "SET_STATUS", "MERCHANT", id);
    }

    @Transactional
    public void productStatus(Long actorId, Long id, String status) {
        validateStatus(status, PRODUCT_STATUSES);
        if (products.setStatusForAdmin(id, status) == 0) {
            throw notFound();
        }
        admins.audit(actorId, "SET_STATUS", "PRODUCT", id);
    }

    @Transactional
    public void orderStatus(Long actorId, Long id, String status) {
        validateStatus(status, OrderStatus.CODES);
        orders.findByIdForUpdate(id).ifPresent(Order::requireLegacy);
        if (orders.setStatusForAdmin(id, status) == 0) {
            throw notFound();
        }
        admins.audit(actorId, "SET_STATUS", "ORDER", id);
    }

    @Transactional
    public void administratorStatus(Long actorId, Long id, String status) {
        boolean enabled = parseEnabled(status);
        if (!enabled) {
            admins.lockEnabledIds();
        }
        Admin target = admins.findById(id).orElseThrow(this::notFound);
        if (!enabled && target.isEnabled() && admins.countEnabled() <= 1) {
            throw BusinessException.conflict("不能禁用最后一个管理员账号");
        }
        if (admins.setEnabled(id, enabled) == 0) {
            throw notFound();
        }
        admins.audit(actorId, "SET_STATUS", "ADMINISTRATOR", id);
    }

    private Map<String, Object> userView(User user) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", user.getId());
        view.put("username", user.getUsername());
        view.put("phone", ContactMask.adminPhone(user.getPhone()));
        view.put("nickname", user.getNickname());
        view.put("enabled", user.isEnabled());
        view.put("createdAt", user.getCreatedAt());
        return view;
    }

    private Map<String, Object> merchantView(Merchant merchant) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", merchant.getId());
        view.put("merchantName", merchant.getMerchantName());
        view.put("phone", ContactMask.adminPhone(merchant.getPhone()));
        view.put("businessScope", merchant.getBusinessScope());
        view.put("enabled", merchant.isEnabled());
        view.put("createdAt", merchant.getCreatedAt());
        return view;
    }

    private AdminOrderView orderView(Order order) {
        return AdminOrderView.from(order, ContactMask.adminPhone(order.getRecipientPhone()));
    }

    private boolean parseEnabled(String status) {
        return switch (status) {
            case "ENABLED" -> true;
            case "DISABLED" -> false;
            default -> throw BusinessException.validation("状态不合法");
        };
    }

    private String normalizeOrderStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        validateStatus(status, OrderStatus.CODES);
        return status;
    }

    private void validateStatus(String status, Set<String> allowedStatuses) {
        // allowedStatuses 由 Set.of 构造，是不可变集合：contains(null) 会抛 NPE 而不是返回 false。
        if (status == null || !allowedStatuses.contains(status)) {
            throw BusinessException.validation("资源状态不合法");
        }
    }

    private void validateTimeRange(LocalDateTime startTime, LocalDateTime endTime) {
        if (startTime != null && endTime != null && startTime.isAfter(endTime)) {
            throw BusinessException.validation("开始时间不能晚于结束时间");
        }
    }

    private BusinessException notFound() {
        return BusinessException.notFound("资源不存在");
    }
}
