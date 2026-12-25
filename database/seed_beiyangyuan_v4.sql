-- V4.0 天津大学北洋园校区（海河教育园 117.3139, 38.9980）周边门店与商品补充脚本（幂等）
-- 新增 8 家北洋园周边门店（id 2019~2026）、24 个店内分类、56 道菜品、10 件积分商城商品及 8 条真实评价。

-- 1. 新增 8 家北洋园周边商家（id 1019~1026，密码均为 abc123）
INSERT INTO merchants (id, merchant_name, phone, password_hash, business_scope, enabled, created_at) VALUES
  (1019, '北洋诚园铁板厨房', '13900139019', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '快餐便当', TRUE, CURRENT_TIMESTAMP - INTERVAL '10 days'),
  (1020, '雅观茶事鲜果饮品', '13900139020', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '奶茶饮品', TRUE, CURRENT_TIMESTAMP - INTERVAL '10 days'),
  (1021, '海教园骨汤麻辣烫', '13900139021', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '快餐便当', TRUE, CURRENT_TIMESTAMP - INTERVAL '9 days'),
  (1022, '北洋西门烤肉拌饭', '13900139022', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '快餐便当', TRUE, CURRENT_TIMESTAMP - INTERVAL '9 days'),
  (1023, '同砚路日式咖喱寿司', '13900139023', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '日韩料理', TRUE, CURRENT_TIMESTAMP - INTERVAL '8 days'),
  (1024, '津南老味锅贴羊汤', '13900139024', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '小吃炸物', TRUE, CURRENT_TIMESTAMP - INTERVAL '8 days'),
  (1025, '轻焙时光手作烘焙', '13900139025', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '甜品烘焙', TRUE, CURRENT_TIMESTAMP - INTERVAL '7 days'),
  (1026, '海河夜宵铁板炸串', '13900139026', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '烧烤夜宵', TRUE, CURRENT_TIMESTAMP - INTERVAL '7 days')
ON CONFLICT DO NOTHING;

-- 2. 新增 8 家北洋园校区周边门店（围绕 117.313912, 38.998028 分布，距离 60m~380m）
INSERT INTO shops (id, merchant_id, shop_name, notice, shop_address, image_url, cover_image_url, opening_time, closing_time, status, lng, lat, redemption_fee) VALUES
  (2019, 1019, '北洋诚园·铁板炒饭盖浇饭', '诚园宿舍楼下现炒铁板饭，出餐快分量足，满20减4免配送费', '天津大学北洋园校区诚园生活区一层A03', '/food/hunan-stirfry.jpg', '/food/hunan-stirfry.jpg', '07:00:00', '23:00:00', 'OPEN', 117.314350, 38.998420, 0),
  (2020, 1020, '雅观茶事·手打柠檬鲜果茶', '每日鲜切香水柠檬与杨枝甘露，第二杯半价免配送费', '海河教育园雅观路135号商业街106', '/food/fruit-tea.jpg', '/food/milk-tea.jpg', '09:00:00', '22:30:00', 'OPEN', 117.312850, 38.997480, 0),
  (2021, 1021, '海教园·大骨浓汤麻辣烫', '猪大骨慢熬奶白浓汤，麻酱蒜泥自由搭配，满25减5', '北洋园校区学三食堂东侧商铺B02', '/food/spicy-hotpot.jpg', '/food/spicy-hotpot.jpg', '10:00:00', '23:30:00', 'OPEN', 117.315620, 38.999150, 100),
  (2022, 1022, '北洋西门·秘制烤肉脆皮鸡拌饭', '炭火炙烤五花肉与现炸脆皮鸡，赠例汤与煎蛋，满22减4', '天津大学北洋园西门美食集市C08', '/food/cantonese-roast.jpg', '/food/cantonese-roast.jpg', '09:30:00', '23:00:00', 'OPEN', 117.311200, 38.998850, 0),
  (2023, 1023, '同砚路·炙烤寿司与咖喱蛋包饭', '滑嫩日式欧姆蛋包饭配三文鱼炙烤卷，满35减7', '海河教育园同砚路文创食集一层112', '/food/sushi.jpg', '/food/ramen-bowl.jpg', '10:30:00', '22:00:00', 'OPEN', 117.316800, 38.996900, 200),
  (2024, 1024, '津南老味·鲜肉锅贴与牛肉罩饼', '现包三鲜锅贴底脆汁多，配热乎牛杂汤，早午晚餐直达', '海河教育园慧学路美食广场1F-09', '/food/shaanxi-noodles.jpg', '/food/street-food.jpg', '06:30:00', '21:30:00', 'OPEN', 117.313100, 38.995950, 0),
  (2025, 1025, '轻焙时光·法式千层与冰美式', '北洋园郑东图书馆旁现烤贝果、千层蛋糕与精品手冲，免配送费', '北洋园校区郑东图书馆南侧咖啡屋', '/food/specialty-coffee.jpg', '/food/cake-bakery.jpg', '07:30:00', '21:30:00', 'OPEN', 117.315100, 38.996400, 0),
  (2026, 1026, '海河夜宵·铁板大鱿鱼与沈阳鸡架', '现烤秘制铁板鱿鱼、甜辣烤鸡架与小龙虾尾，夜宵20分钟热送', '海河教育园雅观路夜市广场东区12号', '/food/bbq-skewers.jpg', '/food/spicy-crayfish.jpg', '15:30:00', '23:59:00', 'OPEN', 117.310500, 38.996300, 200)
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

