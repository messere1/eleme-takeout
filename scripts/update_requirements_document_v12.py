"""更新《轻量级外卖服务平台-需求文档.docx》至 V1.2（docs/requirements 目录）。

在 V1.1 的原格式基础上，按后端积分模块最新实现补充/修订：
- 商家商品积分价配置（含售价联动）、兑换配送费、兑换订单与结算、规则审计；
- 订单积分抵扣（报价 5 分钟、事务内复核、扣减顺序）；
- 退款积分调整（返还/撤销/扣回/补差，替换“待冲抵”口径）；
- 同步更新范围、术语、数据、FR-P/FR-S、业务流程、接口清单、错误码、界面、NFR、追踪矩阵与附录。

用法：python scripts/update_requirements_document_v12.py
输出：原地保存 docs/requirements/轻量级外卖服务平台-需求文档.docx
"""
from copy import deepcopy
from pathlib import Path

from docx import Document
from docx.oxml.ns import qn
from docx.text.paragraph import Paragraph

ROOT = Path(__file__).resolve().parents[1]
DOC_PATH = ROOT / "docs" / "requirements" / "轻量级外卖服务平台-需求文档.docx"

VERSION = "1.2"
DATE = "2026-12-22"

doc = Document(DOC_PATH)
TABLES = list(doc.tables)


# ---------------------------------------------------------------- helpers
def find_para(text, style=None):
    for para in doc.paragraphs:
        if para.text.strip() != text:
            continue
        if style and para.style.name != style:
            continue
        return para
    raise LookupError(f"找不到段落：{text}")


def find_para_prefix(prefix, style=None):
    for para in doc.paragraphs:
        if not para.text.strip().startswith(prefix):
            continue
        if style and para.style.name != style:
            continue
        return para
    raise LookupError(f"找不到段落（前缀）：{prefix}")


def set_para_text(para, text):
    runs = para.runs
    if not runs:
        para.add_run(text)
        return para
    runs[0].text = text
    for run in runs[1:]:
        run._r.getparent().remove(run._r)
    return para


def strip_ids(element):
    for attr in list(element.attrib):
        if attr.endswith("}paraId") or attr.endswith("}textId"):
            del element.attrib[attr]
    for tag in ("bookmarkStart", "bookmarkEnd", "commentRangeStart", "commentRangeEnd"):
        for node in element.findall(qn("w:" + tag)):
            element.remove(node)


def set_cell_text(cell, text):
    first = cell.paragraphs[0]
    if first.runs:
        first.runs[0].text = text
        for run in first.runs[1:]:
            run._r.getparent().remove(run._r)
    else:
        first.add_run(text)
    for extra in cell.paragraphs[1:]:
        extra._p.getparent().remove(extra._p)


def row_by_first_cell(table, label):
    for row in table.rows:
        if row.cells[0].text.strip() == label:
            return row
    raise LookupError(f"表格中找不到行：{label}")


def row_by_cell(table, index, label):
    for row in table.rows:
        if row.cells[index].text.strip() == label:
            return row
    raise LookupError(f"表格中找不到行：{label}")


def set_row(table, label, values):
    row = row_by_first_cell(table, label)
    for cell, value in zip(row.cells, values):
        set_cell_text(cell, value)
    return row


def append_rows(table, rows):
    template = table.rows[-1]._tr
    for values in rows:
        tr = deepcopy(template)
        strip_ids(tr)
        table._tbl.append(tr)
        row = table.rows[-1]
        for cell, value in zip(row.cells, values):
            set_cell_text(cell, value)


def insert_row_after(table, anchor_row, values):
    tr = deepcopy(anchor_row._tr)
    strip_ids(tr)
    anchor_row._tr.addnext(tr)
    row = None
    for candidate in table.rows:
        if candidate._tr is tr:
            row = candidate
            break
    for cell, value in zip(row.cells, values):
        set_cell_text(cell, value)
    return row


def clone_para_before(anchor, template, text):
    new_p = deepcopy(template._p)
    strip_ids(new_p)
    anchor._p.addprevious(new_p)
    return set_para_text(Paragraph(new_p, anchor._parent), text)


