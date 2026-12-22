"""更新《轻量级外卖服务平台-需求文档.docx》至 V1.3（docs/requirements 目录）。

在 V1.2 基础上补充"配送地图（示意地图）"需求（前端三端页面 + 后端地图数据接口）：
- 3.10 配送地图数据、4.13 配送地图（FR-MAP01~05）、5.14 配送地图流程；
- 同步更新范围、术语、接口清单（MAP-01）、界面需求、NFR、追踪矩阵与附录 A。

用法：python scripts/update_requirements_document_v13.py
输出：原地保存 docs/requirements/轻量级外卖服务平台-需求文档.docx
"""
from copy import deepcopy
from pathlib import Path

from docx import Document
from docx.oxml.ns import qn
from docx.text.paragraph import Paragraph
from docx.table import Table

ROOT = Path(__file__).resolve().parents[1]
DOC_PATH = ROOT / "docs" / "requirements" / "轻量级外卖服务平台-需求文档.docx"

VERSION = "1.3"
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


def clone_table_before(anchor, template_table, rows):
    tbl = deepcopy(template_table._tbl)
    for tr in tbl.findall(qn("w:tr")):
        tbl.remove(tr)
    header = deepcopy(template_table.rows[0]._tr)
    body = deepcopy(template_table.rows[1]._tr)
    strip_ids(header)
    tbl.append(header)
    for _ in rows:
        tr = deepcopy(body)
        strip_ids(tr)
        tbl.append(tr)
    anchor._p.addprevious(tbl)
    table = Table(tbl, anchor._parent)
    for row, values in zip(table.rows[1:], rows):
        for cell, value in zip(row.cells, values):
            set_cell_text(cell, value)
    return table


# ---------------------------------------------------------------- 1. 封面与修订历史
set_para_text(find_para("Version: [1.2]"), f"Version: [{VERSION}]")
append_rows(TABLES[0], [[
    f"V{VERSION}",
    DATE,
    "项目组",
    "补充配送地图（示意地图）需求：顾客/商家/骑手三端地图页面与后端订单地图数据接口 "
    "GET /api/v2/orders/{orderId}/map（门店、收货点、路线、骑手位置、预计时间），并同步范围、术语、"
    "数据要求、业务流程、接口清单、界面需求、非功能需求与追踪矩阵。",
]])

# ---------------------------------------------------------------- 2. 1.2 范围
scope = TABLES[1]
include_row = row_by_first_cell(scope, "纳入")
include_text = include_row.cells[1].text
include_text = include_text.replace(
    "；API TPS 统计",
    "；配送地图（顾客/商家/骑手三端页面）与订单地图数据接口（示意坐标、路线、骑手位置、预计送达时间）；API TPS 统计",
)
set_cell_text(include_row.cells[1], include_text)
exclude_row = row_by_first_cell(scope, "不纳入")
exclude_text = exclude_row.cells[1].text
if "真实 GPS 定位" not in exclude_text:
    exclude_text = exclude_text.rstrip("。") + "；真实 GPS 定位、第三方地图 SDK 与运力调度（配送地图为示意坐标）。"
    set_cell_text(exclude_row.cells[1], exclude_text)

# ---------------------------------------------------------------- 3. 1.3 术语
append_rows(TABLES[2], [
    ["配送地图", "顾客、商家、骑手查看订单配送进展的示意地图，标注门店、收货点、路线与骑手位置。"],
    ["示意坐标", "800×560 示意地图空间内的坐标，由地址哈希稳定推演，不是真实经纬度。"],
    ["骑手进度", "配送阶段的 0~1 比例，按付款时间与 10 分钟配送窗口推算，送达后为 1。"],
    ["预计送达时间 etaMinutes", "配送中预计剩余分钟数，至少 1 分钟；非配送阶段为空。"],
])

# ---------------------------------------------------------------- 4. 3.10 配送地图数据
h4_heading = find_para("4 功能需求", "Heading 1")
h3_template = find_para("3.9 消息数据", "Heading 2")
data_intro_template = find_para_prefix("消息数据由会话、消息与未读数构成")
data_table_template = TABLES[16]