-- 3. 绑定新增 8 家门店经营品类
INSERT INTO shop_business_categories (shop_id, business_category_id)
SELECT s.shop_id, bc.id
FROM (VALUES
  (2019, '快餐便当'),
  (2020, '奶茶饮品'), (2020, '甜品烘焙'),
  (2021, '快餐便当'), (2021, '烧烤夜宵'),
  (2022, '快餐便当'), (2022, '小吃炸物'),
  (2023, '日韩料理'), (2023, '快餐便当'),
  (2024, '小吃炸物'), (2024, '快餐便当'),
  (2025, '甜品烘焙'), (2025, '奶茶饮品'), (2025, '健康轻食'),
  (2026, '烧烤夜宵'), (2026, '小吃炸物')
) AS s(shop_id, cat_name)
JOIN business_categories bc ON bc.name = s.cat_name
ON CONFLICT DO NOTHING;

-- 4. 补齐新增 8 家商家的钱包记录
INSERT INTO wallets (id, owner_type, owner_id, status, version, principal, bonus, frozen, vip, credit_limit, used_credit, grace_days, daily_bps, credit_reward, opening_principal) VALUES
  ('M-1019', 'MERCHANT', 1019, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1020', 'MERCHANT', 1020, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1021', 'MERCHANT', 1021, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1022', 'MERCHANT', 1022, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1023', 'MERCHANT', 1023, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1024', 'MERCHANT', 1024, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1025', 'MERCHANT', 1025, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0),
  ('M-1026', 'MERCHANT', 1026, 'ACTIVE', 1, 0, 0, 0, FALSE, 0, 0, 30, 0, 0, 0)
ON CONFLICT DO NOTHING;

-- 5. 新增 24 个店内分类（3056~3079）
INSERT INTO categories (id, shop_id, name, sort_order) VALUES
  (3056, 2019, '铁板招牌饭', 1), (3057, 2019, '锅气蛋炒饭', 2), (3058, 2019, '汤品小菜', 3),
  (3059, 2020, '爆打柠檬茶', 1), (3060, 2020, '芝士水果茶', 2), (3061, 2020, '轻乳鲜奶茶', 3),
  (3062, 2021, '骨汤麻辣烫', 1), (3063, 2021, '浓香麻辣拌', 2), (3064, 2021, '加料解辣饮', 3),
  (3065, 2022, '招牌烤肉饭', 1), (3066, 2022, '脆皮鸡双拼', 2), (3067, 2022, '小食饮品', 3),
  (3068, 2023, '日式蛋包饭', 1), (3069, 2023, '手握寿司卷', 2), (3070, 2023, '日式小食', 3),
  (3071, 2024, '现煎锅贴', 1),   (3072, 2024, '热汤面饼', 2),   (3073, 2024, '早餐饮品', 3),
  (3074, 2025, '现烤千层蛋糕', 1), (3075, 2025, '手冲冰咖', 2), (3076, 2025, '元气三明治', 3),
  (3077, 2026, '铁板爆款串', 1), (3078, 2026, '夜宵鸡架虾尾', 2), (3079, 2026, '冰爽解腻饮', 3)
