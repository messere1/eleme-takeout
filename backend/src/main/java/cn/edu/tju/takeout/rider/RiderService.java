package cn.edu.tju.takeout.rider;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.map.MapService;
import cn.edu.tju.takeout.order.OrderMapper;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderService {
    private final OrderMapper orders;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private MapService mapService;

    public RiderService(OrderMapper orders) {
        this.orders = orders;
    }

    public List<RiderOrderView> available() {
        return orders.findReadyForDelivery().stream().map(RiderOrderView::available).toList();
    }

    public List<RiderOrderView> mine(Long riderId) {
        return orders.findByRiderId(riderId).stream().map(RiderOrderView::assigned).toList();
    }

    @Transactional
    public RiderOrderView claim(Long riderId, Long orderId) {
        if (orders.claimForDelivery(orderId, riderId) == 0) {
            throw BusinessException.conflict("订单已被领取、未支付或状态不可配送");
        }
        if (mapService != null) {
            mapService.notifyOrderStatusChanged(orderId);
        }
        return assignedOrder(orderId);
    }

    @Transactional
    public RiderOrderView deliver(Long riderId, Long orderId) {
        if (orders.markDelivered(orderId, riderId) == 0) {
            throw BusinessException.conflict("订单不属于当前骑手或状态不可送达");
        }
        if (mapService != null) {
            mapService.notifyOrderStatusChanged(orderId);
        }
        return assignedOrder(orderId);
    }

    private RiderOrderView assignedOrder(Long orderId) {
        return RiderOrderView.assigned(orders.findById(orderId)
                .orElseThrow(() -> BusinessException.notFound("订单不存在")));
    }
}