clone_para_before(h4_heading, h3_template, "3.10 配送地图数据")
clone_para_before(
    h4_heading,
    data_intro_template,
    "配送地图数据由订单地图接口按订单与地址推演返回，包含门店、收货点、路线、骑手位置与预计送达时间；"
    "坐标位于 800×560 的示意地图空间，不代表真实地理位置，也不新增数据库表。",
)
map_rows = [
    ["DeliveryMapView",
     "orderId、orderNo、status、paymentStatus、store、destination、route、rider、etaMinutes、generatedAt",
     "订单地图接口响应；orderId 与订单主键一致，generatedAt 为服务端生成时间。"],
    ["Store",
     "shopId、name、address、x、y",
     "门店信息与示意坐标；x 取路网列（70/190/320/450/590/730），y 取路网行（70/180/290/400/490）。"],
    ["destination",
     "x、y",
     "收货点示意坐标；不重复下发地址文本，地址仍按角色权限由订单/店铺接口提供。"],
    ["route",
     "点序列 [{x, y}]",
     "门店到收货点的沿路网折线：相邻道路间为 L 形，存在中间道路时经过中间道路（4 点）。"],
    ["rider",
     "x、y、progress",
     "仅 DELIVERING / DELIVERED / COMPLETED 返回；配送中按付款时间推进，送达或完成后 progress=1。"],
    ["etaMinutes",
     "整数或空",
     "仅配送中返回，预计剩余分钟数至少为 1。"],
]
clone_table_before(h4_heading, data_table_template, map_rows)

# ---------------------------------------------------------------- 5. 4.13 配送地图（FR-MAP）
h5_heading = find_para("5 业务流程与异常流程", "Heading 1")
sec_h_template = find_para("4.12 门店前台、订单与骑手工作台（FR-FE）", "Heading 2")
sec_intro_template = find_para_prefix("以下为当前前端已实现的门店浏览")
fr_table_template = TABLES[28]
clone_para_before(h5_heading, sec_h_template, "4.13 配送地图（FR-MAP）")
clone_para_before(
    h5_heading,
    sec_intro_template,
    "配送地图让顾客、商家与骑手在同一张示意地图上查看门店、收货点、路线与骑手位置。"
    "后端提供订单地图数据接口（FR-MAP01~03），前端提供三端页面（FR-MAP04~05）；地图为示意坐标，不接入真实地图 SDK。",
)
map_fr_rows = [
    ["FR-MAP01", "订单地图数据",
     "GET /api/v2/orders/{orderId}/map 返回 orderId、orderNo、status、paymentStatus、store（shopId、name、address、x、y）、"
     "destination（x、y）、route、rider（x、y、progress，可为空）、etaMinutes（可为空）与 generatedAt；"
     "未认证 401，非本人/非本店/非所属骑手 403，订单不存在 404；地址文本仍由订单/店铺接口按角色返回。", "P0"],
    ["FR-MAP02", "示意坐标与路线",
     "坐标位于 800×560 示意地图空间：门店与收货点由地址哈希映射到路网交点（x∈{70,190,320,450,590,730}，y∈{70,180,290,400,490}）；"
     "路线从门店沿路网到收货点，相邻道路为 L 形、有中间道路时经中间道路（4 点）；同一订单重复查询坐标与路线一致，坐标为示意值而非真实经纬度。", "P0"],
    ["FR-MAP03", "骑手位置与预计时间",
     "仅 DELIVERING、DELIVERED、COMPLETED 返回 rider；配送中 progress = min(0.97, 0.08 + 0.89 × 已付款时长 / 10 分钟)，"
     "rider 为路线按进度取点，etaMinutes = ceil(剩余比例 × 10 分钟) 且至少 1；已送达/已完成 progress=1 且位于收货点、不返回 etaMinutes；"
     "待支付、待接单、备餐中不返回 rider 与 etaMinutes。", "P0"],
    ["FR-MAP04", "三端地图页面",
     "顾客 /orders/:id/map（订单详情与订单列表入口）、商家 /merchant/orders/:id/map（订单管理入口）、骑手 /rider/orders/:id/map（我的配送入口）；"
     "页面标注门店、收货点、路线与骑手，展示阶段文案、进度与预计时间；顾客可去支付/查看订单详情，商家可返回订单管理，"
     "骑手可返回配送台并在配送中确认送达（POST /api/v1/rider/orders/{id}/deliver）；商家与骑手不显示顾客专属入口。", "P1"],
    ["FR-MAP05", "刷新、权限与降级",
     "订单与地图数据每 8 秒刷新；接口按订单归属鉴权（顾客本人、本店商家、所属骑手、管理员）；"
     "地图接口不可用时前端按同一推演算法本地降级，不阻塞订单主流程；页面明示“示意地图 · 位置按订单状态与地址推演”。", "P0"],
]
clone_table_before(h5_heading, fr_table_template, map_fr_rows)

