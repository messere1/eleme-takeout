# 管理员 API 监控联调

## 启动

新库使用更新后的 `backend/src/main/resources/schema.sql`。已有 PostgreSQL 库在启动后端前执行一次下列命令，端口和账号按当前项目的连接配置替换。脚本只新建监控表和索引，可重复执行。Compose 升级服务已包含此脚本。

```powershell
psql -h localhost -p 5432 -U take_out -d take_out -v ON_ERROR_STOP=1 -f database/migrations/20261220_monitor.sql
psql -h localhost -p 5432 -U take_out -d take_out -v ON_ERROR_STOP=1 -f database/migrations/20261220_rule_audit.sql
```

监控默认开启。独立 HTTP 服务仅监听后端所在机器的回环地址，容器内的回环地址不能直接从宿主机访问。端口冲突时记录启动错误，主应用可继续运行。可通过 Spring 属性 `monitor.http.port` 修改端口，或用 `monitor.http.enabled=false` 关闭独立入口。测试配置关闭固定端口与后台轮询。

## 管理后台对接

正式页面使用主应用的五个 [V2 接口](api-v2.0.md#6-api-监控告警)，沿用管理员登录令牌和分页结构。无身份返回 401，非管理员返回 403。以下示例假设环境变量 ADMIN_TOKEN 已保存管理员登录返回的令牌。

```powershell
$base = 'http://localhost:8080/api/v2/admin'
$headers = @{ Authorization = "Bearer $env:ADMIN_TOKEN" }
$body = @{
    method = 'GET'
    route = '/api/v1/shops'
    metric = 'TPS'
    threshold = 1
    cooldownSeconds = 60
    channels = @('LOG')
    enabled = $true
}
$create = $headers + @{ 'Idempotency-Key' = [guid]::NewGuid().ToString() }
$rule = (Invoke-RestMethod "$base/api-alert-rules" -Method Post -Headers $create -ContentType 'application/json' -Body ($body | ConvertTo-Json)).data
Invoke-RestMethod "$base/api-alert-rules" -Headers $headers
Invoke-RestMethod "$base/api-metrics?method=GET&route=/api/v1/shops&bucketSeconds=1&size=60" -Headers $headers
Invoke-RestMethod "$base/api-alert-events?ruleId=$($rule.ruleId)" -Headers $headers
```

在同一秒内完成至少两次 GET /api/v1/shops，等该秒结束和后台轮询后再查事件。日志包含事件编号、方法、路由模板、实际 TPS、阈值及时间。创建重试沿用原请求头和请求体。重复启用同一接口的 TPS 规则返回 409。停用示例使用完整配置和当前版本。

```powershell
$body.enabled = $false
$body.expectedVersion = $rule.version
Invoke-RestMethod "$base/api-alert-rules/$($rule.ruleId)" -Method Patch -Headers $headers -ContentType 'application/json' -Body ($body | ConvertTo-Json)
```

独立入口 `http://127.0.0.1:8888/apistat` 返回 UTF-8 HTML，普通浏览器直接打开只显示访问提示。用下列命令获取管理员 HTML 快照，或使用能设置 Authorization 头的客户端查看。请勿把令牌写入 URL。

```powershell
(Invoke-WebRequest 'http://127.0.0.1:8888/apistat' -Headers $headers -UseBasicParsing).Content
```

## 统计与告警边界

- 按注册的 V1/V2 方法和路由模板汇总，排除监控接口。鉴权提前拒绝、未匹配路由的请求不计入。独立图表只列最近 60 个完整秒内有流量的接口。
- 单实例内存保留最近 24 小时的秒级计数，重启清空。规则、创建幂等结果、事件与投递记录保存在数据库。首次启动没有默认规则。未采集的时间段无历史数据，查询会补零。
- 指标与事件默认最近 15 分钟，可传带时区的 ISO 8601 时间，建议将 from 和 to 对齐整秒。指标按 UTC 固定桶倒序，边界桶只统计与查询区间相交的秒，均值除以完整桶宽。前端画曲线时按方法与模板筛选，再按时间正序展示。
- 每秒检查已完成的秒，严格超过阈值才触发。冷却时间以触发秒为准。投递失败至少间隔 10 秒重试，最多共 3 次。单实例后台任务负责投递，未实现分布式投递去重。新增指标和通知分别实现 AlertMetric 与 AlertChannel，并以协议中的名称注册 Spring Bean。
- 自动化回归见 MonitorIntegrationTest。独立服务在测试中绑定随机回环端口。正式管理员页面、自动刷新与邮件配置仍待后续分工。
