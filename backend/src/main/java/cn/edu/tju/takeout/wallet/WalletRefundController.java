package cn.edu.tju.takeout.wallet;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import cn.edu.tju.takeout.common.PageRequest;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2")
public class WalletRefundController {
    private final WalletRefundService service;
    private final WalletCommands commands;

    public WalletRefundController(WalletRefundService service, WalletCommands commands) {
        this.service = service;
        this.commands = commands;
    }

    @PostMapping("/orders/{orderId}/refunds")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Object> apply(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long orderId,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @RequestBody JsonNode body) {
        return ApiResponse.success(commands.run(actor, "apply" + "/" + orderId, key,
                body, () -> service.apply(actor.userId(), orderId, body)));
    }

    @GetMapping("/refunds")
    public ApiResponse<Object> mine(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(required=false) Long orderId,
            @RequestParam(required=false) String status,
            @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.list(actor, orderId, status, new PageRequest(page, size)));
    }

    @GetMapping("/merchant/refunds")
    public ApiResponse<Object> merchant(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(required=false) Long orderId,
            @RequestParam(required=false) String status,
            @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.list(actor, orderId, status, new PageRequest(page, size)));
    }

    @GetMapping("/admin/refunds")
    public ApiResponse<Object> admin(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(required=false) Long orderId,
            @RequestParam(required=false) String status,
            @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.list(actor, orderId, status, new PageRequest(page, size)));
    }

    @GetMapping("/refunds/{id}")
    public ApiResponse<Object> detail(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable String id) {
        return ApiResponse.success(service.detail(actor, id));
    }

    @PatchMapping("/merchant/refunds/{id}")
    public ApiResponse<Object> merchantApprove(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable String id,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @RequestBody JsonNode body) {
        return ApiResponse.success(service.approve(commands,actor,id,key,body));
    }

    @PatchMapping("/admin/refunds/{id}")
    public ApiResponse<Object> adminApprove(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable String id,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @RequestBody JsonNode body) {
        return ApiResponse.success(service.approve(commands,actor,id,key,body));
    }
}
