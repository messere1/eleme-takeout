package cn.edu.tju.takeout.rider;

import cn.edu.tju.takeout.common.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderRegistrationService {
    private final RiderMapper riders;
    private final PasswordEncoder passwordEncoder;

    public RiderRegistrationService(RiderMapper riders, PasswordEncoder passwordEncoder) {
        this.riders = riders;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public RiderView register(RiderRegistrationRequest request) {
        String name = request.riderName().trim();
        if (riders.findByName(name).isPresent()) {
            throw alreadyExists("骑手名称已存在");
        }
        if (riders.findByPhone(request.phone()).isPresent()) {
            throw alreadyExists("手机号已存在");
        }
        Rider rider = Rider.registered(name, request.phone(), passwordEncoder.encode(request.password()));
        riders.insertRegistration(rider);
        return RiderView.from(rider);
    }

    private BusinessException alreadyExists(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "RIDER_ALREADY_EXISTS", message);
    }
}
