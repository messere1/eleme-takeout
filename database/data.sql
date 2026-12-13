-- 外卖平台演示数据
-- 顾客和商家的演示密码统一为 abc123；下列值为 cost=10 的 BCrypt 哈希。

INSERT INTO users (
    id,
    username,
    phone,
    password_hash,
    nickname,
    address,
    created_at
)
VALUES (
    1001,
    'customer',
    '13800138000',
    '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq',
    '演示顾客',
    '天津大学北洋园校区',
    CURRENT_TIMESTAMP
)
ON CONFLICT DO NOTHING;

INSERT INTO merchants (
    id,
    merchant_name,
    phone,
    password_hash,
    business_scope,
    created_at
)
VALUES (
    1001,
    '梅园',
    '13900139000',
    '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq',
    '中式快餐',
    CURRENT_TIMESTAMP
)
ON CONFLICT DO NOTHING;

INSERT INTO shops (
    id,
    merchant_id,
    shop_name,
    notice,
    status
)
VALUES (
    2001,
    1001,
    '北洋餐厅',
    '营业时间 08:00—21:00',
    'OPEN'
)
ON CONFLICT DO NOTHING;

INSERT INTO categories (
    id,
    shop_id,
    name,
    sort_order
)
VALUES
    (3001, 2001, '热销', 1),
    (3002, 2001, '主食', 2)
ON CONFLICT DO NOTHING;

INSERT INTO products (
    id,
    shop_id,
    category_id,
    name,
    description,
    price,
    stock,
    status,
    deleted
)
VALUES
    (
        4001,
        2001,
        3001,
        '煎饼果子',
        '现做现卖',
        8.50,
        20,
        'ON_SALE',
        FALSE
    ),
    (
        4002,
        2001,
        3001,
        '鸡蛋灌饼',
        '香酥可口',
        7.00,
        0,
        'ON_SALE',
        FALSE
    ),
    (
        4003,
        2001,
        3002,
        '牛肉面',
        '暂时下架',
        15.00,
        10,
        'OFF_SALE',
        FALSE
    )
ON CONFLICT DO NOTHING;

-- 显式演示 ID 写入后同步序列，避免后续正常注册或新增数据发生主键碰撞。
SELECT setval(pg_get_serial_sequence('users', 'id'), GREATEST((SELECT MAX(id) FROM users), 1), true);
SELECT setval(pg_get_serial_sequence('merchants', 'id'), GREATEST((SELECT MAX(id) FROM merchants), 1), true);
SELECT setval(pg_get_serial_sequence('shops', 'id'), GREATEST((SELECT MAX(id) FROM shops), 1), true);
SELECT setval(pg_get_serial_sequence('categories', 'id'), GREATEST((SELECT MAX(id) FROM categories), 1), true);
SELECT setval(pg_get_serial_sequence('products', 'id'), GREATEST((SELECT MAX(id) FROM products), 1), true);

-- V2.0 丰富演示数据脚本（幂等，可直接在已有数据库上重复执行，不覆盖已有账号密码）
-- 覆盖全部 8 个经营品类、12 家精选校园/商圈店铺、38 个店内分类、108 道真实感菜品及演示订单。

-- 1. 确保 8 大经营品类存在
INSERT INTO business_categories (name, default_category, enabled) VALUES
  ('快餐便当', TRUE, TRUE),
  ('小吃炸物', TRUE, TRUE),
  ('奶茶饮品', TRUE, TRUE),
  ('汉堡披萨', TRUE, TRUE),
  ('日韩料理', TRUE, TRUE),
  ('烧烤夜宵', TRUE, TRUE),
  ('甜品烘焙', TRUE, TRUE),
  ('健康轻食', TRUE, TRUE)
ON CONFLICT (name) DO NOTHING;

-- 2. 补充演示商家（密码均为 abc123，BCrypt cost=10；已有 id=1001 梅园保持不动）
INSERT INTO merchants (id, merchant_name, phone, password_hash, business_scope, enabled, created_at) VALUES
  (1002, '川味江湖餐饮', '13900139002', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '川湘菜系', TRUE, CURRENT_TIMESTAMP),
  (1003, '北洋手作茶馆', '13900139003', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '奶茶饮品', TRUE, CURRENT_TIMESTAMP),
  (1004, '麦香堡快餐', '13900139004', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '汉堡披萨', TRUE, CURRENT_TIMESTAMP),
  (1005, '樱花亭料理', '13900139005', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '日韩料理', TRUE, CURRENT_TIMESTAMP),
  (1006, '老味碳烤烧烤', '13900139006', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '烧烤夜宵', TRUE, CURRENT_TIMESTAMP),
  (1007, '云朵法式烘焙', '13900139007', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '甜品烘焙', TRUE, CURRENT_TIMESTAMP),
  (1008, '轻食主义沙拉', '13900139008', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '健康轻食', TRUE, CURRENT_TIMESTAMP),
  (1009, '津门老字号早点', '13900139009', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '小吃炸物', TRUE, CURRENT_TIMESTAMP),
  (1010, '首尔炸鸡社', '13900139010', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '日韩料理', TRUE, CURRENT_TIMESTAMP),
  (1011, '湘里人家现炒', '13900139011', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '快餐便当', TRUE, CURRENT_TIMESTAMP),
  (1012, '意面窑烤工坊', '13900139012', '$2a$10$EkQnuxhMEdZZU1fRy75TFOsuBbsstJ7uCjkEGwxaGd6EaQFjVhNkq', '汉堡披萨', TRUE, CURRENT_TIMESTAMP)
