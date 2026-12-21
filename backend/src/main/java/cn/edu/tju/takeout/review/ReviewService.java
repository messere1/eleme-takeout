package cn.edu.tju.takeout.review;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import cn.edu.tju.takeout.order.Order;
import cn.edu.tju.takeout.order.OrderMapper;
import cn.edu.tju.takeout.order.OrderStatus;
import cn.edu.tju.takeout.points.PointRule;
import cn.edu.tju.takeout.points.PointService;
import cn.edu.tju.takeout.shop.ShopMapper;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {
    private final OrderMapper orders;
    private final ShopMapper shops;
    private final ReviewMapper reviews;
    private final PointService points;
    private final Clock clock;

    ReviewService(OrderMapper orders, ShopMapper shops, ReviewMapper reviews, PointService points, Clock clock) {
        this.orders = orders;
        this.shops = shops;
        this.reviews = reviews;
        this.points = points;
        this.clock = clock;
    }

    private Order owned(long user, long order, boolean lock) {
        var row = (lock ? orders.findByIdForUpdate(order) : orders.findById(order))
                .orElseThrow(() -> BusinessException.notFound("订单不存在"));
        if (row.getUserId() != user) throw BusinessException.forbidden("只能查看或评价本人的订单");
        return row;
    }

    public ReviewView mine(long user, long order) {
        owned(user, order, false);
        return reviews.find(order);
    }

    @Transactional
    public ReviewView publish(long user, long order, Integer rating, String content) {
        if (rating == null || rating < 1 || rating > 5 || content == null || content.isBlank()
                || content.strip().length() > 500) {
            throw BusinessException.validation("请填写 1 至 5 星评分和 1 至 500 字的评论");
        }
        var row = owned(user, order, true);
        if (!OrderStatus.COMPLETED.name().equals(row.getStatus()) || !"PAID".equals(row.getPaymentStatus())) {
            throw BusinessException.conflict("仅可评价已支付且已确认收货的订单");
        }
        String text = content.strip();
        var prior = reviews.find(order);
        if (prior != null) {
            if (prior.rating() == rating && prior.content().equals(text)) return prior;
            throw BusinessException.conflict("该订单已评价");
        }
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        long id = reviews.nextId();
        reviews.insert(id, order, user, row.getShopId(), rating, text, now);
        if (reviews.isRedemption(order)) reviews.finish(id);
        return new ReviewView(id, rating, text, now);
    }

    public Map<String, Object> list(long shop, PageRequest page) {
        if (shops.findById(shop).isEmpty()) throw BusinessException.notFound("店铺不存在");
        var result = page.result(reviews.list(shop, page.size(), page.offset()), reviews.count(shop));
        result.put("averageRating", reviews.average(shop));
        return result;
    }

    @Transactional
    public void reward(long id) {
        var event = reviews.claim(id, clock.instant());
        if (event == null) return;
        points.grant(event.userId(), "review:" + id, PointRule.Channel.REVIEW_PUBLISHED, event.createdAt(), null);
        reviews.finish(id);
    }
}
