# 项目文档索引

钱包、结算及监控的后端实现请查阅 [V2.0 开发索引](v2.0/README.md) 与 [后端接口契约](v2.0/api-v2.0.md)。下方分类目录保留前端扩展设计。

`docs/` 下的文档按用途分为六类，文件保留原有名称，便于历史记录和引用对照。各目录内容如下。

## requirements/ 需求与范围

| 文档 | 说明 |
| --- | --- |
| [轻量级外卖服务平台-需求文档.docx](requirements/轻量级外卖服务平台-需求文档.docx) | SRS 需求规格说明 V1.3（2026-12-22）：任务书新增功能（代码重构、虚拟钱包、订单结算与退款、积分商城与抵扣、API 监控）及当前前端扩展功能（红包卡券、评价与商家回复、消息会话、门店前台/订单/骑手）；V1.2 补充商家积分商品配置、兑换配送费、兑换订单与结算、规则审计与退款积分调整；V1.3 补充顾客/商家/骑手三端配送地图与后端订单地图数据接口（示意坐标、路线、骑手位置、预计送达时间）。 |
| [frontend-v2-extension.md](requirements/frontend-v2-extension.md) | 前端 V2 扩展功能实现说明：钱包、积分、退款、评价、聊天、红包卡券等页面与接口使用方式。 |
| [requirement-change-impact-checklist.md](requirements/requirement-change-impact-checklist.md) | 需求变更影响分析与回归清单模板。 |

## api/ 接口契约

| 文档 | 说明 |
| --- | --- |
| [api-v2.0.md](api/api-v2.0.md) | 中级实践接口契约 V2.1（2026-12-15）：虚拟钱包、订单结算与退款、积分、监控告警，以及红包卡券、评价与商家回复、消息会话等前端扩展接口。 |
| [api-baseline-c7b8484.md](api/api-baseline-c7b8484.md) | 既有 `/api/v1` 接口清单（实现基线 `main@c7b8484`）。 |
| [api-contract-v2.md](api/api-contract-v2.md) | 综合实践阶段 API 契约 V2.0（历史记录）。 |
| [api-contract-v1.md](api/api-contract-v1.md) | API 接口文档 V1.4（历史基线，仅用于回归与版本追踪）。 |

## design/ 系统设计

| 文档 | 说明 |
| --- | --- |
| [frontend-refactoring.md](design/frontend-refactoring.md) | 前端模块重构说明：分层结构、组件/composable/domain 拆分、设计模式与 SOLID 落点、测试验证。 |
| [recommendation.md](design/recommendation.md) | 店铺推荐算法说明：召回、打分、重排三段式流程与已知限制。 |
| [er-diagram.sql](design/er-diagram.sql) | 数据库 ER 关系 SQL（详细版）。 |
| [er-diagram-simple.sql](design/er-diagram-simple.sql) | 数据库 ER 关系 SQL（简化版）。 |

## testing/ 测试与验收

| 文档 | 说明 |
| --- | --- |
| [轻量级外卖服务平台-项目测试文档.docx](testing/轻量级外卖服务平台-项目测试文档.docx) | 项目测试文档。 |
| [v2.0-tdd.md](testing/v2.0-tdd.md) | V2.0 接口 TDD 测试说明与契约对应关系。 |
| [phase-1-baseline.md](testing/phase-1-baseline.md) | 第一阶段需求基线。 |
| [phase-1-frontend-functional-test-cases.md](testing/phase-1-frontend-functional-test-cases.md) | 第一阶段前端功能测试用例。 |
| [phase-1-p0-srs-v1.2-test-cases.md](testing/phase-1-p0-srs-v1.2-test-cases.md) | 第一阶段 P0 测试用例（SRS V1.2）。 |
| [phase-1-regression-defects.md](testing/phase-1-regression-defects.md) | 第一阶段回归缺陷清单。 |
| [phase-1-test-report.md](testing/phase-1-test-report.md) | 第一阶段回归测试报告。 |
| [phase-1-test-traceability.md](testing/phase-1-test-traceability.md) | 第一阶段需求—测试追踪矩阵。 |
| [phase-2-integration-final-2026-09-14.md](testing/phase-2-integration-final-2026-09-14.md) | 第二阶段联调与专项测试记录。 |
| [phase-2-live-integration-2026-09-14.md](testing/phase-2-live-integration-2026-09-14.md) | 第二阶段真实前后端联调记录。 |
| [phase-2-test-record-2026-09-11.md](testing/phase-2-test-record-2026-09-11.md) | 第二阶段测试与迭代记录。 |
| [phase-3-complete-test-cases.md](testing/phase-3-complete-test-cases.md) | 第二阶段完整测试用例基线（历史文件名保留）。 |
| [final-test-report-2026-09-08.md](testing/final-test-report-2026-09-08.md) | 前后端最终测试记录。 |
| [browser-compatibility-check-2026-09-14.md](testing/browser-compatibility-check-2026-09-14.md) | 浏览器与移动视口专项检查记录。 |
| [srs-v1.4-regression-record-2026-09-09.md](testing/srs-v1.4-regression-record-2026-09-09.md) | SRS V1.4 测试与回归记录。 |
| [srs-v1.4-test-impact-analysis.md](testing/srs-v1.4-test-impact-analysis.md) | SRS V1.4 需求变更影响分析。 |

## deployment/ 部署

| 文档 | 说明 |
| --- | --- |
| [轻量级外卖服务平台-部署文档.docx](deployment/轻量级外卖服务平台-部署文档.docx) | 数据库、后端与前端部署说明。 |

## process/ 项目过程

| 文档 | 说明 |
| --- | --- |
| [progress-report-outline.md](process/progress-report-outline.md) | 项目进度汇报提纲。 |
| [git-graph.md](process/git-graph.md) | Git 提交历史图（gitGraph 文本）。 |
| [分支图谱.html](process/分支图谱.html) | Git 分支图谱（HTML 可视化）。 |