ON CONFLICT DO NOTHING;

-- 6. 新增 56 道精选菜品（4152~4207）
INSERT INTO products (id, shop_id, category_id, name, description, price, stock, status, deleted, image_url) VALUES
  -- 2019 北洋诚园·铁板炒饭盖浇饭
  (4152, 2019, 3056, '黑椒铁板牛肉饭', '嫩滑牛肉片配洋葱青红椒，淋现磨黑椒汁配五常米饭', 21.00, 95, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4153, 2019, 3056, '孜然铁板五花肉盖饭', '肥瘦相间现煎五花肉撒满孜然白芝麻，喷香下饭', 19.50, 90, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4154, 2019, 3056, '照烧鸡腿滑蛋铁板饭', '去骨大鸡腿刷秘制照烧汁，配嫩滑流心蛋', 18.50, 100, 'ON_SALE', FALSE, '/food/cantonese-roast.jpg'),
  (4155, 2019, 3057, '扬州什锦鲜虾蛋炒饭', '粒粒分明金黄蛋炒饭配大颗虾仁、火腿丁与甜玉米', 17.00, 110, 'ON_SALE', FALSE, '/food/hero.jpg'),
  (4156, 2019, 3057, '老干妈牛肉粒酱油炒饭', '猛火快炒焦香十足，加送一颗溏心荷包蛋', 18.00, 95, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4157, 2019, 3058, '西红柿紫菜蛋花汤', '现煮清爽解腻，暖胃搭配', 5.00, 160, 'ON_SALE', FALSE, '/food/hero.jpg'),
  (4158, 2019, 3058, '凉拌爽口拍黄瓜', '现拍清脆黄瓜淋蒜泥香醋', 6.50, 120, 'ON_SALE', FALSE, '/food/salad.jpg'),

  -- 2020 雅观茶事·手打柠檬鲜果茶
  (4159, 2020, 3059, '鸭屎香手打暴打柠檬茶（大杯）', '潮汕凤凰单丛配广东香水柠檬现锤，清爽回甘', 14.00, 140, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4160, 2020, 3059, '青提茉莉冰柠茶', '新鲜阳光玫瑰青提果肉搭配冷泡茉莉绿茶', 16.00, 120, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4161, 2020, 3060, '满杯多肉杨枝甘露', '台农芒果肉、红西柚粒、西米与醇香椰奶', 18.00, 110, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4162, 2020, 3060, '芝士莓莓鲜果冰沙', '丹东红颜草莓现打冰沙配咸香芝士奶盖', 19.00, 95, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4163, 2020, 3061, '白桃乌龙鲜牛乳轻乳茶', '0植脂末原叶鲜奶，清新白桃香气顺滑不腻', 15.00, 130, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),
  (4164, 2020, 3061, '黑糖珍珠厚牛乳', '现熬焦香虎纹黑糖软糯珍珠配冰博克鲜奶', 16.00, 115, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),
  (4165, 2020, 3061, '桂花龙井轻乳茶', '明前龙井与金桂蜜香碰撞鲜牛乳', 15.50, 100, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),

  -- 2021 海教园·大骨浓汤麻辣烫
  (4166, 2021, 3062, '招牌肥牛鲜蔬骨汤麻辣烫', '精选肥牛卷、蟹柳、鱼豆腐、响铃卷与6种鲜蔬', 25.00, 100, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4167, 2021, 3062, '浓香番茄牛腩麻辣烫', '新疆熟透番茄熬制浓汤，酸甜开胃不辣首选', 27.00, 85, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4168, 2021, 3062, '川味藤椒牛油麻辣烫', '四川青花椒提香，麻辣过瘾配宽粉超入味', 26.00, 90, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4169, 2021, 3063, '东北老式麻酱粘糊麻辣拌', '双倍浓醇芝麻酱、陈醋与糖蒜拌匀，校园人气王', 24.00, 110, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4170, 2021, 3063, '干拌牛肉丸方便面套餐', '手打牛肉丸+午餐肉+芝士年糕+劲道方便面', 26.50, 80, 'ON_SALE', FALSE, '/food/ramen-bowl.jpg'),
  (4171, 2021, 3064, '现炸金黄黄金小馒头（6个）', '配香甜炼乳蘸酱，外脆内软', 9.00, 120, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4172, 2021, 3064, '冰镇酸梅汤解辣杯', '酸甜爽口，麻辣烫黄金搭档', 6.00, 150, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),

  -- 2022 北洋西门·秘制烤肉脆皮鸡拌饭
  (4173, 2022, 3065, '招牌黑椒烤五花肉拌饭', '炭火现烤滋滋冒油五花肉配海苔碎、玉米粒与沙拉酱', 20.00, 110, 'ON_SALE', FALSE, '/food/cantonese-roast.jpg'),
  (4174, 2022, 3065, '秘制蒜香烤鸡腿肉拌饭', '嫩滑去骨鸡腿肉搭配甜辣/千岛双酱', 19.00, 105, 'ON_SALE', FALSE, '/food/cantonese-roast.jpg'),
  (4175, 2022, 3066, '脆皮鸡+烤肉豪华双拼拌饭', '现炸卡兹脆皮鸡与炙烤五花肉一次吃过瘾，赠煎蛋', 24.00, 95, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4176, 2022, 3066, '芝士瀑布脆皮鸡拌饭', '浇满拉丝浓郁车打芝士酱，趁热拌饭绝了', 23.00, 85, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4177, 2022, 3066, '照烧肥牛温泉蛋拌饭', '肥牛洋葱焖煮入味，戳开流心温泉蛋裹满米饭', 23.50, 90, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4178, 2022, 3067, '现炸椒盐鸡米花（大份）', '金黄香酥，追剧学习小零食', 11.00, 120, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4179, 2022, 3067, '冰镇蜜桃乌龙茶', '解腻清爽500ml大瓶', 6.00, 140, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),

  -- 2023 同砚路·炙烤寿司与咖喱蛋包饭
  (4180, 2023, 3068, '招牌黄金炸猪排咖喱蛋包饭', '现炸酥脆厚切里脊猪排配日式浓醇苹果咖喱与旋风滑蛋', 31.00, 80, 'ON_SALE', FALSE, '/food/ramen-bowl.jpg'),
  (4181, 2023, 3068, '日式肥牛温泉蛋咖喱饭', '慢熬牛骨咖喱配鲜嫩肥牛片与滑蛋', 29.00, 85, 'ON_SALE', FALSE, '/food/ramen-bowl.jpg'),
  (4182, 2023, 3069, '炙烤焦糖三文鱼鹅肝寿司拼盘（8贯）', '现点现炙，配日式酱油与山葵', 42.00, 60, 'ON_SALE', FALSE, '/food/sushi.jpg'),
  (4183, 2023, 3069, '牛油果鳗鱼加州卷（8切）', '绵密牛油果裹蒲烧鳗鱼与脆蟹籽，口感丰富', 34.00, 70, 'ON_SALE', FALSE, '/food/sushi.jpg'),
  (4184, 2023, 3069, '北洋单人精选寿司礼盒（10贯）', '含三文鱼、玉子烧、北极贝、蟹柳与金枪鱼军舰', 38.00, 65, 'ON_SALE', FALSE, '/food/sushi.jpg'),
  (4185, 2023, 3070, '日式唐扬爆汁炸鸡块（5块）', '配美乃滋与鲜柠檬角', 16.00, 90, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4186, 2023, 3070, '日式海带豆腐味增汤', '热乎鲜美，配寿司绝佳', 7.00, 120, 'ON_SALE', FALSE, '/food/ramen-bowl.jpg'),

  -- 2024 津南老味·鲜肉锅贴与牛肉罩饼
  (4187, 2024, 3071, '招牌猪肉三鲜脆底锅贴（10只）', '鲜虾仁、韭黄与前腿肉现包现煎，冰花底超酥脆', 18.00, 100, 'ON_SALE', FALSE, '/food/street-food.jpg'),
  (4188, 2024, 3071, '牛肉大葱爆汁锅贴（10只）', '清真鲜牛肉馅配大葱提香，咬开满口肉汁', 20.00, 90, 'ON_SALE', FALSE, '/food/street-food.jpg'),
  (4189, 2024, 3071, '素三鲜鸡蛋木耳锅贴（10只）', '鸡蛋碎、黑木耳、粉条与虾皮，清香不腻', 15.00, 95, 'ON_SALE', FALSE, '/food/street-pancake.jpg'),
  (4190, 2024, 3072, '老味红焖牛肉罩饼', '筋道烙饼丝吸满浓郁牛骨卤汤，铺满大块卤牛肉', 22.00, 80, 'ON_SALE', FALSE, '/food/beef-noodles.jpg'),
  (4191, 2024, 3072, '滋补羊杂汤配芝麻烧饼', '慢熬奶白羊骨汤无膻味，配2个现烤酥皮烧饼', 23.00, 75, 'ON_SALE', FALSE, '/food/shaanxi-noodles.jpg'),
  (4192, 2024, 3073, '现磨黑芝麻核桃热豆浆', '香浓顺滑，早八暖胃首选', 5.00, 130, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),
  (4193, 2024, 3073, '老天津红豆莲子糯米粥', '绵密清甜，配锅贴正好', 7.00, 110, 'ON_SALE', FALSE, '/food/hero.jpg'),

  -- 2025 轻焙时光·法式千层与冰美式
  (4194, 2025, 3074, '法式榴莲千层蛋糕（切块）', '18层手工薄饼配动物淡奶油与马来西亚苏丹王榴莲', 29.00, 55, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4195, 2025, 3074, '宇治抹茶红豆毛巾卷', '微苦宇治抹茶奶油夹蜜渍红豆，轻甜不腻', 22.00, 65, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4196, 2025, 3074, '焦糖海盐巴斯克芝士蛋糕', '丝滑乳酪微焦表皮，下午茶高分爆款', 25.00, 60, 'ON_SALE', FALSE, '/food/specialty-coffee.jpg'),
  (4197, 2025, 3075, '冰橙香美式咖啡（大杯）', '鲜榨脐橙汁叠加意式双份浓缩，果香清爽提神', 18.00, 120, 'ON_SALE', FALSE, '/food/specialty-coffee.jpg'),
  (4198, 2025, 3075, '香草丝绒拿铁（热/冰）', '马达加斯加香草风味配绵密奶泡', 20.00, 110, 'ON_SALE', FALSE, '/food/specialty-coffee.jpg'),
  (4199, 2025, 3076, '烟熏三文鱼牛油果全麦三明治', '优质蛋白与膳食纤维，图书馆自习轻食优选', 26.00, 70, 'ON_SALE', FALSE, '/food/salad.jpg'),
  (4200, 2025, 3076, '照烧鸡胸溏心蛋贝果', '低脂饱腹，搭配美式咖啡超值', 22.00, 80, 'ON_SALE', FALSE, '/food/salad.jpg'),

  -- 2026 海河夜宵·铁板大鱿鱼与沈阳鸡架
  (4201, 2026, 3077, '铁板秘制酱烤大鱿鱼（2大串）', '整只深海大鱿鱼铁板压烤，刷秘制甜辣蒜蓉酱', 26.00, 90, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4202, 2026, 3077, '果木炭烤羊肉小串（15串）', '现穿鲜切羔羊肉，肥瘦相间外焦里嫩', 36.00, 85, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4203, 2026, 3077, '铁板脆皮淀粉肠+烤面筋套餐', '夜市灵魂双拼，撒满孜然辣椒面', 16.00, 130, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4204, 2026, 3078, '正宗沈阳熏拌甜辣鸡架', '老汤熏制后现拌陈醋白糖辣椒油，越啃越香', 19.00, 100, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4205, 2026, 3078, '蒜蓉爆炒小龙虾尾（大份）', '去头饱满虾尾配年糕与面条，夜宵必点', 45.00, 65, 'ON_SALE', FALSE, '/food/spicy-crayfish.jpg'),
  (4206, 2026, 3079, '冰镇生打百香果青柠水（1L）', '大桶冰爽，宿舍开黑聚会必备', 14.00, 110, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4207, 2026, 3079, '冰镇北冰洋橘子汽水（2罐）', '经典玻璃/听装，冰爽解腻', 10.00, 150, 'ON_SALE', FALSE, '/food/fruit-tea.jpg')
