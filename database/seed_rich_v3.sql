-- V3.0 丰富演示数据脚本（幂等，可重复执行，不破坏已有账号与流水）
-- 扩充至 18 家特色门店、55 个分类、150+ 道菜品、24 件积分商城可兑商品、24 条真实感店铺评价、
-- 活跃配送订单与骑手轨迹点，以及演示顾客积分账本。

-- 1. 新增 2 名演示顾客与 2 名演示骑手（密码均为 abc123）
INSERT INTO users (id, username, phone, password_hash, nickname, address, address_lng, address_lat, enabled, created_at) VALUES
  (1003, 'tju_lin', '13800138003', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '林晓晓', '天津大学卫津路校区鹏翔公寓4斋302', 117.173200, 39.110850, TRUE, CURRENT_TIMESTAMP - INTERVAL '18 days'),
  (1004, 'tju_wang', '13800138004', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '王明远', '天津大学第25教学楼B区大厅', 117.171900, 39.108600, TRUE, CURRENT_TIMESTAMP - INTERVAL '15 days')
ON CONFLICT DO NOTHING;

INSERT INTO riders (id, rider_name, phone, password_hash, enabled) VALUES
  (3, 'rider_chen', '13700137003', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', TRUE),
  (4, 'rider_liu', '13700137004', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', TRUE)
ON CONFLICT DO NOTHING;

-- 2. 新增 6 家特色商家（id 1013~1018，密码均为 abc123）
INSERT INTO merchants (id, merchant_name, phone, password_hash, business_scope, enabled, created_at) VALUES
  (1013, '金记港式茶餐厅', '13900139013', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '快餐便当', TRUE, CURRENT_TIMESTAMP - INTERVAL '20 days'),
  (1014, '秦川老碗面馆', '13900139014', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '快餐便当', TRUE, CURRENT_TIMESTAMP - INTERVAL '19 days'),
  (1015, '蜀山老灶冒菜', '13900139015', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '烧烤夜宵', TRUE, CURRENT_TIMESTAMP - INTERVAL '18 days'),
  (1016, '暮光手冲咖啡', '13900139016', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '奶茶饮品', TRUE, CURRENT_TIMESTAMP - INTERVAL '16 days'),
  (1017, '潮汕鲜牛粿条', '13900139017', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '快餐便当', TRUE, CURRENT_TIMESTAMP - INTERVAL '14 days'),
  (1018, '星夜龙虾大排档', '13900139018', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '烧烤夜宵', TRUE, CURRENT_TIMESTAMP - INTERVAL '12 days')
ON CONFLICT DO NOTHING;

-- 3. 新增 6 家特色门店（id 2013~2018），配备真实天津大学卫津路商圈 GCJ-02 坐标
INSERT INTO shops (id, merchant_id, shop_name, notice, shop_address, image_url, cover_image_url, opening_time, closing_time, status, lng, lat, redemption_fee) VALUES
  (2013, 1013, '金记港式茶餐厅·明炉烧腊', '每日现烤蜜汁叉烧与脆皮烧鸭，配港式丝袜奶茶，满38减7', '鞍山西道时代数码广场一层108', '/food/cantonese-roast.jpg', '/food/cantonese-roast.jpg', '09:30:00', '22:30:00', 'OPEN', 117.168450, 39.112850, 200),
  (2014, 1014, '秦川老碗面·手工油泼面肉夹馍', '现扯宽面配秦椒热油，现烤酥脆白吉馍，满25减5', '卫津路92号天大北门食集B04', '/food/shaanxi-noodles.jpg', '/food/shaanxi-noodles.jpg', '08:00:00', '22:00:00', 'OPEN', 117.174600, 39.113150, 0),
  (2015, 1015, '蜀山老灶·成都牛肉冒菜干锅', '牛油高汤单锅现煮，千层肚鲜嫩脆爽，满32减6赠红糖冰粉', '白堤路学府商业街2楼212', '/food/spicy-hotpot.jpg', '/food/spicy-hotpot.jpg', '10:30:00', '23:30:00', 'OPEN', 117.165850, 39.109120, 200),
  (2016, 1016, '暮光手冲·精品咖啡与现烤可颂', '现磨SOE埃塞俄比亚豆，生椰拿铁与巴斯克蛋糕，免配送费', '天津大学卫津路校区科图西侧咖啡亭', '/food/specialty-coffee.jpg', '/food/specialty-coffee.jpg', '07:30:00', '21:30:00', 'OPEN', 117.172350, 39.109950, 0),
  (2017, 1017, '潮汕鲜牛·现切牛肉丸粿条', '每日鲜牛吊龙现切，牛骨慢熬8小时清汤，满30减5', '海光寺万德庄大街76号底商', '/food/beef-noodles.jpg', '/food/beef-noodles.jpg', '10:00:00', '23:00:00', 'OPEN', 117.178200, 39.111400, 200),
  (2018, 1018, '星夜虾馆·十三香小龙虾夜宵', '潜江鲜活青壳虾现刷现烧，配冰镇酸梅汤，满88减18', '鞍山西道夜市美食街A区16号', '/food/spicy-crayfish.jpg', '/food/spicy-crayfish.jpg', '16:00:00', '23:59:00', 'OPEN', 117.169950, 39.114450, 300)
ON CONFLICT (id) DO UPDATE SET
  shop_name = EXCLUDED.shop_name,
  notice = EXCLUDED.notice,
  shop_address = EXCLUDED.shop_address,
  image_url = EXCLUDED.image_url,
  cover_image_url = EXCLUDED.cover_image_url,
  lng = EXCLUDED.lng,
  lat = EXCLUDED.lat,
  redemption_fee = EXCLUDED.redemption_fee,
  status = 'OPEN';

-- 同步完善原有 12 家店铺坐标与积分兑换配送费（贴近天大卫津路周边真实分布）
UPDATE shops SET lng = 117.171450, lat = 39.108850, redemption_fee = 0   WHERE id = 2001;
UPDATE shops SET lng = 117.168900, lat = 39.110350, redemption_fee = 200 WHERE id = 2002;
UPDATE shops SET lng = 117.173850, lat = 39.111200, redemption_fee = 0   WHERE id = 2003;
UPDATE shops SET lng = 117.167200, lat = 39.107900, redemption_fee = 200 WHERE id = 2004;
UPDATE shops SET lng = 117.175100, lat = 39.109450, redemption_fee = 200 WHERE id = 2005;
UPDATE shops SET lng = 117.166500, lat = 39.111900, redemption_fee = 200 WHERE id = 2006;
UPDATE shops SET lng = 117.173100, lat = 39.108150, redemption_fee = 0   WHERE id = 2007;
UPDATE shops SET lng = 117.170400, lat = 39.107350, redemption_fee = 0   WHERE id = 2008;
UPDATE shops SET lng = 117.169200, lat = 39.106650, redemption_fee = 0   WHERE id = 2009;
UPDATE shops SET lng = 117.176300, lat = 39.112150, redemption_fee = 200 WHERE id = 2010;
UPDATE shops SET lng = 117.174200, lat = 39.107250, redemption_fee = 200 WHERE id = 2011;
UPDATE shops SET lng = 117.171850, lat = 39.111950, redemption_fee = 200 WHERE id = 2012;

-- 4. 绑定新增 6 家门店的经营品类
INSERT INTO shop_business_categories (shop_id, business_category_id)
SELECT s.shop_id, bc.id
FROM (VALUES
  (2013, '快餐便当'), (2013, '奶茶饮品'),
  (2014, '快餐便当'), (2014, '小吃炸物'),
  (2015, '快餐便当'), (2015, '烧烤夜宵'),
  (2016, '奶茶饮品'), (2016, '甜品烘焙'),
  (2017, '快餐便当'), (2017, '健康轻食'),
  (2018, '烧烤夜宵'), (2018, '小吃炸物')
) AS s(shop_id, cat_name)
JOIN business_categories bc ON bc.name = s.cat_name
ON CONFLICT DO NOTHING;

-- 5. 为新增用户与商家补齐钱包（保证钱包对账一致性）
INSERT INTO wallets (id, owner_type, owner_id, status, version, principal, bonus, frozen, vip, credit_limit, used_credit, grace_days, daily_bps, credit_reward, opening_principal) VALUES
  ('C-1003', 'CUSTOMER', 1003, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('C-1004', 'CUSTOMER', 1004, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1013', 'MERCHANT', 1013, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1014', 'MERCHANT', 1014, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1015', 'MERCHANT', 1015, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1016', 'MERCHANT', 1016, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1017', 'MERCHANT', 1017, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1018', 'MERCHANT', 1018, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0)
ON CONFLICT DO NOTHING;

-- 6. 新增 6 家门店的店内分类（3038~3055）
INSERT INTO categories (id, shop_id, name, sort_order) VALUES
  (3038, 2013, '招牌烧腊饭', 1), (3039, 2013, '港式小炒面点', 2), (3040, 2013, '冰室饮品', 3),
  (3041, 2014, '手工扯面', 1),   (3042, 2014, '酥脆肉夹馍', 2),   (3043, 2014, '凉菜汽水', 3),
  (3044, 2015, '招牌冒菜套餐', 1), (3045, 2015, '热卤小吃', 2),   (3046, 2015, '解辣甜品', 3),
  (3047, 2016, '精品特调咖啡', 1), (3048, 2016, '法式现烤烘焙', 2), (3049, 2016, '轻食早午餐', 3),
  (3050, 2017, '现切牛肉粿条', 1), (3051, 2017, '手打牛丸单点', 2), (3052, 2017, '广式凉茶', 3),
  (3053, 2018, '招牌小龙虾', 1),   (3054, 2018, '夜宵海鲜煲', 2),   (3055, 2018, '解腻冷饮', 3)
ON CONFLICT DO NOTHING;

-- 7. 新增 48 道高人气菜品（4104~4151）
INSERT INTO products (id, shop_id, category_id, name, description, price, stock, status, deleted, image_url) VALUES
  -- 2013 金记港式茶餐厅
  (4104, 2013, 3038, '蜜汁叉烧脆皮烧鸭双拼饭', '广式明炉挂炉现烤，配白灼菜心与秘制梅子酱', 32.00, 80, 'ON_SALE', FALSE, '/food/cantonese-roast.jpg'),
  (4105, 2013, 3038, '玫瑰豉油鸡腿饭', '嫩滑三黄鸡腿浸足秘制豉油卤汁，配泰国香米', 28.00, 65, 'ON_SALE', FALSE, '/food/cantonese-roast.jpg'),
  (4106, 2013, 3038, '滑蛋鲜虾仁盖饭', '嫩滑流心炒蛋包裹弹牙大虾仁，鲜香不腻', 30.00, 70, 'ON_SALE', FALSE, '/food/cantonese-roast.jpg'),
  (4107, 2013, 3039, '猛火干炒牛河', '宽河粉锅气十足，搭配嫩滑牛肉片与银芽', 29.00, 60, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4108, 2013, 3039, '冰火厚切菠萝油', '现烤酥皮菠萝包夹入冰凉安佳黄油片', 12.00, 90, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4109, 2013, 3039, '黯然销魂双蛋叉烧饭', '厚切蜜汁梅头叉烧配双颗流心煎蛋', 34.00, 50, 'ON_SALE', FALSE, '/food/cantonese-roast.jpg'),
  (4110, 2013, 3040, '正宗港式丝袜奶茶', '锡兰红茶拉茶撞黑白淡奶，茶韵醇厚顺滑', 15.00, 120, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),
  (4111, 2013, 3040, '手打暴打冻柠茶', '新鲜香水柠檬现锤出香，酸甜冰爽解腻', 14.00, 110, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),

  -- 2014 秦川老碗面
  (4112, 2014, 3041, '招牌三合一油泼扯面', '现拉宽面盖满西红柿鸡蛋、肉臊子与泼辣秦椒', 22.00, 95, 'ON_SALE', FALSE, '/food/shaanxi-noodles.jpg'),
  (4113, 2014, 3041, '岐山酸汤臊子面', '酸辣鲜香老汤底，配木耳胡萝卜肉丁臊子', 20.00, 80, 'ON_SALE', FALSE, '/food/beef-noodles.jpg'),
  (4114, 2014, 3041, '香辣牛肉拌面', '大块卤香腱子牛肉配劲道手工裤带面', 26.00, 75, 'ON_SALE', FALSE, '/food/shaanxi-noodles.jpg'),
  (4115, 2014, 3042, '老潼关酥皮腊汁肉夹馍', '千层金丝酥皮馍，夹满肥瘦相间炖烂腊汁肉', 14.00, 120, 'ON_SALE', FALSE, '/food/shaanxi-noodles.jpg'),
  (4116, 2014, 3042, '纯瘦腊汁肉夹馍', '精选猪前腿瘦肉慢火卤制，满口肉香不腻', 15.00, 100, 'ON_SALE', FALSE, '/food/street-food.jpg'),
  (4117, 2014, 3042, '青椒鸡蛋酥脆夹馍', '现炒虎皮青椒碎与土鸡蛋，平价管饱', 10.00, 110, 'ON_SALE', FALSE, '/food/street-pancake.jpg'),
  (4118, 2014, 3043, '秘制蒜蓉凉拌面筋皮', '筋道凉皮配面筋豆芽黄瓜丝，浇秘制油泼辣子', 13.00, 85, 'ON_SALE', FALSE, '/food/shaanxi-noodles.jpg'),
  (4119, 2014, 3043, '冰镇西安橘子汽水', '经典玻璃瓶/易拉罐橘子味汽水，吃面绝配', 5.00, 180, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),

  -- 2015 蜀山老灶冒菜
  (4120, 2015, 3044, '招牌嫩牛肉单人冒菜锅', '含鲜嫩牛肉、千层肚、午餐肉及6种时令鲜蔬', 32.00, 90, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4121, 2015, 3044, '脆爽毛肚肥牛双享冒菜', '精选巴沙鱼、毛肚、肥牛卷配成都牛油红汤', 38.00, 70, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4122, 2015, 3044, '麻酱浓香干拌麻辣拌', '东北浓醇芝麻酱加川味红油，拌匀更入味', 28.00, 85, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4123, 2015, 3045, '现炸川味椒麻小酥肉', '精选五花梅肉裹花椒面现炸，外酥里嫩', 16.00, 90, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4124, 2015, 3045, '热卤肥肠结配鹌鹑蛋', '慢卤入味无异味，搭配6颗Q弹虎皮鹌鹑蛋', 22.00, 60, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4125, 2015, 3045, '狼牙椒盐土豆条', '折耳根/葱花香菜可选，软糯香辣', 11.00, 100, 'ON_SALE', FALSE, '/food/street-food.jpg'),
  (4126, 2015, 3046, '手搓桂花红糖冰粉', '满料山楂碎、花生碎、葡萄干、小汤圆', 9.00, 120, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4127, 2015, 3046, '冰镇唯怡豆奶', '川渝火锅冒菜黄金解辣搭档', 6.00, 150, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),

  -- 2016 暮光手冲咖啡
  (4128, 2016, 3047, '厚乳生椰冰拿铁', '鲜榨冷压椰乳搭配双份深烘意式浓缩', 19.00, 140, 'ON_SALE', FALSE, '/food/specialty-coffee.jpg'),
  (4129, 2016, 3047, '海盐芝士冷萃美式', '12小时低温冷萃配绵密咸香海盐奶盖', 21.00, 100, 'ON_SALE', FALSE, '/food/specialty-coffee.jpg'),
  (4130, 2016, 3047, '桂花燕麦拿铁（热/冰）', 'OATLY燕麦奶融合金桂蜜香，乳糖友好', 22.00, 95, 'ON_SALE', FALSE, '/food/specialty-coffee.jpg'),
  (4131, 2016, 3047, '埃塞俄比亚花魁手冲', '柑橘与茉莉花风味，现磨手冲独立保温杯装', 28.00, 60, 'ON_SALE', FALSE, '/food/specialty-coffee.jpg'),
  (4132, 2016, 3048, '流心焦糖巴斯克芝士蛋糕', '新西兰奶油奶酪高温炙烤，内芯绵密微流心', 24.00, 55, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4133, 2016, 3048, '法国发酵黄油现烤可颂', '16层蜂窝酥皮，出炉麦香浓郁', 14.00, 80, 'ON_SALE', FALSE, '/food/specialty-coffee.jpg'),
  (4134, 2016, 3049, '烟熏鸡胸牛油果贝果', '全麦嚼劲贝果夹满溏心蛋、牛油果与鸡胸肉', 26.00, 65, 'ON_SALE', FALSE, '/food/salad.jpg'),
  (4135, 2016, 3049, '元气早餐咖啡可颂套餐', '生椰拿铁/美式任选 + 现烤发酵黄油可颂', 29.00, 75, 'ON_SALE', FALSE, '/food/specialty-coffee.jpg'),

  -- 2017 潮汕鲜牛粿条
  (4136, 2017, 3050, '吊龙鲜牛肉手打牛丸粿条', '现切嫩吊龙肉配4颗爆汁手打牛肉丸，附沙茶酱', 33.00, 80, 'ON_SALE', FALSE, '/food/beef-noodles.jpg'),
  (4137, 2017, 3050, '五花趾牛百叶双拼河粉', '脆嫩五花趾加爽口黑百叶，清汤芹菜粒提鲜', 36.00, 60, 'ON_SALE', FALSE, '/food/beef-noodles.jpg'),
  (4138, 2017, 3050, '潮汕浓香沙茶干拌牛肉粿', '独家秘制花生沙茶酱裹满爽滑粿条，送牛骨清汤', 29.00, 75, 'ON_SALE', FALSE, '/food/ramen-bowl.jpg'),
  (4139, 2017, 3051, '纯手工潮汕爆汁牛肉丸（8颗）', '千锤百打弹牙多汁，配炸蒜酥与芹菜末', 24.00, 85, 'ON_SALE', FALSE, '/food/beef-noodles.jpg'),
  (4140, 2017, 3051, '潮汕脆炸普宁豆干', '外皮金黄酥脆、内里嫩滑，配韭菜盐水蘸料', 14.00, 70, 'ON_SALE', FALSE, '/food/street-food.jpg'),
  (4141, 2017, 3051, '卤水拼盘（牛腱+牛肚+卤蛋）', '潮汕老卤小火浸煮，下饭配面俱佳', 28.00, 55, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4142, 2017, 3052, '古法现煮竹蔗茅根马蹄水', '清润甘甜降火，大杯500ml冰镇直达', 11.00, 110, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4143, 2017, 3052, '老盐黄皮气泡冰饮', '岭南特色咸甜风味，清爽解腻', 13.00, 90, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),

  -- 2018 星夜虾馆
  (4144, 2018, 3053, '招牌秘制十三香小龙虾（中份2斤）', '精选6-8钱鲜活青壳虾，配年糕黄瓜入味十足', 98.00, 45, 'ON_SALE', FALSE, '/food/spicy-crayfish.jpg'),
  (4145, 2018, 3053, '金汤浓蒜蓉小龙虾（中份2斤）', '整头新蒜现剁慢熬金黄蒜蓉汁，拌面一绝', 102.00, 40, 'ON_SALE', FALSE, '/food/spicy-crayfish.jpg'),
  (4146, 2018, 3053, '去头蒜蓉龙虾尾拌面单人餐', '免剥壳满碗Q弹虾尾，淋浓郁蒜蓉拌碱水面', 46.00, 65, 'ON_SALE', FALSE, '/food/spicy-crayfish.jpg'),
  (4147, 2018, 3054, '蒜蓉锡纸花甲粉丝煲', '吐沙干净大连鲜花甲，吸满海鲜汤汁龙口粉丝', 26.00, 80, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4148, 2018, 3054, '碳烤蒜蓉生蚝（半打6只）', '乳山肥美生蚝配秘制小米辣蒜蓉现烤', 48.00, 50, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4149, 2018, 3054, '毛豆花生卤味双拼', '八角桂皮入味，宿舍夜宵聚会必备下酒菜', 18.00, 90, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4150, 2018, 3055, '老北京桂花冰镇酸梅汤（1L分享装）', '乌梅山楂陈皮慢熬，夜宵解辣神器', 16.00, 100, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4151, 2018, 3055, '百香果青柠莫吉托（无酒精）', '气泡绵密清爽，配小龙虾恰到好处', 14.00, 110, 'ON_SALE', FALSE, '/food/fruit-tea.jpg')
ON CONFLICT (id) DO UPDATE SET
  name = EXCLUDED.name,
  description = EXCLUDED.description,
  price = EXCLUDED.price,
  image_url = EXCLUDED.image_url,
  status = 'ON_SALE',
  deleted = FALSE;

-- 8. 开启 22 件积分商城可兑换商品（让「积分商城」页面琳琅满目，覆盖饮品/甜品/小吃/招牌正餐）
UPDATE products SET points_enabled = TRUE, points_price = 180, points_version = GREATEST(points_version, 1) WHERE id = 4108; -- 冰火厚切菠萝油
UPDATE products SET points_enabled = TRUE, points_price = 220, points_version = GREATEST(points_version, 1) WHERE id = 4110; -- 正宗港式丝袜奶茶
UPDATE products SET points_enabled = TRUE, points_price = 200, points_version = GREATEST(points_version, 1) WHERE id = 4115; -- 老潼关肉夹馍
UPDATE products SET points_enabled = TRUE, points_price = 120, points_version = GREATEST(points_version, 1) WHERE id = 4126; -- 手搓桂花红糖冰粉
UPDATE products SET points_enabled = TRUE, points_price = 260, points_version = GREATEST(points_version, 1) WHERE id = 4128; -- 厚乳生椰冰拿铁
UPDATE products SET points_enabled = TRUE, points_price = 320, points_version = GREATEST(points_version, 1) WHERE id = 4132; -- 巴斯克芝士蛋糕
UPDATE products SET points_enabled = TRUE, points_price = 190, points_version = GREATEST(points_version, 1) WHERE id = 4133; -- 法国发酵黄油可颂
UPDATE products SET points_enabled = TRUE, points_price = 160, points_version = GREATEST(points_version, 1) WHERE id = 4142; -- 竹蔗茅根马蹄水
UPDATE products SET points_enabled = TRUE, points_price = 240, points_version = GREATEST(points_version, 1) WHERE id = 4149; -- 毛豆花生双拼
UPDATE products SET points_enabled = TRUE, points_price = 520, points_version = GREATEST(points_version, 1) WHERE id = 4146; -- 龙虾尾拌面单人餐
UPDATE products SET points_enabled = TRUE, points_price = 420, points_version = GREATEST(points_version, 1) WHERE id = 4104; -- 蜜汁叉烧烧鸭双拼饭
UPDATE products SET points_enabled = TRUE, points_price = 290, points_version = GREATEST(points_version, 1) WHERE id = 4112; -- 油泼扯面
UPDATE products SET points_enabled = TRUE, points_price = 230, points_version = GREATEST(points_version, 1) WHERE id = 4123; -- 现炸小酥肉
UPDATE products SET points_enabled = TRUE, points_price = 450, points_version = GREATEST(points_version, 1) WHERE id = 4136; -- 潮汕牛肉丸粿条
-- 同时把原有 12 家店铺中每个店铺最便宜或最热销的 1 道菜（前 8 家）也加入积分商城
WITH picked AS (
  SELECT DISTINCT ON (shop_id) id, price
  FROM products
  WHERE shop_id BETWEEN 2001 AND 2012 AND deleted = FALSE AND status = 'ON_SALE' AND stock > 10
  ORDER BY shop_id, price ASC, id ASC
)
UPDATE products p
SET points_enabled = TRUE,
    points_price = GREATEST(80, ROUND(picked.price * 14)::bigint),
    points_version = GREATEST(p.points_version, 1)
FROM picked
WHERE p.id = picked.id;

-- 9. 补充覆盖全部 18 家店铺的已完成演示订单（5020~5037）与 18 条真实感店铺评价（6001~6018），
-- 以及给已有已完成订单（5001, 5003, 5014, 1）补充评价（6019~6022），总计 22 条真实评价
INSERT INTO orders (id, order_no, user_id, shop_id, total_amount, status, address, recipient_name, recipient_phone, delivery_address, payment_status, paid_at, rider_id, created_at, settlement_mode, shop_lng, shop_lat, delivery_lng, delivery_lat) VALUES
  (5020, 'TJU202612200020', 1003, 2001, 24.50, 'COMPLETED', '天津大学卫津路校区鹏翔公寓4斋302', '林晓晓', '13800138003', '天津大学卫津路校区鹏翔公寓4斋302', 'PAID', CURRENT_TIMESTAMP - INTERVAL '4 days', 1, CURRENT_TIMESTAMP - INTERVAL '4 days', 'WALLET', 117.171450, 39.108850, 117.173200, 39.110850),
  (5021, 'TJU202612200021', 1004, 2002, 42.80, 'COMPLETED', '天津大学第25教学楼B区大厅', '王明远', '13800138004', '天津大学第25教学楼B区大厅', 'PAID', CURRENT_TIMESTAMP - INTERVAL '4 days', 2, CURRENT_TIMESTAMP - INTERVAL '4 days', 'WALLET', 117.168900, 39.110350, 117.171900, 39.108600),
  (5022, 'TJU202612200022', 1003, 2003, 29.00, 'COMPLETED', '天津大学卫津路校区鹏翔公寓4斋302', '林晓晓', '13800138003', '天津大学卫津路校区鹏翔公寓4斋302', 'PAID', CURRENT_TIMESTAMP - INTERVAL '3 days', 3, CURRENT_TIMESTAMP - INTERVAL '3 days', 'WALLET', 117.173850, 39.111200, 117.173200, 39.110850),
  (5023, 'TJU202612200023', 1004, 2004, 39.00, 'COMPLETED', '天津大学第25教学楼B区大厅', '王明远', '13800138004', '天津大学第25教学楼B区大厅', 'PAID', CURRENT_TIMESTAMP - INTERVAL '3 days', 1, CURRENT_TIMESTAMP - INTERVAL '3 days', 'WALLET', 117.167200, 39.107900, 117.171900, 39.108600),
  (5024, 'TJU202612200024', 1003, 2005, 56.00, 'COMPLETED', '天津大学卫津路校区鹏翔公寓4斋302', '林晓晓', '13800138003', '天津大学卫津路校区鹏翔公寓4斋302', 'PAID', CURRENT_TIMESTAMP - INTERVAL '3 days', 2, CURRENT_TIMESTAMP - INTERVAL '3 days', 'WALLET', 117.175100, 39.109450, 117.173200, 39.110850),
  (5025, 'TJU202612210025', 1004, 2006, 68.00, 'COMPLETED', '天津大学第25教学楼B区大厅', '王明远', '13800138004', '天津大学第25教学楼B区大厅', 'PAID', CURRENT_TIMESTAMP - INTERVAL '3 days', 4, CURRENT_TIMESTAMP - INTERVAL '3 days', 'WALLET', 117.166500, 39.111900, 117.171900, 39.108600),
  (5026, 'TJU202612210026', 1003, 2007, 36.00, 'COMPLETED', '天津大学卫津路校区鹏翔公寓4斋302', '林晓晓', '13800138003', '天津大学卫津路校区鹏翔公寓4斋302', 'PAID', CURRENT_TIMESTAMP - INTERVAL '2 days', 1, CURRENT_TIMESTAMP - INTERVAL '2 days', 'WALLET', 117.173100, 39.108150, 117.173200, 39.110850),
  (5027, 'TJU202612210027', 1004, 2008, 31.00, 'COMPLETED', '天津大学第25教学楼B区大厅', '王明远', '13800138004', '天津大学第25教学楼B区大厅', 'PAID', CURRENT_TIMESTAMP - INTERVAL '2 days', 2, CURRENT_TIMESTAMP - INTERVAL '2 days', 'WALLET', 117.170400, 39.107350, 117.171900, 39.108600),
  (5028, 'TJU202612210028', 1003, 2009, 18.50, 'COMPLETED', '天津大学卫津路校区鹏翔公寓4斋302', '林晓晓', '13800138003', '天津大学卫津路校区鹏翔公寓4斋302', 'PAID', CURRENT_TIMESTAMP - INTERVAL '2 days', 3, CURRENT_TIMESTAMP - INTERVAL '2 days', 'WALLET', 117.169200, 39.106650, 117.173200, 39.110850),
  (5029, 'TJU202612220029', 1004, 2010, 48.00, 'COMPLETED', '天津大学第25教学楼B区大厅', '王明远', '13800138004', '天津大学第25教学楼B区大厅', 'PAID', CURRENT_TIMESTAMP - INTERVAL '2 days', 4, CURRENT_TIMESTAMP - INTERVAL '2 days', 'WALLET', 117.176300, 39.112150, 117.171900, 39.108600),
  (5030, 'TJU202612220030', 1003, 2011, 34.00, 'COMPLETED', '天津大学卫津路校区鹏翔公寓4斋302', '林晓晓', '13800138003', '天津大学卫津路校区鹏翔公寓4斋302', 'PAID', CURRENT_TIMESTAMP - INTERVAL '1 day', 1, CURRENT_TIMESTAMP - INTERVAL '1 day', 'WALLET', 117.174200, 39.107250, 117.173200, 39.110850),
  (5031, 'TJU202612220031', 1004, 2012, 62.00, 'COMPLETED', '天津大学第25教学楼B区大厅', '王明远', '13800138004', '天津大学第25教学楼B区大厅', 'PAID', CURRENT_TIMESTAMP - INTERVAL '1 day', 2, CURRENT_TIMESTAMP - INTERVAL '1 day', 'WALLET', 117.171850, 39.111950, 117.171900, 39.108600),
  (5032, 'TJU202612230032', 1001, 2013, 47.00, 'COMPLETED', '天津大学北洋园校区诚园6斋', '演示顾客', '13800138000', '天津大学北洋园校区诚园6斋', 'PAID', CURRENT_TIMESTAMP - INTERVAL '20 hours', 3, CURRENT_TIMESTAMP - INTERVAL '20 hours', 'WALLET', 117.168450, 39.112850, 117.173200, 39.110850),
  (5033, 'TJU202612230033', 1002, 2014, 36.00, 'COMPLETED', '天津大学鹏翔公寓', '张同学', '13800138001', '天津大学鹏翔公寓', 'PAID', CURRENT_TIMESTAMP - INTERVAL '18 hours', 1, CURRENT_TIMESTAMP - INTERVAL '18 hours', 'WALLET', 117.174600, 39.113150, 117.171900, 39.108600),
  (5034, 'TJU202612230034', 1003, 2015, 48.00, 'COMPLETED', '天津大学卫津路校区鹏翔公寓4斋302', '林晓晓', '13800138003', '天津大学卫津路校区鹏翔公寓4斋302', 'PAID', CURRENT_TIMESTAMP - INTERVAL '14 hours', 2, CURRENT_TIMESTAMP - INTERVAL '14 hours', 'WALLET', 117.165850, 39.109120, 117.173200, 39.110850),
  (5035, 'TJU202612230035', 1004, 2016, 43.00, 'COMPLETED', '天津大学第25教学楼B区大厅', '王明远', '13800138004', '天津大学第25教学楼B区大厅', 'PAID', CURRENT_TIMESTAMP - INTERVAL '10 hours', 4, CURRENT_TIMESTAMP - INTERVAL '10 hours', 'WALLET', 117.172350, 39.109950, 117.171900, 39.108600),
  (5036, 'TJU202612240036', 1001, 2017, 44.00, 'COMPLETED', '天津大学北洋园校区诚园6斋', '演示顾客', '13800138000', '天津大学北洋园校区诚园6斋', 'PAID', CURRENT_TIMESTAMP - INTERVAL '6 hours', 1, CURRENT_TIMESTAMP - INTERVAL '6 hours', 'WALLET', 117.178200, 39.111400, 117.173200, 39.110850),
  (5037, 'TJU202612240037', 1002, 2018, 98.00, 'COMPLETED', '天津大学鹏翔公寓', '张同学', '13800138001', '天津大学鹏翔公寓', 'PAID', CURRENT_TIMESTAMP - INTERVAL '4 hours', 3, CURRENT_TIMESTAMP - INTERVAL '4 hours', 'WALLET', 117.169950, 39.114450, 117.171900, 39.108600)
ON CONFLICT DO NOTHING;

-- 为演示顾客 1001 与 1002 的 6 笔新单补充订单明细
INSERT INTO order_items (order_id, product_id, product_name, unit_price, quantity, subtotal)
SELECT v.order_id, v.product_id, v.product_name, v.unit_price, v.quantity, v.subtotal
FROM (VALUES
  (5032, 4104, '蜜汁叉烧脆皮烧鸭双拼饭', 32.00, 1, 32.00),
  (5032, 4110, '正宗港式丝袜奶茶', 15.00, 1, 15.00),
  (5033, 4112, '招牌三合一油泼扯面', 22.00, 1, 22.00),
  (5033, 4115, '老潼关酥皮腊汁肉夹馍', 14.00, 1, 14.00),
  (5034, 4120, '招牌嫩牛肉单人冒菜锅', 32.00, 1, 32.00),
  (5034, 4123, '现炸川味椒麻小酥肉', 16.00, 1, 16.00),
  (5035, 4128, '厚乳生椰冰拿铁', 19.00, 1, 19.00),
  (5035, 4132, '流心焦糖巴斯克芝士蛋糕', 24.00, 1, 24.00),
  (5036, 4136, '吊龙鲜牛肉手打牛丸粿条', 33.00, 1, 33.00),
  (5036, 4142, '古法现煮竹蔗茅根马蹄水', 11.00, 1, 11.00),
  (5037, 4144, '招牌秘制十三香小龙虾（中份2斤）', 98.00, 1, 98.00)
) AS v(order_id, product_id, product_name, unit_price, quantity, subtotal)
WHERE NOT EXISTS (SELECT 1 FROM order_items oi WHERE oi.order_id = v.order_id);

-- 22 条真实感评价覆盖全部 18 家店铺
INSERT INTO order_reviews (id, order_id, user_id, shop_id, rating, content, created_at, reward_state, attempts, next_attempt) VALUES
  (6001, 5020, 1003, 2001, 5, '北洋食堂出品一直很稳，饭菜送到宿舍还烫手，性价比太高了！', CURRENT_TIMESTAMP - INTERVAL '4 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '4 days'),
  (6002, 5021, 1004, 2002, 5, '麻辣香锅锅气很足，中辣刚刚好，肥牛和藕片都很入味，配送也很快。', CURRENT_TIMESTAMP - INTERVAL '4 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '4 days'),
  (6003, 5022, 1003, 2003, 5, '鲜果茶果肉超多，三分糖清爽不腻，杯口封得很严实一点没洒！', CURRENT_TIMESTAMP - INTERVAL '3 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '3 days'),
  (6004, 5023, 1004, 2004, 5, '厚切牛肉饼汁水很足，布里欧修面包松软香甜，薯条拿到还是脆的。', CURRENT_TIMESTAMP - INTERVAL '3 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '3 days'),
  (6005, 5024, 1003, 2005, 5, '汤面分离打包非常用心，豚骨汤浓郁鲜香，溏心蛋火候满分！', CURRENT_TIMESTAMP - INTERVAL '3 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '3 days'),
  (6006, 5025, 1004, 2006, 5, '锡纸保温做得很好，羊肉串肥瘦相间外焦里嫩，赶论文夜宵救星。', CURRENT_TIMESTAMP - INTERVAL '3 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '3 days'),
  (6007, 5026, 1003, 2007, 5, '动物奶油轻盈不甜腻，可颂层次分明，下午茶点单首选这家！', CURRENT_TIMESTAMP - INTERVAL '2 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '2 days'),
  (6008, 5027, 1004, 2008, 4, '食材新鲜种类多，热量标注很贴心，健身期减脂吃着很安心。', CURRENT_TIMESTAMP - INTERVAL '2 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '2 days'),
  (6009, 5028, 1003, 2009, 5, '正宗绿豆面煎饼果子，果蓖儿酥脆，配一碗老味嘎巴菜早八元气满满！', CURRENT_TIMESTAMP - INTERVAL '2 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '2 days'),
  (6010, 5029, 1004, 2010, 5, '无骨炸鸡外酥里嫩，甜辣酱和蜂蜜芥末双拼太赞了，腌萝卜很解腻。', CURRENT_TIMESTAMP - INTERVAL '2 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '2 days'),
  (6011, 5030, 1003, 2011, 5, '农家小炒肉绝对现炒非预制，辣椒香而不燥，五常米饭配着炫了两碗。', CURRENT_TIMESTAMP - INTERVAL '1 day', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '1 day'),
  (6012, 5031, 1004, 2012, 5, '手拍薄底披萨边焦香酥脆，芝士能拉丝，骑手不到20分钟就送到了。', CURRENT_TIMESTAMP - INTERVAL '1 day', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '1 day'),
  (6013, 5032, 1001, 2013, 5, '叉烧和烧鸭双拼分量扎实，丝袜奶茶茶味正宗，用积分抵扣还省了不少！', CURRENT_TIMESTAMP - INTERVAL '19 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '19 hours'),
  (6014, 5033, 1002, 2014, 5, '油泼扯面筋道爽滑，老潼关肉夹馍酥到掉渣，校园附近最正宗的西北味。', CURRENT_TIMESTAMP - INTERVAL '17 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '17 hours'),
  (6015, 5034, 1003, 2015, 5, '牛肉很嫩毛肚脆爽，牛油锅底香气扑鼻，送的红糖冰粉特别解辣！', CURRENT_TIMESTAMP - INTERVAL '13 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '13 hours'),
  (6016, 5035, 1004, 2016, 5, '生椰拿铁丝滑香醇，巴斯克芝士蛋糕口感绵密，早课提神必备。', CURRENT_TIMESTAMP - INTERVAL '9 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '9 hours'),
  (6017, 5036, 1001, 2017, 5, '吊龙牛肉嫩到惊艳，手打牛丸弹牙爆汁，牛骨清汤喝完暖暖的。', CURRENT_TIMESTAMP - INTERVAL '5 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '5 hours'),
  (6018, 5037, 1002, 2018, 5, '小龙虾个头饱满刷得超干净，十三香汤汁拌面绝了，宿舍聚餐一致好评！', CURRENT_TIMESTAMP - INTERVAL '3 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '3 hours'),
  (6019, 5001, 1001, 2002, 5, '第二次回购了，食材新鲜份量足，骑手地图位置更新很及时。', CURRENT_TIMESTAMP - INTERVAL '2 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '2 days'),
  (6020, 5003, 1001, 2005, 4, '三文鱼厚切新鲜，拉面汤底浓郁，包装精美没有洒漏。', CURRENT_TIMESTAMP - INTERVAL '2 days', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '2 days'),
  (6021, 5014, 1002, 2005, 5, '豚骨拉面加叉烧简直绝配，配送小哥态度很好！', CURRENT_TIMESTAMP - INTERVAL '1 day', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '1 day')
ON CONFLICT DO NOTHING;

-- 10. 为配送中订单（5002, 5013）补充真实坐标快照、活跃骑手位置与 6 段历史轨迹（点开订单详情即见实时高德路线）
UPDATE orders
SET shop_lng = 117.173850, shop_lat = 39.111200,
    delivery_lng = 117.170950, delivery_lat = 39.108650,
    rider_id = COALESCE(rider_id, 1)
WHERE id = 5002;

UPDATE orders
SET shop_lng = 117.173850, shop_lat = 39.111200,
    delivery_lng = 117.168600, delivery_lat = 39.108200,
    rider_id = COALESCE(rider_id, 2)
WHERE id = 5013;

INSERT INTO rider_locations (rider_id, order_id, lng, lat, speed, heading, accuracy, updated_at) VALUES
  (1, 5002, 117.172180, 39.109820, 5.40, 228.50, 8.00, CURRENT_TIMESTAMP),
  (2, 5013, 117.171240, 39.109680, 4.90, 236.00, 9.50, CURRENT_TIMESTAMP)
ON CONFLICT (rider_id) DO UPDATE SET
  order_id = EXCLUDED.order_id,
  lng = EXCLUDED.lng,
  lat = EXCLUDED.lat,
  speed = EXCLUDED.speed,
  heading = EXCLUDED.heading,
  updated_at = CURRENT_TIMESTAMP;

INSERT INTO order_delivery_tracks (order_id, rider_id, lng, lat, recorded_at)
SELECT t.order_id, t.rider_id, t.lng, t.lat, t.recorded_at
FROM (VALUES
  (5002, 1, 117.173850, 39.111200, CURRENT_TIMESTAMP - INTERVAL '6 minutes'),
  (5002, 1, 117.173520, 39.110920, CURRENT_TIMESTAMP - INTERVAL '5 minutes'),
  (5002, 1, 117.173140, 39.110640, CURRENT_TIMESTAMP - INTERVAL '4 minutes'),
  (5002, 1, 117.172780, 39.110350, CURRENT_TIMESTAMP - INTERVAL '3 minutes'),
  (5002, 1, 117.172450, 39.110080, CURRENT_TIMESTAMP - INTERVAL '2 minutes'),
  (5002, 1, 117.172180, 39.109820, CURRENT_TIMESTAMP - INTERVAL '1 minute'),
  (5013, 2, 117.173850, 39.111200, CURRENT_TIMESTAMP - INTERVAL '5 minutes'),
  (5013, 2, 117.173200, 39.110800, CURRENT_TIMESTAMP - INTERVAL '4 minutes'),
  (5013, 2, 117.172500, 39.110420, CURRENT_TIMESTAMP - INTERVAL '3 minutes'),
  (5013, 2, 117.171850, 39.110050, CURRENT_TIMESTAMP - INTERVAL '2 minutes'),
  (5013, 2, 117.171240, 39.109680, CURRENT_TIMESTAMP - INTERVAL '1 minute')
) AS t(order_id, rider_id, lng, lat, recorded_at)
WHERE NOT EXISTS (SELECT 1 FROM order_delivery_tracks existing WHERE existing.order_id = t.order_id);

-- 11. 为演示顾客 1001 与 1002 初始化真实积分账户、流水与批次（支持积分抵现与积分商城直接兑换）
INSERT INTO point_accounts (user_id, pending_offset_points) VALUES
  (1001, 0),
  (1002, 0)
ON CONFLICT DO NOTHING;

INSERT INTO point_entries (id, user_id, type, delta, balance_after, business_id, rule_id, rule_version, created_at) VALUES
  (8001, 1001, 'EARN', 800,  800,  'SEED:WELCOME:1001',   1, 1, CURRENT_TIMESTAMP - INTERVAL '10 days'),
  (8002, 1001, 'EARN', 460,  1260, 'SEED:ORDER:5001',     1, 1, CURRENT_TIMESTAMP - INTERVAL '5 days'),
  (8003, 1001, 'EARN', 700,  1960, 'SEED:ORDER:5003',     1, 1, CURRENT_TIMESTAMP - INTERVAL '3 days'),
  (8004, 1001, 'EARN', 470,  2430, 'SEED:ORDER:5032',     1, 1, CURRENT_TIMESTAMP - INTERVAL '1 day'),
  (8005, 1001, 'EARN', 250,  2680, 'SEED:REVIEW:6013',    1, 1, CURRENT_TIMESTAMP - INTERVAL '18 hours'),
  (8006, 1002, 'EARN', 600,  600,  'SEED:WELCOME:1002',   1, 1, CURRENT_TIMESTAMP - INTERVAL '8 days'),
  (8007, 1002, 'EARN', 700,  1300, 'SEED:ORDER:5014',     1, 1, CURRENT_TIMESTAMP - INTERVAL '2 days'),
  (8008, 1002, 'EARN', 550,  1850, 'SEED:ORDER:5037',     1, 1, CURRENT_TIMESTAMP - INTERVAL '4 hours')
ON CONFLICT DO NOTHING;

INSERT INTO point_lots (id, user_id, source_entry_id, granted_points, remaining_points, expires_at) VALUES
  (8101, 1001, 8001, 800, 800, CURRENT_TIMESTAMP + INTERVAL '180 days'),
  (8102, 1001, 8002, 460, 460, CURRENT_TIMESTAMP + INTERVAL '175 days'),
  (8103, 1001, 8003, 700, 700, CURRENT_TIMESTAMP + INTERVAL '173 days'),
  (8104, 1001, 8004, 470, 470, CURRENT_TIMESTAMP + INTERVAL '170 days'),
  (8105, 1001, 8005, 250, 250, CURRENT_TIMESTAMP + INTERVAL '25 days'),
  (8106, 1002, 8006, 600, 600, CURRENT_TIMESTAMP + INTERVAL '180 days'),
  (8107, 1002, 8007, 700, 700, CURRENT_TIMESTAMP + INTERVAL '170 days'),
  (8108, 1002, 8008, 550, 550, CURRENT_TIMESTAMP + INTERVAL '28 days')
ON CONFLICT DO NOTHING;

-- 12. 推进各表自增序列，防止后续新增数据主键冲突
SELECT setval(pg_get_serial_sequence('users', 'id'), COALESCE((SELECT MAX(id) FROM users), 1000) + 10, false);
SELECT setval(pg_get_serial_sequence('merchants', 'id'), COALESCE((SELECT MAX(id) FROM merchants), 1000) + 10, false);
SELECT setval(pg_get_serial_sequence('shops', 'id'), COALESCE((SELECT MAX(id) FROM shops), 2000) + 10, false);
SELECT setval(pg_get_serial_sequence('categories', 'id'), COALESCE((SELECT MAX(id) FROM categories), 3000) + 10, false);
SELECT setval(pg_get_serial_sequence('products', 'id'), COALESCE((SELECT MAX(id) FROM products), 4000) + 10, false);
SELECT setval(pg_get_serial_sequence('orders', 'id'), COALESCE((SELECT MAX(id) FROM orders), 5000) + 10, false);
SELECT setval(pg_get_serial_sequence('riders', 'id'), COALESCE((SELECT MAX(id) FROM riders), 10) + 5, false);
SELECT setval('point_ids', GREATEST(COALESCE((SELECT MAX(id) FROM point_lots), 9000), COALESCE((SELECT MAX(id) FROM point_entries), 9000), 9000) + 100, false);