ON CONFLICT DO NOTHING;

-- 3. 丰富北洋餐厅（id=2001）封面与信息，并新增 11 家特色店铺
UPDATE shops
SET notice = '天大北洋园人气食堂 · 现做热食20分钟达，满20减4，支持积分抵现',
    shop_address = '天津大学北洋园校区学一食堂一层',
    image_url = '/food/hero.jpg',
    cover_image_url = '/food/hero.jpg',
    opening_time = '06:30:00',
    closing_time = '23:00:00',
    status = 'OPEN'
WHERE id = 2001;

INSERT INTO shops (id, merchant_id, shop_name, notice, shop_address, image_url, cover_image_url, opening_time, closing_time, status) VALUES
  (2002, 1002, '川味江湖·麻辣香锅', '现炒川味香锅，微辣/中辣/特辣任选，满30减6、满50减12', '北洋园商业街A座108号', '/food/spicy-hotpot.jpg', '/food/spicy-hotpot.jpg', '10:00:00', '23:30:00', 'OPEN'),
  (2003, 1003, '茶颜手作·鲜果茶馆', '每日鲜切时令水果搭配原叶现萃茶底，第二杯半价免配送费', '海河教育园雅观路美食广场1F', '/food/fruit-tea.jpg', '/food/milk-tea.jpg', '09:30:00', '22:30:00', 'OPEN'),
  (2004, 1004, '麦香堡·美式手作汉堡', '现煎厚切安格斯牛肉饼配手工布里欧修面包，满35减7', '天津大学北洋园西门美食街B12', '/food/burger.jpg', '/food/burger.jpg', '09:00:00', '23:59:00', 'OPEN'),
  (2005, 1005, '樱花亭·豚骨拉面寿司', '12小时熬制浓郁豚骨汤底，三文鱼每日冷链直达，满45减8', '同砚路文创商业街二层205', '/food/ramen-bowl.jpg', '/food/sushi.jpg', '10:30:00', '22:00:00', 'OPEN'),
  (2006, 1006, '老味碳烤·深夜烧烤局', '纯果木炭火现烤内蒙古羔羊肉串，保温锡纸打包，夜宵必点', '海教园夜市美食城东区8号', '/food/bbq-skewers.jpg', '/food/bbq-skewers.jpg', '16:30:00', '23:59:00', 'OPEN'),
  (2007, 1007, '云朵法式烘焙坊', '动物奶油每日现打，法式千层与现烤可颂，下午茶免配送费', '北洋园南门轻奢生活馆102', '/food/cake-bakery.jpg', '/food/cake-bakery.jpg', '08:00:00', '21:30:00', 'OPEN'),
  (2008, 1008, '轻食主义·能量沙拉碗', '标注热量与蛋白质，健身减脂优选低卡能量碗，免配送费', '天津大学体育馆北侧健康驿站', '/food/salad.jpg', '/food/salad.jpg', '08:30:00', '21:00:00', 'OPEN'),
  (2009, 1009, '津门老字号·煎饼嘎巴菜', '正宗天津绿豆面煎饼果子、老味嘎巴菜，现摊现送热乎到寝', '北洋园学二食堂南侧早餐铺', '/food/street-food.jpg', '/food/street-pancake.jpg', '06:00:00', '20:30:00', 'OPEN'),
  (2010, 1010, '首尔炸鸡与年糕火锅', '现炸酥脆无骨鸡腿肉裹甜辣/蜂蜜芥末酱，追剧宿舍聚餐首选', '同砚路青年食集一楼A06', '/food/fried-chicken.jpg', '/food/fried-chicken.jpg', '10:30:00', '23:30:00', 'OPEN'),
  (2011, 1011, '湘里人家·现炒下饭菜', '猛火现炒非预制，农家小炒肉配五常大米，满28减5赠米饭', '海河教育园慧学路餐饮中心1F', '/food/hunan-stirfry.jpg', '/food/hunan-stirfry.jpg', '10:00:00', '22:00:00', 'OPEN'),
  (2012, 1012, '意面工坊·薄底窑烤披萨', '48小时低温发酵手拍披萨，拉丝马苏里拉芝士，满50减10', '北洋园国际交流中心商业街C03', '/food/pizza-pasta.jpg', '/food/pizza-pasta.jpg', '10:30:00', '22:30:00', 'OPEN')
ON CONFLICT (id) DO UPDATE SET
  notice = EXCLUDED.notice,
  shop_address = EXCLUDED.shop_address,
  image_url = EXCLUDED.image_url,
  cover_image_url = EXCLUDED.cover_image_url,
  opening_time = EXCLUDED.opening_time,
  closing_time = EXCLUDED.closing_time,
  status = EXCLUDED.status;