def clone_para_after(anchor, template, text):
    new_p = deepcopy(template._p)
    strip_ids(new_p)
    anchor._p.addnext(new_p)
    return set_para_text(Paragraph(new_p, anchor._parent), text)


# ---------------------------------------------------------------- 1. 封面与修订历史
set_para_text(find_para("Version: [1.1]"), f"Version: [{VERSION}]")
set_para_text(
    find_para("文档基线：SRS V1.1；对应接口契约：V2.0（含前端扩展接口）"),
    "文档基线：SRS V1.1；对应接口契约：V2.0（含积分商城增补、评价增补与前端扩展接口）",
)
set_para_text(find_para("2026-12-15"), DATE)

append_rows(TABLES[0], [[
    f"V{VERSION}",
    DATE,
    "项目组",
    "按后端积分模块最新实现更新积分抵扣、积分商城与退款调整：补充商家商品积分价配置（含售价联动）、"
    "兑换配送费、兑换订单、商家/平台结算与规则审计；将“待冲抵”修订为按原批次优惠返还/撤销/补差，"
    "移除已下线的管理员商城商品接口，并同步范围、术语、接口、界面与追踪矩阵。",
]])

# ---------------------------------------------------------------- 2. 1.1 编写目的补充
purpose = find_para_prefix("本版覆盖任务书要求的新增与变更内容")
set_para_text(
    purpose,
    purpose.text.strip()
    + f"V{VERSION} 依据后端积分模块最新实现，补充商家商品积分价配置（含售价同步）、兑换配送费、兑换订单与结算、规则审计，"
    "并修订订单积分抵扣与退款积分调整（返还/撤销/补差）的需求口径。",
)

# ---------------------------------------------------------------- 3. 1.2 范围
scope = TABLES[1]
include_row = row_by_first_cell(scope, "纳入")
text = include_row.cells[1].text
text = text.replace(
    "积分账户、积分批次、获取规则、订单抵扣、积分商城与明细查询；",
    "积分账户、积分批次、获取规则、订单抵扣、积分商城与明细查询；商家商品积分价配置、兑换配送费、兑换订单查询、商家/平台结算与规则审计；",
)
set_cell_text(include_row.cells[1], text)

# ---------------------------------------------------------------- 4. 1.3 术语
terms = TABLES[2]
set_row(terms, "待冲抵积分", [
    "待冲抵积分",
    "历史口径字段 pendingOffsetPoints，仅兼容保留；当前模型不再新增待冲抵，退款改为按原批次优惠直接返还、撤销或补差。",
])
append_rows(terms, [
    ["积分商城商品 MallItem", "商家在自有商品上开启积分兑换形成的商城条目，含积分价、库存、版本、售价与兑换配送费。"],
    ["兑换订单 Redemption", "积分商城兑换生成的配送订单，订单号以 PX 开头；status 跟随订单，refundStatus 表示 NONE / PARTIALLY_REFUNDED / REFUNDED。"],
    ["兑换配送费 deliveryFeeCents", "商家按店铺配置的兑换订单配送费，按单收取一次、多件不累加，仅用钱包本金支付。"],
    ["平台净出资 platformNet", "兑换订单消耗积分减去冲回积分后的平台出资（100 积分 = 1 元），包含尚未解冻部分。"],
])

# ---------------------------------------------------------------- 5. 2.2 涉众职责
roles = TABLES[4]
set_row(roles, "商家 MERCHANT", [
    "商家 MERCHANT",
    "货款及时解冻、退款可控、账目可对。",
    "接单与配送、审批退款、回复顾客评价、与顾客/骑手会话、维护门店与商品信息、配置商品积分价与兑换配送费、查看兑换订单与结算、处理订单、查询钱包余额与交易流水。",
])
set_row(roles, "管理员 ADMIN", [
    "管理员 ADMIN",
    "规则可配、风险可控、操作可审计。",
    "维护钱包规则、授信与钱包状态，维护积分规则（含规则审计）与全平台积分结算查询，维护告警规则，查询监控与告警事件。",
])

