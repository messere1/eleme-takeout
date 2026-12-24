package cn.edu.tju.takeout.order;

import static org.assertj.core.api.Assertions.assertThat;

import cn.edu.tju.takeout.order.DeliveryMapView.Point;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeliveryMapServiceTest {

    @Test
    void pointForIsDeterministicAndLandsOnRoadIntersections() {
        Point a = DeliveryMapService.pointFor("天津大学北洋园校区 诚园6斋", "dest");
        Point b = DeliveryMapService.pointFor("天津大学北洋园校区 诚园6斋", "dest");
        Point c = DeliveryMapService.pointFor("天津大学北洋园校区 诚园8斋", "dest");
        assertThat(a).isEqualTo(b);
        assertThat(c).isNotEqualTo(a);
        assertThat(DeliveryMapService.ROAD_X).contains(a.x());
        assertThat(DeliveryMapService.ROAD_Y).contains(a.y());
    }

    @Test
    void buildRouteFollowsRoadGridAndUsesIntermediateRoadWhenAvailable() {
        List<Point> straight = DeliveryMapService.buildRoute(new Point(70, 70), new Point(190, 180));
        assertThat(straight).containsExactly(new Point(70, 70), new Point(190, 70), new Point(190, 180));

        List<Point> detour = DeliveryMapService.buildRoute(new Point(70, 70), new Point(320, 180));
        assertThat(detour).hasSize(4);
        assertThat(detour.get(0)).isEqualTo(new Point(70, 70));
        assertThat(detour.get(3)).isEqualTo(new Point(320, 180));
        assertThat(DeliveryMapService.ROAD_X).contains(detour.get(1).x());
        for (int i = 1; i < detour.size(); i++) {
            Point prev = detour.get(i - 1);
            Point cur = detour.get(i);
            assertThat(cur.x() == prev.x() || cur.y() == prev.y()).isTrue();
        }
    }

    @Test
    void pointAtInterpolatesAlongRoute() {
        List<Point> route = DeliveryMapService.buildRoute(new Point(70, 70), new Point(320, 180));
        assertThat(DeliveryMapService.pointAt(route, 0)).isEqualTo(new Point(70, 70));
        assertThat(DeliveryMapService.pointAt(route, 1)).isEqualTo(new Point(320, 180));
        Point middle = DeliveryMapService.pointAt(route, 0.5);
        assertThat(middle).isNotNull();
    }

    @Test
    void riderProgressDependsOnStatusAndElapsedTime() {
        LocalDateTime created = LocalDateTime.of(2026, 12, 22, 10, 0);
        Instant start = created.atZone(ZoneId.systemDefault()).toInstant();
        Order accepted = Order.created("M1", 1L, 1L, BigDecimal.TEN, created);
        accepted.changeStatus("ACCEPTED");
        assertThat(DeliveryMapService.riderProgress(accepted, start.plusSeconds(500))).isZero();

        Order delivering = Order.created("M2", 1L, 1L, BigDecimal.TEN, created);
        delivering.changeStatus("DELIVERING");
        double atStart = DeliveryMapService.riderProgress(delivering, start);
        double half = DeliveryMapService.riderProgress(
                delivering, start.plusMillis(DeliveryMapService.DELIVERY_WINDOW_MS / 2));
        double late = DeliveryMapService.riderProgress(
                delivering, start.plusMillis(DeliveryMapService.DELIVERY_WINDOW_MS * 5));
        assertThat(atStart).isCloseTo(0.08, org.assertj.core.data.Offset.offset(0.001));
        assertThat(half).isGreaterThan(atStart);
        assertThat(late).isEqualTo(0.97);

        Order delivered = Order.created("M3", 1L, 1L, BigDecimal.TEN, created);
        delivered.changeStatus("DELIVERED");
        assertThat(DeliveryMapService.riderProgress(delivered, start)).isEqualTo(1.0);
    }
}
