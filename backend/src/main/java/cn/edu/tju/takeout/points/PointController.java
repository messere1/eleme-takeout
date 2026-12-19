package cn.edu.tju.takeout.points;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import cn.edu.tju.takeout.common.PageRequest;
import java.time.Instant;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v2/points/me")
public class PointController {
    private final PointService service;

    PointController(PointService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<PointService.Summary> summary(@AuthenticationPrincipal UserPrincipal actor) {
        return ApiResponse.success(service.summary(actor.userId()));
    }

    @GetMapping("/entries")
    public ApiResponse<Map<String,Object>> entries(@AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(required=false) String type, @RequestParam(required=false) Instant from,
            @RequestParam(required=false) Instant to, @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.entries(actor.userId(), type, from, to, new PageRequest(page, size)));
    }

    @GetMapping("/lots")
    public ApiResponse<Map<String,Object>> lots(@AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(service.lots(actor.userId(), new PageRequest(page, size)));
    }
}
