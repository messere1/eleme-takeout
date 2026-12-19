package cn.edu.tju.takeout.wallet;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import cn.edu.tju.takeout.common.PageRequest;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/orders")
public class CheckoutController {
    private final CheckoutService service;
    private final WalletCommands commands;

    public CheckoutController(CheckoutService service, WalletCommands commands) {
        this.service = service;
        this.commands = commands;
    }

    @PostMapping("/{orderId}/checkout-quotes")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Object> quote(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long orderId,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @RequestBody JsonNode body) {
        return ApiResponse.success(commands.run(actor, "quote" + "/" + orderId, key,
                body, () -> service.quote(actor.userId(), orderId, body)));
    }

    @PostMapping("/{orderId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Object> pay(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long orderId,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @RequestBody JsonNode body) {
        return ApiResponse.success(commands.run(actor, "pay" + "/" + orderId, key,
                body, () -> service.pay(actor.userId(), orderId, body)));
    }

    @PostMapping("/{orderId}/confirm")
    public ApiResponse<Object> confirm(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long orderId,
            @RequestHeader(value="Idempotency-Key", required=false) String key) {
        return ApiResponse.success(commands.run(actor, "confirm" + "/" + orderId, key,
                com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode(), () -> service.confirm(actor.userId(), orderId)));
    }
}