# ---------------------------------------------------------------- 6. 3.4 积分数据
points_data = TABLES[11]
set_row(points_data, "积分概览", [
    "积分概览",
    "availablePoints、pendingOffsetPoints、expiringPoints、nextExpiryAt",
    "“即将到期”指未来 30 天内到期；从未获得积分时数量为 0、nextExpiryAt 为 null；pendingOffsetPoints 仅兼容保留，不再新增待冲抵额。",
])
set_row(points_data, "MallItem", [
    "MallItem（积分商城商品）",
    "itemId、name、pointsPrice、stock、enabled、version、price、deliveryFeeCents",
    "由商家在自有商品上开启积分兑换形成；名称 1–80 字符，积分单价为正整数且折算金额不超过售价，库存非负；version 为商品积分配置版本，deliveryFeeCents 为店铺兑换配送费。",
])
set_row(points_data, "Redemption", [
    "Redemption（兑换订单）",
    "id、orderId、itemId、itemName、quantity、unitPoints、usedPoints、settlementAmount、deliveryFeeCents、status、refundStatus、createdAt",
    "订单号以 PX 开头，status 跟随订单，refundStatus 取 NONE、PARTIALLY_REFUNDED 或 REFUNDED；settlementAmount 只表示商品结算额，订单总额含配送费。",
])
append_rows(points_data, [
    ["兑换结算汇总", "orderCount、usedPoints、reversedPoints、platformNet、deliveryNet、frozen", "商家与管理员读取的累计结算：平台按 100 积分=1 元出资，净额包含尚未解冻部分。"],
    ["规则审计 admin_rule_audit", "admin_id、action、rule_type、rule_id、before_json、after_json、created_at", "管理员规则变更前后快照，与规则写入同事务提交，仅追加、不修改删除。"],
])

p_e = find_para_prefix("· EARN 规则的 config")
set_para_text(
    p_e,
    "· EARN 规则的 config 含 fixedPoints、pointsPerYuan、validDays；前两项非负且至少一项大于 0，validDays 取 1–3650 天；"
    "默认订单完成按实付每满 1 元奖励 1 分、评论发布奖励 5 分，有效期 365 天。",
)
p_r = find_para_prefix("· REDEEM 规则的 config")
set_para_text(
    p_r,
    "· REDEEM 规则的 config 含 pointsPerYuan、maxDiscountBps；转换比率为正整数，抵扣上限为 0–9999 基点；"
    "默认 100 积分抵 1 元，最高抵扣订单金额的 20%。",
)

last_bullet = find_para_prefix("· 积分到期即不可用")
anchor = last_bullet
for text in [
    "· 兑换订单使用商品积分价扣减积分，库存与积分同事务变更；订单号以 PX 开头，兑换订单完成及评价均不发放积分。",
    "· 兑换配送费按店铺配置、按订单收取一次，多件不累加，仅从钱包本金支付；商家与管理员可读取累计结算（兑换单数、消耗/冲回积分、平台净出资、配送费净额与仍冻结金额）。",
    "· 积分规则创建与启停写入 admin_rule_audit 审计并保留历史版本；规则版本号与优先级决定实际生效规则。",
]:
    anchor = clone_para_after(anchor, last_bullet, text)

# ---------------------------------------------------------------- 7. 4.3 FR-S07 与 5.5 退款积分
set_row(TABLES[19], "FR-S07", [
    "FR-S07",
    "退款积分回退",
    "按累计批准原额与实付金额的比例调整积分：返还订单抵扣积分并保留原批次到期日（审批时已过期的不恢复）；"
    "撤销订单奖励，已消费部分按支付时批次实际优惠从本次退款中扣回，自然过期未消费部分不扣钱；"
    "返回 pointsReturned、pointsRevoked、rewardRecoveredAmount、walletRefundedAmount 与 recoveryCredit，关联补差另行入账；"
    "退款单号全局唯一，同号同参幂等、同号异参 409。",
    "P1",
])
set_para_text(
    find_para_prefix("5) 按累计已退比例退回积分"),
    "5) 按累计批准退款比例调整积分：返还订单抵扣积分并保留原批次到期日（审批时已过期的不恢复），撤销订单奖励并扣回已消费奖励对应的优惠，"
    "自然过期未消费的部分不扣钱；关联补差另行入账，结果随退款结算返回。",
)

