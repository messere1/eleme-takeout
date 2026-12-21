package cn.edu.tju.takeout.review;

import java.time.Instant;

/** 公开展示不包含顾客身份和原订单号。 */
public record ReviewView(long id, int rating, String content, Instant createdAt) {}
