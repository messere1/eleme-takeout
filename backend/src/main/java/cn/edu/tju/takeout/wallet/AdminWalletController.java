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
@RequestMapping("/api/v2/admin")
public class AdminWalletController {
    private final WalletAdminService service;
    private final WalletCommands commands;

    public AdminWalletController(WalletAdminService service, WalletCommands commands) {
        this.service = service;
        this.commands = commands;
    }

    @GetMapping("/wallets")
    public ApiResponse<Object> wallets(
            @RequestParam(required=false) String ownerType,
            @RequestParam(required=false) Long ownerId,
            @RequestParam(required=false) String status,
            @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.wallets(ownerType, ownerId, status, new PageRequest(page, size)));
    }

    @GetMapping("/wallets/{id}")
    public ApiResponse<Object> detail(
            @PathVariable String id) {
        return ApiResponse.success(service.detail(id));
    }

    @GetMapping("/wallet-rules")
    public ApiResponse<Object> rules(
            @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.rules(new PageRequest(page, size)));
    }

    @PostMapping("/wallet-rules")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Object> publish(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @RequestBody JsonNode body) {
        return ApiResponse.success(commands.run(actor, "publish", key,
                body, () -> service.publish(actor.userId(), body)));
    }

    @PatchMapping("/wallets/{id}/credit-policy")
    public ApiResponse<Object> changePolicy(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable String id,
            @RequestBody JsonNode body) {
        return ApiResponse.success(service.changePolicy(actor.userId(), id, body));
    }

    @PatchMapping("/wallets/{id}/status")
    public ApiResponse<Object> changeStatus(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable String id,
            @RequestBody JsonNode body) {
        return ApiResponse.success(service.changeStatus(actor.userId(), id, body));
    }
}