# ---------------------------------------------------------------- 8. 4.4 积分管理 FR-P 表
fp = TABLES[20]
set_row(fp, "FR-P01", [
    "FR-P01",
    "积分概览",
    "GET /points/me 返回 availablePoints、pendingOffsetPoints、expiringPoints、nextExpiryAt；从未获得积分时返回 200 且各数量为 0、nextExpiryAt 为 null；"
    "“即将到期”指未来 30 天内到期；pendingOffsetPoints 仅兼容保留，不再新增待冲抵额。",
    "P0",
])
set_row(fp, "FR-P04", [
    "FR-P04",
    "积分获取规则",
    "kind=EARN 支持 ORDER_COMPLETED、REVIEW_PUBLISHED、CAMPAIGN_COMPLETED；config 含 fixedPoints、pointsPerYuan、validDays（1–3650），前两项非负且至少一项大于 0。"
    "订单按实付每满 1 元奖励 1 分（向下取整，另有固定积分时相加），评论与活动按固定积分发放；评论默认 5 分、有效期 365 天，与订单奖励独立。",
    "P0",
])
set_row(fp, "FR-P05", [
    "FR-P05",
    "规则匹配与事件",
    "规则按业务发生时间匹配，同一渠道有效期可重叠，priority 大者优先，同优先级取较新版本；业务事件含 eventId、eventType、businessId、userId、occurredAt、eligiblePaidAmount，"
    "以事件 ID 与业务来源去重，事件入库与订单提交同事务；消费失败按 5、10、20、40 秒退避重试，第 5 次失败标记 FAILED 并保留业务编号待人工核查；"
    "重复投递不二次到账；无适用规则时正常结束且不发放。",
    "P0",
])
set_row(fp, "FR-P06", [
    "FR-P06",
    "订单积分抵扣",
    "POST /orders/{orderId}/checkout-quotes 接受非负整数 pointsToUse，按 kind=REDEEM、channel=ORDER_CHECKOUT 规则计算抵扣，"
    "返回 quoteId、pointsDiscount、payableAmount、bonusLimit、expiresAt；抵扣按分向下取整且至少保留 0.01 元应付；"
    "超过上限或换算为 0 返回 400，积分不足返回 409 INSUFFICIENT_POINTS，无有效规则返回 503；报价只计算、不锁积分，至多 5 分钟且不晚于支付截止；"
    "支付接口在事务内按报价快照复核并扣减积分，扣减按 expiresAt 升序、同到期按 ID 升序。",
    "P0",
])
set_row(fp, "FR-P07", [
    "FR-P07",
    "积分商城",
    "GET /points/mall/items 与 POST /points/mall/redemptions；商城商品由商家在自有商品上开启积分兑换（pointsPrice 为正整数且折算金额不超过售价），"
    "仅展示营业店铺、在售、库存大于 0 且已开启兑换的商品；兑换请求须携带 itemId、quantity、pointsPrice、deliveryFeeCents、收货人、手机号、地址与幂等键；"
    "扣库存与扣积分同事务，成功后生成订单号以 PX 开头的兑换订单并进入原订单履约流程；库存不足、改价、配送费变化、下架或积分不足均整体回滚，不生成兑换记录；"
    "兑换订单完成与评价不奖励积分。",
    "P1",
])
set_row(fp, "FR-P08", [
    "FR-P08",
    "规则与商品管理",
    "GET/POST /admin/point-rules 与 PATCH /admin/point-rules/{ruleId}：启停即时生效并保留历史版本，expectedVersion 不符返回 409 VERSION_CONFLICT，创建需 Idempotency-Key。"
    "商家通过 PATCH /merchant/points/products/{id} 设置积分价、开启/关闭兑换；已开启兑换的商品改售价须同步调整积分价"
    "（newPriceCents + proportional 自动按比例，或显式 pointsPrice），未同步返回 409 MALL_PRICE_REQUIRED；管理员不再提供商城商品维护接口。",
    "P1",
])
set_row(fp, "FR-P09", [
    "FR-P09",
    "过期与撤销",
    "积分到期即不可用，定时任务补登记 EXPIRE 流水；退款审批按累计批准原额与实付比例调整积分：返还订单抵扣积分并保留原批次到期日（已过期不恢复）、"
    "撤销订单奖励（已消费部分按支付时批次优惠扣回，自然过期未消费不扣钱），并返回 pointsReturned、pointsRevoked、rewardRecoveredAmount、walletRefundedAmount、recoveryCredit；"
    "退款单号幂等，同号同参返回首次结果、同号异参 409；历史缺少优惠快照或扣回超过本次退款时回滚并交人工核查。",
    "P1",
])
append_rows(fp, [
    ["FR-P11", "兑换订单与查询",
     "顾客通过 GET /points/mall/redemptions、/redemptions/{orderId} 与 /points/mall/items/{id} 查看本人兑换记录与商品详情；"
     "商家通过 GET /merchant/points/orders 分页查看本店兑换订单，通过 /merchant/points/products 与 /{id} 读取本店商品的积分价、库存、版本、售价与兑换配送费；"
     "兑换记录含 status 与 refundStatus；仅本人或本店可见，越权返回 403。", "P1"],
    ["FR-P12", "兑换配送费与结算",
     "商家通过 GET/PATCH /merchant/points/delivery 读取/设置店铺兑换配送费（非负整数分，默认 0，按订单收取一次，多件不累加；未传视为确认 0，与当前费率不符返回 409）；"
     "兑换订单由平台按 100 积分=1 元出资，配送费仅用钱包本金支付，顾客确认收货后解冻商家结算款；"
     "商家与管理员分别通过 GET /merchant/points/settlements 与 /admin/points/settlements 读取累计 orderCount、usedPoints、reversedPoints、platformNet、deliveryNet、frozen；"
     "对账异常仅告警、不自动改账。", "P1"],
    ["FR-P13", "积分规则审计",
     "管理员创建、启停积分规则时在同一事务写入 admin_rule_audit（admin_id、action、rule_type=POINT、rule_id、before_json、after_json、created_at）；"
     "审计失败时规则变更回滚；创建请求的幂等重放、校验失败与版本冲突不新增成功记录；审计仅追加，不提供修改或删除接口。", "P1"],
])