-- 4. 绑定店铺与经营品类（确保每个品类下都有多家优质店铺）
INSERT INTO shop_business_categories (shop_id, business_category_id)
SELECT s.shop_id, bc.id
FROM (VALUES
  (2001, '快餐便当'), (2001, '小吃炸物'),
  (2002, '快餐便当'), (2002, '烧烤夜宵'),
  (2003, '奶茶饮品'), (2003, '甜品烘焙'),
  (2004, '汉堡披萨'), (2004, '小吃炸物'),
  (2005, '日韩料理'),
  (2006, '烧烤夜宵'), (2006, '小吃炸物'),
  (2007, '甜品烘焙'), (2007, '奶茶饮品'),
  (2008, '健康轻食'),
  (2009, '小吃炸物'), (2009, '快餐便当'),
  (2010, '日韩料理'), (2010, '小吃炸物'),
  (2011, '快餐便当'),
  (2012, '汉堡披萨'), (2012, '健康轻食')
) AS s(shop_id, cat_name)
JOIN business_categories bc ON bc.name = s.cat_name
ON CONFLICT DO NOTHING;

-- 5. 店内商品分类
INSERT INTO categories (id, shop_id, name, sort_order) VALUES
  -- 2001 北洋餐厅 (已有 3001 热销, 3002 主食)
  (3003, 2001, '招牌盖饭', 3),
  (3004, 2001, '饮品小吃', 4),
  -- 2002 川味江湖
  (3005, 2002, '招牌香锅', 1),
  (3006, 2002, '川味硬菜', 2),
  (3007, 2002, '解辣凉菜饮品', 3),
  -- 2003 茶颜手作
  (3008, 2003, '人气鲜奶茶', 1),
  (3009, 2003, '时令鲜果茶', 2),
  (3010, 2003, '芝士甜品杯', 3),
  -- 2004 麦香堡
  (3011, 2004, '招牌牛肉堡', 1),
  (3012, 2004, '酥脆炸鸡小食', 2),
  (3013, 2004, '超值单人套餐', 3),
  -- 2005 樱花亭
  (3014, 2005, '匠心豚骨拉面', 1),
  (3015, 2005, '手作寿司拼盘', 2),
  (3016, 2005, '日式丼饭小菜', 3),
  -- 2006 老味碳烤
  (3017, 2006, '招牌炭烤肉串', 1),
  (3018, 2006, '锡纸海鲜素菜', 2),
  (3019, 2006, '夜宵主食冰饮', 3),
  -- 2007 云朵法式烘焙
  (3020, 2007, '动物奶油蛋糕', 1),
  (3021, 2007, '现烤欧包可颂', 2),
  (3022, 2007, '精品手冲咖啡', 3),
  -- 2008 轻食主义
  (3023, 2008, '低卡能量沙拉', 1),
  (3024, 2008, '全麦能量卷饼', 2),
  (3025, 2008, '鲜榨果蔬饮', 3),
  -- 2009 津门老字号
  (3026, 2009, '现摊煎饼果子', 1),
  (3027, 2009, '津味经典早点', 2),
  (3028, 2009, '热饮豆浆粥', 3),
  -- 2010 首尔炸鸡社
  (3029, 2010, '招牌韩式炸鸡', 1),
  (3030, 2010, '芝士年糕拌饭', 2),
  (3031, 2010, '韩式气泡饮', 3),
  -- 2011 湘里人家
  (3032, 2011, '现炒下饭小碗', 1),
  (3033, 2011, '招牌盖码饭', 2),
  (3034, 2011, '老火例汤主食', 3),
  -- 2012 意面工坊
  (3035, 2012, '手工窑烤披萨', 1),
  (3036, 2012, '经典意式面', 2),
  (3037, 2012, '浓汤沙拉配餐', 3)
ON CONFLICT DO NOTHING;

-- 6. 完善北洋餐厅原有 3 道菜的图片、描述和库存
UPDATE products SET description = '石磨绿豆面现摊，配脆果篦儿与秘制甜面酱', price = 8.50, stock = 60, status = 'ON_SALE', image_url = '/food/street-pancake.jpg' WHERE id = 4001;
UPDATE products SET description = '外酥里嫩千层饼灌入土鸡蛋，加生菜火腿更香', price = 7.50, stock = 45, status = 'ON_SALE', image_url = '/food/egg-crepe.jpg' WHERE id = 4002;
UPDATE products SET description = '秘制牛骨清汤配大块卤牛肉与手工劲道拉面', price = 16.00, stock = 50, status = 'ON_SALE', image_url = '/food/beef-noodles.jpg' WHERE id = 4003;

