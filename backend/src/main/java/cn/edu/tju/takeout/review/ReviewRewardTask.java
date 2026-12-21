package cn.edu.tju.takeout.review;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class ReviewRewardTask {
    private static final Logger LOG = LoggerFactory.getLogger(ReviewRewardTask.class);
    private final ReviewService service;
    private final ReviewMapper reviews;
    private final Clock clock;

    ReviewRewardTask(ReviewService service, ReviewMapper reviews, Clock clock) {
        this.service = service;
        this.reviews = reviews;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 1000)
    public void dispatch() {
        for (var event : reviews.due(clock.instant())) {
            try {
                service.reward(event.id());
            } catch (RuntimeException failure) {
                reviews.retry(event.id(), event.attempts(), clock.instant().plusSeconds(5L << event.attempts()));
                LOG.warn("评论奖励失败 reviewId={} attempt={}", event.id(), event.attempts() + 1, failure);
            }
        }
    }
}