# 表后注记（插在 4.5 标题之前）
fm_heading = find_para("4.5 API 监控与告警（FR-M）", "Heading 2")
fp_intro = find_para_prefix("积分规则集中由积分模块维护")
clone_para_before(
    fm_heading, fp_intro,
    "注：FR-P10“积分商城红包兑换”以及 CP、RV、CH 等编号属于前端扩展能力（当前由前端接口封装与本地 mock 承担）；"
    "后端积分模块实现 FR-P01～P09 与 FR-P11～P13 所述接口，字段与边界以《接口契约 V2.0》及积分商城联调说明为准。",
)

# ---------------------------------------------------------------- 9. 5.7 积分获取流程
set_para_text(
    find_para_prefix("5) 消费失败进入重试队列"),
    "5) 消费失败按 5、10、20、40 秒退避重试，第 5 次失败标记 FAILED 并保留业务编号；重复投递不二次到账；"
    "若退款事件先于发放事件到达，按已核准退款后的应发净额结算。",
)
step5 = find_para_prefix("5) 消费失败按 5、10、20、40 秒退避重试")
clone_para_after(
    step5, step5,
    "6) 评论发布经 REVIEW_PUBLISHED 规则单独发放（默认 5 分、365 天），与订单奖励独立；订单退款调整不撤销评论积分；兑换订单完成及评价不奖励积分。",
)
append_rows(TABLES[35], [
    ["发放事件重试耗尽", "事件状态与尝试次数", "标记 FAILED 并保留业务编号，供人工核查，不写入部分积分。"],
    ["兑换订单完成或评价", "订单类型（PX 兑换单）", "不发放积分，正常结束。"],
])