-- 7. 新增 105 道真实感菜品（覆盖所有 12 家门店与分类）
INSERT INTO products (id, shop_id, category_id, name, description, price, stock, status, deleted, image_url) VALUES
  -- 2001 北洋餐厅 扩充
  (4004, 2001, 3001, '招牌双蛋火腿煎饼', '双鸡蛋+双汇火腿+薄脆，早餐顶饱首选', 11.50, 50, 'ON_SALE', FALSE, '/food/street-pancake.jpg'),
  (4005, 2001, 3001, '酱香烤冷面加肠', '东北酸甜酱汁现烤，配洋葱香菜与淀粉肠', 10.00, 40, 'ON_SALE', FALSE, '/food/street-food.jpg'),
  (4006, 2001, 3002, '红烧排骨刀削面', '软烂入味红烧排骨，现削宽面挂满浓汁', 18.00, 38, 'ON_SALE', FALSE, '/food/beef-noodles.jpg'),
  (4007, 2001, 3002, '西红柿鸡蛋打卤面', '酸甜浓稠手炒番茄卤，学生党经典味道', 12.00, 55, 'ON_SALE', FALSE, '/food/hero.jpg'),
  (4008, 2001, 3003, '黑椒鸡排盖浇饭', '外脆里嫩大块鸡排，配溏心蛋与时蔬', 17.50, 42, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4009, 2001, 3003, '鱼香肉丝盖浇饭', '酸甜微辣现炒木耳笋丝，超下饭', 15.50, 48, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4010, 2001, 3003, '宫保鸡丁盖饭', '香脆花生米配嫩滑鸡丁，经典校园口味', 15.00, 36, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4011, 2001, 3004, '现磨原味热豆浆', '每日现磨东北非转基因黄豆，微甜顺滑', 3.50, 90, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),
  (4012, 2001, 3004, '老式冰镇酸梅汤', '乌梅山楂甘草慢熬，清爽解腻', 5.00, 80, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),

  -- 2002 川味江湖·麻辣香锅
  (4013, 2002, 3005, '招牌肥牛鲜虾麻辣香锅', '精选谷饲肥牛+大虾+藕片+宽粉+午餐肉，送米饭', 36.80, 45, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4014, 2002, 3005, '双人霸王全荤香锅套餐', '肥牛+千层肚+鸡翅+虾滑+6种时蔬，赠2碗五常米饭', 68.00, 28, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4015, 2002, 3005, '藤椒清爽微麻香锅', '鲜青花椒爆香，麻而不燥配笋片木耳鸡柳', 32.00, 40, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4016, 2002, 3005, '素食减脂菌菇香锅', '杏鲍菇+金针菇+西兰花+豆腐皮+莲藕，轻油版', 24.50, 50, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4017, 2002, 3006, '川香沸腾水煮肉片', '现切嫩滑猪里脊铺满豆芽白菜，浇热油激香', 28.00, 35, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4018, 2002, 3006, '正宗成都毛血旺', '鸭血+毛肚+黄喉+午餐肉，麻辣鲜香超下饭', 34.00, 30, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4019, 2002, 3006, '干煸四季豆配米饭', '焦香微辣带芽菜肉末，下饭神器', 21.00, 40, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4020, 2002, 3007, '红糖糍粑（6条）', '外脆内糯撒黄豆粉，浇古法红糖浆解辣必备', 12.00, 60, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4021, 2002, 3007, '手搓冰粉（山楂葡萄干）', '四川老红糖配小丸子花生碎，吃香锅绝配', 9.50, 70, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),

  -- 2003 茶颜手作·鲜果茶馆
  (4022, 2003, 3008, '幽兰拿铁·招牌鲜奶茶', '锡兰红茶配鲜牛奶与动物奶油碧根果碎', 16.00, 80, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),
  (4023, 2003, 3008, '黑糖波波厚牛乳', '每日现熬冲绳黑糖珍珠，挂壁浓郁不甜腻', 15.00, 75, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),
  (4024, 2003, 3008, '茉莉雪芽轻乳茶', '七窨茉莉绿茶搭配0植脂末轻乳，清爽花香', 14.50, 90, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),
  (4025, 2003, 3008, '芋泥麻薯波波奶茶', '手捣荔浦香芋泥+软糯米麻薯，半杯都是料', 17.50, 55, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),
  (4026, 2003, 3009, '多肉芝士草莓果茶', '当季红颜草莓手捣配现萃绿研茶与咸芝士奶盖', 19.00, 65, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4027, 2003, 3009, '满杯杨枝甘露', '台农芒果+红西柚果粒+水晶波波+厚椰乳', 18.00, 60, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4028, 2003, 3009, '暴打香水柠檬茶（1L桶）', '广东香水柠檬现锤出香，鸭屎香单丛茶底', 13.50, 95, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4029, 2003, 3010, '抹茶红豆奶冻杯', '宇治抹茶冻+蜜红豆+香草奶油', 14.00, 40, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4030, 2003, 3010, '焦糖布丁双皮奶', '顺德风味水牛乳双皮奶，入口即化', 13.00, 45, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),

  -- 2004 麦香堡·美式手作汉堡
  (4031, 2004, 3011, '双层安格斯厚切芝士牛堡', '240g现煎谷饲牛肉饼+双层车打芝士+焦糖洋葱', 32.00, 45, 'ON_SALE', FALSE, '/food/burger.jpg'),
  (4032, 2004, 3011, '法式黑松露蘑菇牛肉堡', '炙烤口蘑配黑松露蛋黄酱，汁水丰盈', 35.00, 32, 'ON_SALE', FALSE, '/food/burger.jpg'),
  (4033, 2004, 3011, '热辣菠萝培根鸡腿堡', '炙烤金菠萝解腻配酥脆整块去骨鸡腿排', 24.50, 50, 'ON_SALE', FALSE, '/food/burger.jpg'),
  (4034, 2004, 3012, '黄金海盐脆薯条（大份）', '美式粗薯现炸撒海盐，配番茄酱与蜂蜜芥末酱', 12.00, 80, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4035, 2004, 3012, '秘制蒜香炸鸡翅（4只）', '外皮嘎吱脆，咬开爆汁超满足', 18.00, 55, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4036, 2004, 3012, '洋葱圈芝士棒双拼', '拉丝马苏里拉芝士棒3根+酥炸洋葱圈5个', 16.50, 40, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4037, 2004, 3013, '招牌牛堡单人满足套餐', '安格斯芝士牛堡+海盐薯条+冰镇可乐', 39.90, 40, 'ON_SALE', FALSE, '/food/burger.jpg'),
  (4038, 2004, 3013, '双人宿舍分享堡翅桶', '2个招牌堡+6只鸡翅+大薯+2杯饮品', 76.00, 22, 'ON_SALE', FALSE, '/food/burger.jpg'),

  -- 2005 樱花亭·豚骨拉面寿司
  (4039, 2005, 3014, '博多招牌炙烤叉烧豚骨拉面', '12小时乳白豚骨浓汤+厚切叉烧+流心溏心蛋+木耳', 32.00, 50, 'ON_SALE', FALSE, '/food/ramen-bowl.jpg'),
  (4040, 2005, 3014, '地狱赤辛辣味豚骨拉面', '秘制辣油与豚骨汤融合，鲜辣过瘾', 34.00, 40, 'ON_SALE', FALSE, '/food/ramen-bowl.jpg'),
  (4041, 2005, 3014, '黑蒜油浓厚叉烧拉面', '熊本风味焦香黑蒜油，汤浓面劲道', 35.00, 35, 'ON_SALE', FALSE, '/food/ramen-bowl.jpg'),
  (4042, 2005, 3015, '樱花限定12贯综合寿司盒', '厚切三文鱼+鳗鱼+炙烤蟹柳+牛油果加州卷', 46.00, 30, 'ON_SALE', FALSE, '/food/sushi.jpg'),
  (4043, 2005, 3015, '炙烤焦糖三文鱼握寿司（6贯）', '挪威鲜三文鱼微火炙烤，奶香浓郁入口即化', 38.00, 28, 'ON_SALE', FALSE, '/food/sushi.jpg'),
  (4044, 2005, 3015, '芒果鹅肝反转卷（8粒）', '绵密煎鹅肝配甜熟芒果与鱼籽', 32.00, 32, 'ON_SALE', FALSE, '/food/sushi.jpg'),
  (4045, 2005, 3016, '炭烧蒲烧鳗鱼丼饭', '整条烤鳗鱼配玉子烧与日式海苔丝，赠味增汤', 42.00, 26, 'ON_SALE', FALSE, '/food/sushi.jpg'),
  (4046, 2005, 3016, '唐扬日式炸鸡块（6块）', '现炸脆皮鸡腿肉，挤上新鲜柠檬汁配沙拉酱', 19.00, 45, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),

  -- 2006 老味碳烤·深夜烧烤局
  (4047, 2006, 3017, '呼伦贝尔鲜羊肉串（5串）', '肥瘦相间三瘦两肥，纯果木炭火撒新疆孜然', 25.00, 90, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4048, 2006, 3017, '秘制焦香烤五花肉（5串）', '烤至微焦冒油，蘸干料生菜卷着吃超绝', 19.00, 80, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4049, 2006, 3017, '蜜汁奥尔良烤鸡翅（2大串）', '外焦里嫩，微甜微辣深受女生喜爱', 18.00, 65, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4050, 2006, 3017, '炭烤掌中宝脆骨（4串）', '咯吱咯吱弹牙脆爽，夜宵下酒神器', 16.00, 70, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4051, 2006, 3018, '招牌蒜蓉烤整茄', '铺满金银蒜蓉与小米辣，软糯鲜香', 14.00, 55, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4052, 2006, 3018, '锡纸蒜蓉粉丝花甲', '新鲜沙白花甲无沙，吸满蒜香鲜汁的龙口粉丝', 24.00, 42, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4053, 2006, 3018, '炭烤黄金韭菜与金针菇', '刷秘制烧烤红油，香辣解腻必点素菜', 12.00, 75, 'ON_SALE', FALSE, '/food/bbq-skewers.jpg'),
  (4054, 2006, 3019, '秘制烤馍片配炼乳（4片）', '外脆内软刷满炼乳与孜然，碳水快乐', 9.00, 65, 'ON_SALE', FALSE, '/food/street-food.jpg'),
  (4055, 2006, 3019, '冰镇大窑嘉宾汽水（520ml）', '东北烧烤灵魂伴侣，橙味/荔枝味随机或备注', 6.00, 120, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),

  -- 2007 云朵法式烘焙坊
  (4056, 2007, 3020, '法式新鲜草莓千层切件', '18层手工煎饼皮夹铁塔动物奶油与大颗草莓', 28.00, 35, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4057, 2007, 3020, '半熟焦糖巴斯克芝士蛋糕', '新西兰奶油芝士烘焙，绵密流心芝士香', 26.00, 30, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4058, 2007, 3020, '宇治抹茶柚子慕斯', '微苦抹茶平衡清香蜂蜜柚子夹心，轻盈不腻', 25.00, 28, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4059, 2007, 3021, '法国发酵黄油原味可颂', '16层蜂窝酥脆起酥，满口黄油奶香', 13.00, 50, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4060, 2007, 3021, '海盐芝士碱水结（2只）', '德式经典扎实有嚼劲，内藏咸香奶酪条', 16.00, 42, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4061, 2007, 3021, '爆浆芋泥肉松麻薯欧包', '低糖软欧包裹满满海苔肉松与拉丝麻薯', 18.00, 38, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4062, 2007, 3022, '生椰冰拿铁（大杯）', '埃塞俄比亚中深烘意式浓缩+厚椰乳', 18.00, 80, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),
  (4063, 2007, 3022, '桂花燕麦澳白', '丝滑燕麦奶搭配金桂花蜜，秋冬治愈饮品', 20.00, 65, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),

  -- 2008 轻食主义·能量沙拉碗
  (4064, 2008, 3023, '炙烤牛油果鲜虾能量碗', '约410kcal｜大虾6只+半颗牛油果+藜麦饭+油醋汁', 31.00, 45, 'ON_SALE', FALSE, '/food/salad.jpg'),
  (4065, 2008, 3023, '低温慢煮黑椒鸡胸肉沙拉', '约340kcal｜嫩滑不柴鸡胸肉+水波蛋+贝贝南瓜', 24.00, 60, 'ON_SALE', FALSE, '/food/salad.jpg'),
  (4066, 2008, 3023, '烟熏三文鱼羽衣甘蓝碗', '约390kcal｜挪威熏三文鱼+鹰嘴豆+烘焙芝麻酱', 35.00, 32, 'ON_SALE', FALSE, '/food/salad.jpg'),
  (4067, 2008, 3024, '照烧鸡腿全麦杂粮卷', '高纤维全麦饼皮包裹去皮烤鸡腿与脆生菜', 21.00, 50, 'ON_SALE', FALSE, '/food/egg-crepe.jpg'),
  (4068, 2008, 3024, '金枪鱼牛油果全麦三明治', '厚切吐司+水浸金枪鱼+紫甘蓝+溏心蛋', 19.50, 48, 'ON_SALE', FALSE, '/food/salad.jpg'),
  (4069, 2008, 3025, '羽衣甘蓝青苹果鲜榨汁', '0添加蔗糖，每日现榨补充膳食纤维', 15.00, 55, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4070, 2008, 3025, '蓝莓奇亚籽无糖酸奶碗', '浓稠希腊酸奶配蓝莓燕麦脆', 18.00, 40, 'ON_SALE', FALSE, '/food/salad.jpg'),

  -- 2009 津门老字号·煎饼嘎巴菜
  (4071, 2009, 3026, '正宗老天津绿豆面煎饼果子', '纯绿豆面+柴鸡蛋+现炸果子或果篦儿，地道津味', 9.00, 80, 'ON_SALE', FALSE, '/food/street-pancake.jpg'),
  (4072, 2009, 3026, '豪华双蛋双果篦煎饼', '加倍酥脆加倍满足，配腐乳葱花香菜', 12.50, 60, 'ON_SALE', FALSE, '/food/street-pancake.jpg'),
  (4073, 2009, 3026, '香辣鸡柳杂粮鸡蛋灌饼', '酥脆外皮夹现炸鸡柳与甜面酱', 10.50, 55, 'ON_SALE', FALSE, '/food/egg-crepe.jpg'),
  (4074, 2009, 3027, '老味天津嘎巴菜（锅巴菜）', '绿豆煎饼切柳浇素卤、麻酱、腐乳与辣椒油', 8.00, 65, 'ON_SALE', FALSE, '/food/street-food.jpg'),
  (4075, 2009, 3027, '三鲜老豆腐脑配烧饼', '嫩滑豆腐脑配香菇木耳卤+芝麻油酥烧饼', 9.50, 70, 'ON_SALE', FALSE, '/food/street-food.jpg'),
  (4076, 2009, 3027, '现炸糖果子与油条双拼', '外焦里软无矾安心油条，早餐经典', 6.50, 90, 'ON_SALE', FALSE, '/food/street-food.jpg'),
  (4077, 2009, 3028, '红枣核桃现磨热豆浆', '暖胃香浓，早八人续命热饮', 4.50, 100, 'ON_SALE', FALSE, '/food/milk-tea.jpg'),
  (4078, 2009, 3028, '皮蛋瘦肉养生热粥', '慢火熬至米油浓稠，配榨菜丝', 8.50, 60, 'ON_SALE', FALSE, '/food/hero.jpg'),

  -- 2010 首尔炸鸡与年糕火锅
  (4079, 2010, 3029, '韩式甜辣无骨炸鸡（大份）', '450g现炸鸡腿肉裹正宗韩式辣椒甜酱，赠腌萝卜', 34.00, 50, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4080, 2010, 3029, '蜂蜜黄油芝士粉炸鸡', '咸甜芝士雪花裹满酥脆鸡块，女生最爱', 35.00, 48, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4081, 2010, 3029, '双拼炸鸡（甜辣+蒜香酱油）', '一次尝遍两大招牌口味，附赠年糕条', 38.00, 45, 'ON_SALE', FALSE, '/food/fried-chicken.jpg'),
  (4082, 2010, 3030, '拉丝芝士辣炒年糕鱼饼', '软糯芝士夹心年糕+釜山鱼饼+辛拉面', 26.00, 42, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4083, 2010, 3030, '韩式石锅烤牛肉拌饭', '秘制肥牛+七彩时蔬+温泉蛋+正宗韩式辣酱', 25.00, 50, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4084, 2010, 3030, '泡菜五花肉部队锅（单人份）', '芝士片+午餐肉+辛拉面+韩式辣白菜', 29.50, 38, 'ON_SALE', FALSE, '/food/ramen-bowl.jpg'),
  (4085, 2010, 3031, '青提莫吉托气泡饮', '清甜青提果肉配薄荷气泡水，解腻必备', 12.00, 75, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),
  (4086, 2010, 3031, '白桃养乐多冰沙', '绵密水蜜桃果香+两瓶益生菌', 13.00, 70, 'ON_SALE', FALSE, '/food/fruit-tea.jpg'),

  -- 2011 湘里人家·现炒下饭菜
  (4087, 2011, 3032, '费大厨同款辣椒炒肉', '土猪前腿肉配螺丝椒豆豉猛火爆炒，锅气十足', 26.00, 55, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4088, 2011, 3032, '湘味外婆菜炒鸡蛋', '脆爽湘西外婆菜混炒柴鸡蛋，连吃两碗饭', 19.00, 60, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4089, 2011, 3032, '小炒黄牛肉（现切嫩肉）', '芹菜小米辣大火快炒，鲜辣嫩滑不塞牙', 32.00, 40, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4090, 2011, 3032, '擂椒皮蛋茄子', '炭烤青椒与松花皮蛋手擂，地道长沙风味', 18.00, 45, 'ON_SALE', FALSE, '/food/spicy-hotpot.jpg'),
  (4091, 2011, 3033, '农家辣椒炒肉盖码饭', '热腾腾五常香米浇满现炒辣椒炒肉，赠青菜', 23.50, 70, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4092, 2011, 3033, '酸豆角肉末盖码饭', '酸辣开胃超级解馋，学生好评率99%', 18.50, 65, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4093, 2011, 3033, '金钱蛋肥肠双拼盖饭', '外焦里香荷包蛋+卤香爆炒肥肠，双倍满足', 27.00, 35, 'ON_SALE', FALSE, '/food/hunan-stirfry.jpg'),
  (4094, 2011, 3034, '莲藕排骨瓦罐煨汤', '文火慢炖4小时，汤鲜味美暖胃滋补', 14.00, 50, 'ON_SALE', FALSE, '/food/hero.jpg'),
  (4095, 2011, 3034, '东北五常现蒸米饭', '粒粒分明香甜软糯', 3.00, 200, 'ON_SALE', FALSE, '/food/hero.jpg'),

  -- 2012 意面工坊·薄底窑烤披萨
  (4096, 2012, 3035, '意式经典玛格丽特披萨（10寸）', '手作薄底+意大利番茄酱+水牛芝士+新鲜罗勒', 42.00, 35, 'ON_SALE', FALSE, '/food/pizza-pasta.jpg'),
  (4097, 2012, 3035, '德式萨拉米芝士狂欢披萨（10寸）', '双倍马苏里拉芝士+意式腊肠+圣女果，拉丝超长', 48.00, 32, 'ON_SALE', FALSE, '/food/pizza-pasta.jpg'),
  (4098, 2012, 3035, '苏丹王榴莲芝士披萨（10寸）', '厚铺真果肉榴莲泥，香甜浓郁芝士控必点', 56.00, 25, 'ON_SALE', FALSE, '/food/pizza-pasta.jpg'),
  (4099, 2012, 3036, '黑椒炙烤牛柳意大利面', '弹牙意面裹满现磨黑椒汁与大块嫩牛柳', 29.00, 45, 'ON_SALE', FALSE, '/food/hero.jpg'),
  (4100, 2012, 3036, '奶油培根温泉蛋意面', '帕玛森芝士奶油酱浓稠挂面，拌开流心蛋超香', 27.00, 48, 'ON_SALE', FALSE, '/food/hero.jpg'),
  (4101, 2012, 3036, '意式传统番茄肉酱面', '慢熬4小时牛肉番茄肉酱，酸甜经典', 24.00, 55, 'ON_SALE', FALSE, '/food/beef-noodles.jpg'),
  (4102, 2012, 3037, '法式奶油蘑菇浓汤配蒜香法棍', '新鲜口蘑现打熬制，配2片酥脆烤法棍', 18.00, 45, 'ON_SALE', FALSE, '/food/cake-bakery.jpg'),
  (4103, 2012, 3037, '凯撒烟熏鸡肉沙拉', '罗马生菜+帕玛森芝士片+烤面包丁', 22.00, 40, 'ON_SALE', FALSE, '/food/salad.jpg')