ON CONFLICT (id) DO UPDATE SET
  name = EXCLUDED.name,
  description = EXCLUDED.description,
  price = EXCLUDED.price,
  image_url = EXCLUDED.image_url,
  status = 'ON_SALE',
  deleted = FALSE;

-- 7. 将 10 道北洋园热销单品加入积分商城
UPDATE products SET points_enabled = TRUE, points_price = 190, points_version = GREATEST(points_version, 1) WHERE id = 4159; -- 鸭屎香手打柠檬茶
UPDATE products SET points_enabled = TRUE, points_price = 240, points_version = GREATEST(points_version, 1) WHERE id = 4161; -- 杨枝甘露
UPDATE products SET points_enabled = TRUE, points_price = 280, points_version = GREATEST(points_version, 1) WHERE id = 4152; -- 黑椒铁板牛肉饭
UPDATE products SET points_enabled = TRUE, points_price = 320, points_version = GREATEST(points_version, 1) WHERE id = 4169; -- 东北老式麻酱麻辣拌
UPDATE products SET points_enabled = TRUE, points_price = 260, points_version = GREATEST(points_version, 1) WHERE id = 4173; -- 黑椒烤五花肉拌饭
UPDATE products SET points_enabled = TRUE, points_price = 230, points_version = GREATEST(points_version, 1) WHERE id = 4187; -- 猪肉三鲜锅贴
UPDATE products SET points_enabled = TRUE, points_price = 250, points_version = GREATEST(points_version, 1) WHERE id = 4197; -- 冰橙香美式
UPDATE products SET points_enabled = TRUE, points_price = 340, points_version = GREATEST(points_version, 1) WHERE id = 4196; -- 巴斯克芝士蛋糕
UPDATE products SET points_enabled = TRUE, points_price = 260, points_version = GREATEST(points_version, 1) WHERE id = 4204; -- 沈阳熏拌鸡架
UPDATE products SET points_enabled = TRUE, points_price = 480, points_version = GREATEST(points_version, 1) WHERE id = 4184; -- 精选寿司礼盒