# ---------------------------------------------------------------- 6. 5.14 配送地图流程
h6_heading = find_para("6 状态与一致性规则", "Heading 1")
flow_h_template = find_para("5.13 消息会话流程", "Heading 2")
step_template = find_para_prefix("1) 顾客从订单详情点击")
exc_table_template = TABLES[41]
clone_para_before(h6_heading, flow_h_template, "5.14 配送地图流程")
flow_steps = [
    "1) 顾客、商家或骑手从各自订单入口进入配送地图页面，前端携带登录令牌请求 GET /api/v2/orders/{orderId}/map。",
    "2) 服务端校验订单存在与访问归属（顾客本人、本店商家、所属骑手、管理员），读取订单与店铺信息，按地址哈希推演门店与收货点坐标及路线。",
    "3) 服务端按订单状态（待支付、待接单、备餐、配送中、已送达）决定是否返回骑手位置与预计时间；配送中按付款时长计算进度与 ETA。",
    "4) 前端以 SVG 渲染路网、门店、收货点、路线与骑手标记，显示阶段文案与进度，并每 8 秒重新拉取订单与地图数据。",
    "5) 骑手在配送中可在地图页确认送达；顾客在待支付时可跳转收银台；地图接口不可用时前端按同一算法本地降级。",
]
anchor = None
for step in flow_steps:
    if anchor is None:
        anchor = clone_para_before(h6_heading, step_template, step)
    else:
        anchor = clone_para_after(anchor, step_template, step)
clone_table_before(h6_heading, exc_table_template, [
    ["未登录或令牌无效", "鉴权", "401 AUTH_REQUIRED / AUTH_INVALID，前端跳转登录。"],
    ["越权访问他人订单", "订单归属校验", "403 FORBIDDEN，不返回地图数据。"],
    ["订单不存在", "订单查询", "404 RESOURCE_NOT_FOUND。"],
    ["地图接口不可用", "请求失败", "前端本地推演降级，页面标注示意地图，不阻塞订单流程。"],
    ["骑手重复确认送达", "订单状态校验", "后端返回 409，页面刷新为最新状态。"],
])

# ---------------------------------------------------------------- 7. 7.1 接口清单
append_rows(TABLES[44], [[
    "MAP-01", "GET", "/api/v2/orders/{orderId}/map", "顾客·商家·骑手·管理员", "—",
    "订单配送地图数据（示意坐标、路线、骑手位置、预计送达时间）。",
]])

# ---------------------------------------------------------------- 8. 7.5 界面需求
append_rows(TABLES[48], [[
    "配送地图",
    "顾客/商家/骑手三端提供地图入口；展示门店、收货点、路线、骑手与订单进度；显示阶段文案与预计时间；"
    "骑手配送中可确认送达；接口不可用时降级为本地推演并标注“示意地图”。",
]])

# ---------------------------------------------------------------- 9. 8 非功能需求
append_rows(TABLES[49], [[
    "NFR-14", "地图一致性",
    "同一订单重复查询的坐标与路线一致；骑手位置与预计时间随订单状态更新；地图接口失败时前端降级不影响订单主流程。",
    "重复查询比对坐标；状态变化后取最新地图；断开地图接口验证降级。",
]])

# ---------------------------------------------------------------- 10. 9.2 追踪矩阵
append_rows(TABLES[50], [[
    "FR-MAP01~FR-MAP05",
    "三端可读、坐标稳定、进度随状态更新、接口失败可降级。",
    "GET /api/v2/orders/{orderId}/map；§5.14 配送地图流程。",
]])

# ---------------------------------------------------------------- 11. 附录 A 功能矩阵
append_rows(TABLES[51], [["配送地图（三端）", "✔", "✔", "✔", "✔（只读）"]])

# ---------------------------------------------------------------- 12. 目录：插入三条新条目（页码稍后由脚本刷新）
toc_39 = find_para_prefix("3.9 消息数据\t", "Normal")
toc_412 = find_para_prefix("4.12 门店前台、订单与骑手工作台（FR-FE）\t", "Normal")
toc_513 = find_para_prefix("5.13 消息会话流程\t", "Normal")
clone_para_after(toc_39, toc_39, "3.10 配送地图数据\t0")
clone_para_after(toc_412, toc_412, "4.13 配送地图（FR-MAP）\t0")
clone_para_after(toc_513, toc_513, "5.14 配送地图流程\t0")

doc.save(DOC_PATH)
print(f"已更新：{DOC_PATH} (V{VERSION})")