ON CONFLICT (id) DO UPDATE SET
  name = EXCLUDED.name,
  description = EXCLUDED.description,
  price = EXCLUDED.price,
  stock = EXCLUDED.stock,
  status = EXCLUDED.status,
  image_url = EXCLUDED.image_url;

-- 8. 为演示顾客 (user_id=1001) 补充几条多样化状态的演示订单（幂等按 order_no 判重），让订单页和推荐更鲜活
INSERT INTO orders (id, order_no, user_id, shop_id, total_amount, status, address, recipient_name, recipient_phone, delivery_address, payment_status, payment_deadline, paid_at, rider_id, created_at) VALUES
  (5001, 'DEMO202612130001', 1001, 2002, 46.30, 'COMPLETED', '天津大学北洋园校区诚园6斋302', '演示顾客', '13800138000', '天津大学北洋园校区诚园6斋302', 'PAID', CURRENT_TIMESTAMP - INTERVAL '2 days', CURRENT_TIMESTAMP - INTERVAL '2 days', NULL, CURRENT_TIMESTAMP - INTERVAL '2 days'),
  (5002, 'DEMO202612130002', 1001, 2003, 35.00, 'DELIVERING', '天津大学北洋园校区诚园6斋302', '演示顾客', '13800138000', '天津大学北洋园校区诚园6斋302', 'PAID', CURRENT_TIMESTAMP - INTERVAL '25 minutes', CURRENT_TIMESTAMP - INTERVAL '35 minutes', NULL, CURRENT_TIMESTAMP - INTERVAL '40 minutes'),
  (5003, 'DEMO202612130003', 1001, 2005, 70.00, 'COMPLETED', '天津大学北洋园校区图书馆北门', '演示顾客', '13800138000', '天津大学北洋园校区图书馆北门', 'PAID', CURRENT_TIMESTAMP - INTERVAL '1 day', CURRENT_TIMESTAMP - INTERVAL '1 day', NULL, CURRENT_TIMESTAMP - INTERVAL '1 day'),
  (5004, 'DEMO202612130004', 1001, 2011, 26.50, 'DELIVERED', '天津大学北洋园校区诚园6斋302', '演示顾客', '13800138000', '天津大学北洋园校区诚园6斋302', 'PAID', CURRENT_TIMESTAMP - INTERVAL '1 hour', CURRENT_TIMESTAMP - INTERVAL '1 hour', NULL, CURRENT_TIMESTAMP - INTERVAL '70 minutes')
