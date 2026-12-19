package cn.edu.tju.takeout.review;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2")
public class ReviewController {
    private final ReviewService reviews;

    ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    public record PublishRequest(JsonNode rating, JsonNode content) {}

    @PostMapping("/orders/{orderId}/review")
    public ApiResponse<ReviewView> publish(@AuthenticationPrincipal UserPrincipal actor,
            @PathVariable long orderId, @RequestBody PublishRequest request) {
        if (request.rating() == null || !request.rating().isIntegralNumber() || !request.rating().canConvertToInt()
                || request.content() == null || !request.content().isTextual()) {
            throw BusinessException.validation("评分必须为整数，评论必须为文本");
        }
        return ApiResponse.success(reviews.publish(actor.userId(), orderId,
                request.rating().intValue(), request.content().textValue()));
    }

    @GetMapping("/orders/{orderId}/review")
    public ApiResponse<ReviewView> mine(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long orderId) {
        return ApiResponse.success(reviews.mine(actor.userId(), orderId));
    }

    @GetMapping("/shops/{shopId}/reviews")
    public ApiResponse<Map<String, Object>> list(@PathVariable long shopId,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(reviews.list(shopId, new PageRequest(page, size)));
    }
}