# ---------------------------------------------------------------- 10. 5.8 积分抵扣与商城兑换流程
for old, new in [
    (
        "1) 结算时顾客输入使用积分数量",
        "1) 结算时顾客输入使用积分并调用 POST /orders/{orderId}/checkout-quotes，服务端按 REDEEM/ORDER_CHECKOUT 规则报价，"
        "返回 quoteId、pointsDiscount、payableAmount、bonusLimit 与 expiresAt；报价只计算、不锁积分，至多 5 分钟且不晚于支付截止。",
    ),
    (
        "2) 抵扣金额按分向下取整，且至少保留 0.01 元应付",
        "2) 抵扣金额按分向下取整且至少保留 0.01 元应付；超过抵扣上限或换算为 0 返回 400，积分不足返回 409 INSUFFICIENT_POINTS，无有效规则返回 503。",
    ),
    (
        "3) 支付事务内按最早到期批次扣减积分",
        "3) 顾客确认支付调用 POST /orders/{orderId}/payments（携带 quoteId、method=WALLET）：事务内复核报价未过期与积分、资金充足，"
        "按最早到期批次扣减积分并写入 SPEND 流水，与顾客扣款、商家冻结入账、支付记录及 paymentStatus=PAID 同事务提交，订单状态保持 CREATED。",
    ),
    (
        "4) 商城兑换时校验商品状态与库存",
        "4) 商家在商品管理中开启商品积分兑换（设置 pointsPrice；修改售价时需同步调整积分价，可按比例自动调整或手动填写），并配置店铺兑换配送费。",
    ),
    (
        "5) 任一步失败均整体回滚",
        "5) 顾客从 GET /points/mall/items 选择商品与数量，调用 POST /points/mall/redemptions（幂等键），提交 itemId、quantity、pointsPrice、deliveryFeeCents 与收货信息。",
    ),
]:
    set_para_text(find_para_prefix(old), new)

anchor = find_para_prefix("5) 顾客从 GET /points/mall/items")
for text in [
    "6) 服务端校验商品归属、店铺营业、库存、积分价、配送费与积分余额，同事务扣库存、扣积分并生成兑换订单（订单号以 PX 开头，status 跟随订单、refundStatus 表示退款进度），"
    "成功后无需再次支付，进入原订单配送流程。",
    "7) 兑换订单完成及评价不奖励积分；退款按累计退款金额比例冲回积分并退还配送费本金；平台按 100 积分=1 元出资，商家结算款在确认收货后解冻。",
    "8) 商家与管理员分别通过 GET /merchant/points/settlements 与 GET /admin/points/settlements 查看累计结算（兑换单数、消耗/冲回积分、平台净出资、配送费净额、仍冻结金额）；"
    "对账异常仅记录告警，不自动改账。",
]:
    anchor = clone_para_after(anchor, anchor, text)

append_rows(TABLES[36], [
    ["商品改价或配送费变化", "提交快照与当前值比对", "409，提示刷新后重新确认，不扣库存、不扣积分。"],
    ["兑换商品下架或售罄", "商品状态与库存校验", "404/409，整笔回滚，不生成兑换记录。"],
    ["兑换配送费本金不足", "钱包可用本金校验", "409 INSUFFICIENT_FUNDS，库存、积分、订单与扣款全部回滚。"],
    ["改售价未同步积分价", "商品配置校验", "409 MALL_PRICE_REQUIRED，原售价保留，页面引导同步调整积分价。"],
])