ON CONFLICT DO NOTHING;

INSERT INTO order_items (id, order_id, product_id, product_name, unit_price, quantity, subtotal) VALUES
  (6001, 5001, 4013, '招牌肥牛鲜虾麻辣香锅', 36.80, 1, 36.80),
  (6002, 5001, 4021, '手搓冰粉（山楂葡萄干）', 9.50, 1, 9.50),
  (6003, 5002, 4022, '幽兰拿铁·招牌鲜奶茶', 16.00, 1, 16.00),
  (6004, 5002, 4026, '多肉芝士草莓果茶', 19.00, 1, 19.00),
  (6005, 5003, 4039, '博多招牌炙烤叉烧豚骨拉面', 32.00, 1, 32.00),
  (6006, 5003, 4043, '炙烤焦糖三文鱼握寿司（6贯）', 38.00, 1, 38.00),
  (6007, 5004, 4091, '农家辣椒炒肉盖码饭', 23.50, 1, 23.50),
  (6008, 5004, 4095, '东北五常现蒸米饭', 3.00, 1, 3.00)
ON CONFLICT DO NOTHING;

-- 9. 同步自增序列，避免后续注册或下单主键冲突
SELECT setval(pg_get_serial_sequence('users', 'id'), GREATEST((SELECT COALESCE(MAX(id), 1) FROM users), 1), true);
SELECT setval(pg_get_serial_sequence('merchants', 'id'), GREATEST((SELECT COALESCE(MAX(id), 1) FROM merchants), 1), true);
SELECT setval(pg_get_serial_sequence('shops', 'id'), GREATEST((SELECT COALESCE(MAX(id), 1) FROM shops), 1), true);
SELECT setval(pg_get_serial_sequence('business_categories', 'id'), GREATEST((SELECT COALESCE(MAX(id), 1) FROM business_categories), 1), true);
SELECT setval(pg_get_serial_sequence('categories', 'id'), GREATEST((SELECT COALESCE(MAX(id), 1) FROM categories), 1), true);
SELECT setval(pg_get_serial_sequence('products', 'id'), GREATEST((SELECT COALESCE(MAX(id), 1) FROM products), 1), true);
SELECT setval(pg_get_serial_sequence('orders', 'id'), GREATEST((SELECT COALESCE(MAX(id), 1) FROM orders), 1), true);
SELECT setval(pg_get_serial_sequence('order_items', 'id'), GREATEST((SELECT COALESCE(MAX(id), 1) FROM order_items), 1), true);