-- 8. 为 8 家北洋园新店补充真实感订单与评价（5038~5045, 6022~6029）
INSERT INTO orders (id, order_no, user_id, shop_id, total_amount, status, address, recipient_name, recipient_phone, delivery_address, payment_status, paid_at, rider_id, created_at, settlement_mode, shop_lng, shop_lat, delivery_lng, delivery_lat) VALUES
  (5038, 'BYY202612240038', 1001, 2019, 26.00, 'COMPLETED', '天津大学北洋园校区诚园6斋', '演示顾客', '13800138000', '天津大学北洋园校区诚园6斋', 'PAID', CURRENT_TIMESTAMP - INTERVAL '12 hours', 1, CURRENT_TIMESTAMP - INTERVAL '12 hours', 'WALLET', 117.314350, 38.998420, 117.313912, 38.998028),
  (5039, 'BYY202612240039', 1002, 2020, 32.00, 'COMPLETED', '天津大学北洋园校区格园3斋', '张同学', '13800138001', '天津大学北洋园校区格园3斋', 'PAID', CURRENT_TIMESTAMP - INTERVAL '11 hours', 2, CURRENT_TIMESTAMP - INTERVAL '11 hours', 'WALLET', 117.312850, 38.997480, 117.313912, 38.998028),
  (5040, 'BYY202612240040', 1003, 2021, 34.00, 'COMPLETED', '天津大学北洋园校区诚园4斋', '林晓晓', '13800138003', '天津大学北洋园校区诚园4斋', 'PAID', CURRENT_TIMESTAMP - INTERVAL '9 hours', 3, CURRENT_TIMESTAMP - INTERVAL '9 hours', 'WALLET', 117.315620, 38.999150, 117.313912, 38.998028),
  (5041, 'BYY202612240041', 1004, 2022, 24.00, 'COMPLETED', '天津大学北洋园校区第45教学楼', '王明远', '13800138004', '天津大学北洋园校区第45教学楼', 'PAID', CURRENT_TIMESTAMP - INTERVAL '8 hours', 1, CURRENT_TIMESTAMP - INTERVAL '8 hours', 'WALLET', 117.311200, 38.998850, 117.313912, 38.998028),
  (5042, 'BYY202612240042', 1001, 2023, 38.00, 'COMPLETED', '天津大学北洋园校区诚园6斋', '演示顾客', '13800138000', '天津大学北洋园校区诚园6斋', 'PAID', CURRENT_TIMESTAMP - INTERVAL '7 hours', 2, CURRENT_TIMESTAMP - INTERVAL '7 hours', 'WALLET', 117.316800, 38.996900, 117.313912, 38.998028),
  (5043, 'BYY202612240043', 1002, 2024, 25.00, 'COMPLETED', '天津大学北洋园校区格园3斋', '张同学', '13800138001', '天津大学北洋园校区格园3斋', 'PAID', CURRENT_TIMESTAMP - INTERVAL '5 hours', 4, CURRENT_TIMESTAMP - INTERVAL '5 hours', 'WALLET', 117.313100, 38.995950, 117.313912, 38.998028),
  (5044, 'BYY202612240044', 1003, 2025, 43.00, 'COMPLETED', '天津大学北洋园校区郑东图书馆', '林晓晓', '13800138003', '天津大学北洋园校区郑东图书馆', 'PAID', CURRENT_TIMESTAMP - INTERVAL '4 hours', 3, CURRENT_TIMESTAMP - INTERVAL '4 hours', 'WALLET', 117.315100, 38.996400, 117.313912, 38.998028),
  (5045, 'BYY202612240045', 1004, 2026, 45.00, 'COMPLETED', '天津大学北洋园校区诚园8斋', '王明远', '13800138004', '天津大学北洋园校区诚园8斋', 'PAID', CURRENT_TIMESTAMP - INTERVAL '2 hours', 1, CURRENT_TIMESTAMP - INTERVAL '2 hours', 'WALLET', 117.310500, 38.996300, 117.313912, 38.998028)
