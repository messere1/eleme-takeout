package cn.edu.tju.takeout.points;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.*;
import cn.edu.tju.takeout.order.RedemptionOrderService.Delivery;
import cn.edu.tju.takeout.wallet.WalletCommands;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v2")
public class PointMallController {
    private final PointMallService mall;
    private final WalletCommands commands;

    PointMallController(PointMallService mall, WalletCommands commands) {
        this.mall = mall;
        this.commands = commands;
    }

    @GetMapping("/points/mall/items")
    public ApiResponse<?> items(@RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(mall.items(null, new PageRequest(page, size)));
    }

    @GetMapping("/points/mall/items/{id}")
    public ApiResponse<?> item(@PathVariable long id) {
        return ApiResponse.success(mall.find(id, false));
    }

    private static long number(JsonNode body, String key, long min) {
        var v = body.path(key);
        if (!v.isIntegralNumber() || !v.canConvertToLong() || v.longValue() < min)
            throw BusinessException.validation(key + " 参数无效");
        return v.longValue();
    }

    private static String text(JsonNode body, String key, int max) {
        String value = body.path(key).asText("").strip();
        if (!body.path(key).isTextual() || value.isBlank() || value.length() > max)
            throw BusinessException.validation("请填写完整的收货信息");
        return value;
    }

    @PostMapping("/points/mall/redemptions")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<?> redeem(@AuthenticationPrincipal UserPrincipal actor,
            @RequestHeader(value="Idempotency-Key", required=false) String key, @RequestBody JsonNode body) {
        return ApiResponse.success(commands.run(actor, "mall/redeem", key, body, () -> {
            long qty = number(body, "quantity", 1);
            String phone = text(body, "recipientPhone", 11);
            if (!phone.matches("1[3-9][0-9]{9}") || qty > Integer.MAX_VALUE)
                throw BusinessException.validation("手机号或数量不正确");
            return mall.redeem(actor.userId(), number(body,"itemId",1), (int) qty, number(body,"pointsPrice",1),
                    body.hasNonNull("deliveryFeeCents") ? number(body,"deliveryFeeCents",0) : 0,
                    new Delivery(text(body,"recipientName",50), phone, text(body,"deliveryAddress",255)));
        }));
    }

    @GetMapping("/points/mall/redemptions")
    public ApiResponse<?> history(@AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(mall.history(actor.userId(), false, new PageRequest(page, size)));
    }

    @GetMapping("/points/mall/redemptions/{id}")
    public ApiResponse<?> detail(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long id) {
        return ApiResponse.success(mall.detail(actor.userId(), id));
    }

    @GetMapping("/merchant/points/products")
    public ApiResponse<?> products(@AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(mall.items(actor.userId(), new PageRequest(page, size)));
    }

    @GetMapping("/merchant/points/products/{id}")
    public ApiResponse<?> own(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long id) {
        return ApiResponse.success(mall.own(actor.userId(), id));
    }

    @PatchMapping("/merchant/points/products/{id}")
    public ApiResponse<?> configure(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long id,
            @RequestBody JsonNode body) {
        if (!body.path("enabled").isBoolean()) throw BusinessException.validation("请指定上架状态");
        if (body.hasNonNull("proportional") && !body.path("proportional").isBoolean()) {
            throw BusinessException.validation("proportional 参数无效");
        }
        return ApiResponse.success(mall.configure(actor.userId(), id, body.get("enabled").asBoolean(),
                body.hasNonNull("pointsPrice") ? number(body,"pointsPrice",1) : null, number(body,"expectedVersion",0),
                body.hasNonNull("newPriceCents") ? number(body,"newPriceCents",1) : null,
                body.path("proportional").isBoolean() && body.path("proportional").booleanValue()));
    }

    @GetMapping("/merchant/points/delivery")
    public ApiResponse<?> fee(@AuthenticationPrincipal UserPrincipal actor) {
        return ApiResponse.success(mall.fee(actor.userId(),null));
    }

    @PatchMapping("/merchant/points/delivery")
    public ApiResponse<?> updateFee(@AuthenticationPrincipal UserPrincipal actor,@RequestBody JsonNode body) {
        return ApiResponse.success(mall.fee(actor.userId(),number(body,"deliveryFeeCents",0)));
    }

    @GetMapping("/merchant/points/settlements")
    public ApiResponse<?> merchantTotals(@AuthenticationPrincipal UserPrincipal actor) {
        return ApiResponse.success(mall.totals(actor.userId()));
    }

    @GetMapping("/admin/points/settlements")
    public ApiResponse<?> totals() { return ApiResponse.success(mall.totals(null)); }

    @GetMapping("/merchant/points/orders")
    public ApiResponse<?> merchantOrders(@AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(mall.history(actor.userId(), true, new PageRequest(page, size)));
    }
}
