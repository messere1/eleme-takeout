package cn.edu.tju.takeout.wallet;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import cn.edu.tju.takeout.common.PageRequest;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/wallets/me")
public class WalletController {
    private final WalletService service;
    private final WalletCommands commands;

    public WalletController(WalletService service, WalletCommands commands) {
        this.service = service;
        this.commands = commands;
    }

    @GetMapping
    public ApiResponse<Object> summary(
            @AuthenticationPrincipal UserPrincipal actor) {
        return ApiResponse.success(service.summary(actor));
    }

    @GetMapping("/debts")
    public ApiResponse<Object> debts(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.debts(actor, new PageRequest(page, size)));
    }

    @GetMapping("/debts/{orderId}")
    public ApiResponse<Object> debt(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable long orderId) {
        return ApiResponse.success(service.debt(actor, orderId));
    }

    @GetMapping("/transactions")
    public ApiResponse<Object> history(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(required=false) String type,
            @RequestParam(required=false) Instant from,
            @RequestParam(required=false) Instant to,
            @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.history(actor, type, from, to, new PageRequest(page, size)));
    }

    @GetMapping("/transactions/{id}")
    public ApiResponse<Object> transaction(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable String id) {
        return ApiResponse.success(service.transaction(actor, id));
    }

    @PostMapping("/recharges")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Object> recharge(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @RequestBody JsonNode body) {
        return ApiResponse.success(commands.run(actor, "recharge", key,
                body, () -> service.recharge(actor, body)));
    }

    @PostMapping("/withdrawals")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Object> withdraw(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @RequestBody JsonNode body) {
        return ApiResponse.success(commands.run(actor, "withdraw", key,
                body, () -> service.withdraw(actor, body)));
    }

    @GetMapping("/withdrawals/{id}")
    public ApiResponse<Object> withdrawal(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable String id) {
        return ApiResponse.success(service.withdrawal(actor, id));
    }

    @PostMapping("/repayments")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Object> repay(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @RequestBody JsonNode body) {
        return ApiResponse.success(commands.run(actor, "repay", key,
                body, () -> service.repay(actor, body)));
    }
}
