# PostgreSQL 数据卷升级

空数据卷仍由 `backend/src/main/resources/schema.sql` 、`database/data.sql` 和钱包补建脚本初始化。已有数据卷不会再次执行 Docker 入口初始化脚本；启动新版后端前，须按下方顺序运行全部迁移。该脚本在事务内补字段和第二阶段新表，保留旧记录，并可重复执行。

通常执行 `docker-compose up -d`（或 `docker compose up -d`）。Compose 的 `migrate` 一次性服务会等待 `postgres` 可连接后执行脚本。启动后端前检查 `docker-compose ps -a` 和 `docker-compose logs migrate`：迁移服务应以退出码 0 结束；若非 0，先解决报错，不要启动新版后端。不要通过删除 `takeout-postgres-data` 数据卷来处理升级失败。

已用 `pwsh -NoProfile -File scripts/verify-old-volume-upgrade.ps1` 在独立 PostgreSQL 16 数据卷验证：从第一阶段 schema 建库，写入旧用户、商家、店铺和订单，重启容器，执行迁移两次后检查数据、字段、表和旧收货地址。脚本只会清理它创建的测试容器与测试卷，不操作项目数据卷。

非 Compose 环境在备份并核实目标 PostgreSQL 16 连接后，按以下顺序升级。钱包规则和演示账号的说明见[钱包文档](../docs/v2.0/wallet-backend.md)。

```bash
psql -v ON_ERROR_STOP=1 \
  -f database/migrations/20260914_upgrade_existing_volume.sql \
  -f database/migrations/20261219_points.sql \
  -f database/migrations/20261219_points_refunds.sql \
  -f database/migrations/20261219_reviews.sql \
  -f database/migrations/20261219_wallet.sql \
  -f database/migrations/20261220_monitor.sql \
  -f database/migrations/20261220_rule_audit.sql \
  -f database/migrations/20261221_wallet_bonus_recoveries.sql \
  -f database/migrations/20261221_wallet_credit.sql \
  -f database/migrations/20261221_wallet_refund_window.sql \
  -f database/migrations/20261222_wallet_controls.sql \
  -f database/migrations/20261221_points_mall.sql \
  -f database/migrations/20261223_mall_delivery.sql
```