# ---------------------------------------------------------------- 11. 7.1 接口清单
api = TABLES[44]
set_row(api, "P-10", ["P-10", "GET", "/api/v2/points/mall/items/{itemId}", "顾客", "—", "积分商城商品详情。"])
row_p11 = set_row(api, "P-11", ["P-11", "GET", "/api/v2/points/mall/redemptions/{orderId}", "顾客", "—", "我的兑换记录详情。"])
anchor_row = row_p11
for values in [
    ["P-12", "GET", "/api/v2/merchant/points/products", "商家", "—", "本店商品积分兑换配置列表。"],
    ["P-13", "GET", "/api/v2/merchant/points/products/{id}", "商家", "—", "本店商品积分兑换配置。"],
    ["P-14", "PATCH", "/api/v2/merchant/points/products/{id}", "商家", "—", "设置积分价、开启兑换或同步改价（newPriceCents、proportional）；版本不符 409。"],
    ["P-15", "GET", "/api/v2/merchant/points/delivery", "商家", "—", "读取店铺兑换配送费。"],
    ["P-16", "PATCH", "/api/v2/merchant/points/delivery", "商家", "—", "设置店铺兑换配送费（非负整数分）。"],
    ["P-17", "GET", "/api/v2/merchant/points/orders", "商家", "—", "本店兑换订单列表。"],
    ["P-18", "GET", "/api/v2/merchant/points/settlements", "商家", "—", "本店积分商城累计结算。"],
    ["P-19", "GET", "/api/v2/admin/points/settlements", "管理员", "—", "全平台积分商城累计结算。"],
]:
    anchor_row = insert_row_after(api, anchor_row, values)

# ---------------------------------------------------------------- 12. 7.3 错误码
errors = TABLES[46]
anchor_err = row_by_cell(errors, 1, "VERSION_CONFLICT")
insert_row_after(errors, anchor_err, [
    "409", "MALL_PRICE_REQUIRED", "已开启积分兑换的商品修改售价需同步积分价", "商家改售价但未同步调整积分价。",
])

# ---------------------------------------------------------------- 13. 7.5 界面需求
ui = TABLES[48]
set_row(ui, "积分中心", [
    "积分中心",
    "展示可用、即将到期与最近到期时间；提供明细、批次、积分商城与兑换记录；兑换需填写收货人、手机号与地址；下单结算时可按规则使用积分抵扣。",
])
anchor_ui = row_by_first_cell(ui, "积分中心")
for values in [
    ["商家积分商城管理", "在商品管理中设置商品积分价与兑换开关；修改售价时按提示同步调整积分价；配置店铺兑换配送费；查看本店兑换订单与累计结算。"],
    ["管理员积分规则与结算", "维护 EARN/REDEEM 规则并启停（带版本号）；查看全平台积分商城累计结算。"],
]:
    anchor_ui = insert_row_after(ui, anchor_ui, values)

# ---------------------------------------------------------------- 14. 8 非功能需求
append_rows(TABLES[49], [[
    "NFR-13", "积分一致性",
    "兑换订单的库存扣减、积分扣减、配送费钱包支付与订单创建同事务；退款积分调整与资金退款同事务且按退款单号幂等；积分余额可由批次与流水相互推导。",
    "并发兑换、库存不足、退款重放用例核对余额、库存与流水条数。",
]])

# ---------------------------------------------------------------- 15. 9.2 追踪矩阵
trace = TABLES[50]
for row in trace.rows:
    label = row.cells[0].text.strip()
    if label == "FR-P07~P08":
        set_cell_text(row.cells[1], "商家开启积分商品、兑换与库存同事务、规则版本化。")
        set_cell_text(row.cells[2], "points/mall、merchant/points/products、admin/point-rules；§5.8 兑换流程。")
    elif label == "FR-P09":
        set_cell_text(row.cells[1], "过期登记、返还/撤销/补差与退款幂等。")
        set_cell_text(row.cells[2], "§5.5 与 §5.4 积分退款调整规则。")
append_rows(trace, [
    ["FR-P11", "兑换订单与商品详情可查，仅本人或本店可见。", "GET /points/mall/items/{id}、/points/mall/redemptions/{id}、/merchant/points/orders、/merchant/points/products。"],
    ["FR-P12", "兑换配送费可配置、结算数据可对账。", "GET/PATCH /merchant/points/delivery；/merchant/points/settlements、/admin/points/settlements。"],
    ["FR-P13", "规则变更与审计同事务提交。", "admin_rule_audit；§5.4 规则审计。"],
])

# ---------------------------------------------------------------- 16. 附录 A 功能矩阵
matrix = TABLES[51]
set_row(matrix, "积分规则与商城", ["积分规则与商城", "—", "✔", "—", "✔"])

doc.save(DOC_PATH)
print(f"已更新：{DOC_PATH} (V{VERSION})")