ON CONFLICT DO NOTHING;

INSERT INTO order_reviews (id, order_id, user_id, shop_id, rating, content, created_at, reward_state, attempts, next_attempt) VALUES
  (6022, 5038, 1001, 2019, 5, '就在诚园楼下，12分钟就送到宿舍了，黑椒牛肉铁板饭锅气十足！', CURRENT_TIMESTAMP - INTERVAL '11 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '11 hours'),
  (6023, 5039, 1002, 2020, 5, '鸭屎香柠檬茶太解渴了，杨枝甘露果肉满满，免配送费性价比超高。', CURRENT_TIMESTAMP - INTERVAL '10 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '10 hours'),
  (6024, 5040, 1003, 2021, 5, '东北老式麻酱麻辣拌香迷糊了，宽粉和肥牛给得特别足！', CURRENT_TIMESTAMP - INTERVAL '8 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '8 hours'),
  (6025, 5041, 1004, 2022, 5, '脆皮鸡加烤肉双拼太顶了，送到还是脆的，还贴心送了一颗煎蛋。', CURRENT_TIMESTAMP - INTERVAL '7 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '7 hours'),
  (6026, 5042, 1001, 2023, 5, '三文鱼炙烤卷和猪排咖喱蛋包饭都很好吃，包装精致干净。', CURRENT_TIMESTAMP - INTERVAL '6 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '6 hours'),
  (6027, 5043, 1002, 2024, 5, '三鲜锅贴底焦里嫩还会爆汁，配热乎羊杂汤冬天吃太舒服了！', CURRENT_TIMESTAMP - INTERVAL '4 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '4 hours'),
  (6028, 5044, 1003, 2025, 5, '就在郑东图书馆旁边，冰橙美式配榴莲千层，赶代码续命神器！', CURRENT_TIMESTAMP - INTERVAL '3 hours', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '3 hours'),
  (6029, 5045, 1004, 2026, 5, '铁板大鱿鱼和沈阳熏拌鸡架绝配，夜宵送得飞快还是热乎的！', CURRENT_TIMESTAMP - INTERVAL '1 hour', 'GRANTED', 1, CURRENT_TIMESTAMP - INTERVAL '1 hour')
ON CONFLICT DO NOTHING;

-- 9. 推进自增序列
SELECT setval(pg_get_serial_sequence('merchants', 'id'), COALESCE((SELECT MAX(id) FROM merchants), 1000) + 10, false);
SELECT setval(pg_get_serial_sequence('shops', 'id'), COALESCE((SELECT MAX(id) FROM shops), 2000) + 10, false);
SELECT setval(pg_get_serial_sequence('categories', 'id'), COALESCE((SELECT MAX(id) FROM categories), 3000) + 10, false);
SELECT setval(pg_get_serial_sequence('products', 'id'), COALESCE((SELECT MAX(id) FROM products), 4000) + 10, false);
SELECT setval(pg_get_serial_sequence('orders', 'id'), COALESCE((SELECT MAX(id) FROM orders), 5000) + 10, false);
