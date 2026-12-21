package cn.edu.tju.takeout.review;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface ReviewMapper {
    record Reward(long id, long userId, Instant createdAt, int attempts) {}

    @Select("SELECT nextval('point_ids')")
    long nextId();

    @Select("SELECT EXISTS(SELECT 1 FROM point_redemptions WHERE order_id=#{order})")
    boolean isRedemption(long order);

    @Insert("""
            INSERT INTO order_reviews(id,order_id,user_id,shop_id,rating,content,created_at,next_attempt)
            VALUES(#{id},#{order},#{user},#{shop},#{rating},#{content},#{now},#{now})
            """)
    void insert(long id, long order, long user, long shop, int rating, String content, Instant now);

    @Select("SELECT id,rating,content,created_at FROM order_reviews WHERE order_id=#{order}")
    ReviewView find(long order);

    @Select("SELECT id,rating,content,created_at FROM order_reviews WHERE shop_id=#{shop} "
            + "ORDER BY created_at DESC,id DESC LIMIT #{size} OFFSET #{offset}")
    List<ReviewView> list(long shop, int size, int offset);

    @Select("SELECT COUNT(*) FROM order_reviews WHERE shop_id=#{shop}")
    long count(long shop);

    @Select("SELECT ROUND(AVG(CAST(rating AS DECIMAL(10,2))),2) FROM order_reviews WHERE shop_id=#{shop}")
    BigDecimal average(long shop);

    @Select("SELECT id,user_id,created_at,attempts FROM order_reviews WHERE reward_state='PENDING' "
            + "AND next_attempt<=#{now} ORDER BY next_attempt,id LIMIT 50")
    List<Reward> due(Instant now);

    @Select("SELECT id,user_id,created_at,attempts FROM order_reviews WHERE id=#{id} "
            + "AND reward_state='PENDING' AND next_attempt<=#{now} FOR UPDATE")
    Reward claim(long id, Instant now);

    @Update("UPDATE order_reviews SET reward_state='DONE' WHERE id=#{id}")
    void finish(long id);

    @Update("""
            UPDATE order_reviews
            SET next_attempt = #{retryAt},
                attempts = attempts + 1,
                reward_state = CASE WHEN attempts >= 4 THEN 'FAILED' ELSE 'PENDING' END
            WHERE id = #{id} AND reward_state = 'PENDING' AND attempts = #{attempts}
            """)
    void retry(long id, int attempts, Instant retryAt);
}
