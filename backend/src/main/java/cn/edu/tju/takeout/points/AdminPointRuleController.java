package cn.edu.tju.takeout.points;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import cn.edu.tju.takeout.common.PageRequest;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v2/admin/point-rules")
public class AdminPointRuleController {
    private final PointRuleService service;

    AdminPointRuleController(PointRuleService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<Map<String,Object>> list(@RequestParam(required=false) PointRule.Kind kind,
            @RequestParam(required=false) PointRule.Channel channel,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.list(kind, channel, new PageRequest(page, size)));
    }

    @PostMapping
    public ApiResponse<PointRule> create(@AuthenticationPrincipal UserPrincipal actor,
            @RequestHeader(value="Idempotency-Key", required=false) String key, @RequestBody PointRule.Request request) {
        return ApiResponse.success(service.create(actor.userId(), key, request));
    }

    @PatchMapping("/{ruleId}")
    public ApiResponse<PointRule> toggle(@AuthenticationPrincipal UserPrincipal actor,
            @PathVariable long ruleId, @RequestBody PointRule.Toggle request) {
        return ApiResponse.success(service.toggle(actor.userId(), ruleId, request));
    }
}
