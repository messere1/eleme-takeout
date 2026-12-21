package cn.edu.tju.takeout.rider;

import cn.edu.tju.takeout.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/riders")
public class RiderRegistrationController {
    private final RiderRegistrationService service;

    public RiderRegistrationController(RiderRegistrationService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<RiderView> register(@Valid @RequestBody RiderRegistrationRequest request) {
        return ApiResponse.success(service.register(request));
    }
}
