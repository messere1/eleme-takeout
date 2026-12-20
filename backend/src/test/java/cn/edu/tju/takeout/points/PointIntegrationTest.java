package cn.edu.tju.takeout.points;

import static org.assertj.core.api.Assertions.*;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class PointIntegrationTest {
    @Autowired PointService points;
    @Autowired PointRuleService rules;
    @Autowired JdbcTemplate db;
    @Autowired org.mybatis.spring.SqlSessionTemplate session;
    @Autowired Clock clock;

    @Test
    void grantsOnceAndConsumesEarliestExpiryFirst() {
        long user = 900001;
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,created_at) "
                + "VALUES(900001,'points_test','13900009999','test','test',CURRENT_TIMESTAMP)");
        var now = clock.instant();
        var channel = PointRule.Channel.ORDER_COMPLETED;
        assertThat(points.summary(user).availablePoints()).isZero();
        points.grant(user,"order:1",channel,now,new BigDecimal("200.99"));
        points.grant(user,"order:1",channel,now,new BigDecimal("200.99"));
        points.grant(user,"order:2",channel,now.minus(350, ChronoUnit.DAYS),BigDecimal.valueOf(100));
        assertThat(points.summary(user).expiringPoints()).isEqualTo(100);
        var amount = BigDecimal.TEN;
        var quote = points.previewDiscount(user,amount,150);
        assertThat(quote.pointsDiscount()).isEqualByComparingTo("1.50");
        assertThat(points.summary(user).availablePoints()).isEqualTo(300);
        assertThatThrownBy(() -> points.previewDiscount(user,amount,201)).isInstanceOf(BusinessException.class);
        long entry = points.spend(user,"pay:1",amount,quote);
        assertThat(points.spend(user,"pay:1",amount,quote)).isEqualTo(entry);
        assertThat(points.summary(user).expiringPoints()).isZero();
        assertThat(points.summary(user).availablePoints()).isEqualTo(150);
        assertThat(points.lots(user,new PageRequest(1,20))).containsEntry("total",2L);
        db.update("UPDATE point_lots SET expires_at=CURRENT_TIMESTAMP - INTERVAL '1' DAY WHERE user_id=?",user);
        // JDBC 修改测试数据不会使同一事务中的 MyBatis 一级缓存失效。
        session.clearCache();
        assertThat(points.summary(user).availablePoints()).isZero();
        points.expire(user);
        points.expire(user);
        assertThat(points.entries(user,"EXPIRE",null,null,new PageRequest(1,20))).containsEntry("total",1L);
    }

    @Test
    void createsRulesIdempotentlyAndKeepsVersions() {
        var now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        var request = new PointRule.Request(PointRule.Kind.EARN,PointRule.Channel.ORDER_COMPLETED,true,
                now,now.plusSeconds(3600),10,new PointRule.Config(0,2,30,null));
        var rule = rules.create(42,"key",request);
        assertThat(rules.create(42,"key",request)).isEqualTo(rule);
        assertThat(rules.toggle(rule.ruleId(),new PointRule.Toggle(false,1)).version()).isEqualTo(2);
        assertThat(rules.list(PointRule.Kind.EARN, PointRule.Channel.ORDER_COMPLETED,
                new PageRequest(1,20))).containsEntry("total",3L);
    }
}
