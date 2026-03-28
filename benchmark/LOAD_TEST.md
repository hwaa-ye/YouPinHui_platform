# 压测说明

## 目标

本项目重点建议压测两类接口：

- 商铺查询：`GET /shop/{id}`
- 秒杀下单：`POST /voucher-order/seckill/{voucherId}`

## 前置条件

### 1. 启动依赖环境

```bash
docker compose up -d
```

如果你使用的是 Apple Silicon Mac，仓库中的 MySQL 5.7 会通过 `linux/amd64` 兼容模式启动。

当前 MySQL 端口映射为 `13306 -> 3306`，用于避开本机已有 MySQL 占用 `3306` 的情况。

### 2. 启动后端服务

```bash
mvn spring-boot:run
```

### 3. 准备压测 token

多人秒杀压测必须使用不同用户 token，否则会被“一人一单”逻辑直接挡住。

推荐直接使用仓库内置脚本：

```bash
python3 benchmark/generate_tokens.py --count 500 --start-phone 13900000000
```

脚本会自动：

1. 在 MySQL 中批量创建压测用户
2. 直接向 Redis 写入登录态
3. 生成 `benchmark/tokens.csv`
4. 生成 `benchmark/tokens-detail.csv`

文件格式如下：

```csv
token
token-1
token-2
token-3
```

可参考模板：

- `benchmark/tokens.csv.example`

### 4. 准备压测秒杀券

当前 JMeter 默认使用的 `7` 和 `9` 不是项目初始化 SQL 自带的数据，而是为了压测约定的两个秒杀券 ID：

- `7`：单用户并发压测券
- `9`：多用户并发压测券

仓库已经提供初始化脚本：

- `benchmark/seed_seckill_vouchers.sql`

导入方式示例：

```bash
docker exec -i hmdp-mysql mysql -uroot -p123 hmdp < benchmark/seed_seckill_vouchers.sql
```

## JMeter 脚本说明

仓库已提供脚本：

- `秒杀抢购.jmx`

当前脚本做了参数化，默认支持以下属性覆盖：

- `host`：服务地址，默认 `127.0.0.1`
- `port`：服务端口，默认 `8081`
- `shopId`：商铺 ID，默认 `1`
- `singleVoucherId`：单人秒杀券 ID，默认 `7`
- `multiVoucherId`：多人秒杀券 ID，默认 `9`
- `singleThreads`：单人压测线程数，默认 `200`
- `multiThreads`：多人压测线程数，默认 `1000`
- `tokensFile`：多人压测 token 文件，默认 `benchmark/tokens.csv`
- `singleToken`：单用户压测 token

## 推荐压测方式

### 1. 先做基线压测

先压商铺查询，确认服务本身、网络与 JVM 没有明显问题。

关注指标：

- 吞吐量
- 平均响应时间
- P95 / P99
- 错误率

### 2. 再做单用户秒杀压测

用途：

- 验证一人一单逻辑是否生效
- 验证单用户高并发下是否出现重复下单

### 3. 最后做多人秒杀压测

用途：

- 验证 Redis + Lua 是否能抗住入口并发
- 验证 Stream 消费速度是否足够
- 验证 DB 幂等与库存扣减逻辑是否稳定

## 命令行执行示例

### 商铺查询基线

```bash
jmeter -n -t 秒杀抢购.jmx -Jhost=127.0.0.1 -Jport=8081 -l benchmark/shop-query.jtl
```

### 单用户秒杀压测

```bash
jmeter -n -t 秒杀抢购.jmx \
  -Jhost=127.0.0.1 \
  -Jport=8081 \
  -JsingleVoucherId=7 \
  -JsingleThreads=200 \
  -JsingleToken=你的token \
  -l benchmark/single-seckill.jtl
```

### 多用户秒杀压测

```bash
jmeter -n -t 秒杀抢购.jmx \
  -Jhost=127.0.0.1 \
  -Jport=8081 \
  -JmultiVoucherId=9 \
  -JmultiThreads=1000 \
  -JtokensFile=benchmark/tokens.csv \
  -l benchmark/multi-seckill.jtl
```

## 建议记录的数据

建议最终在 README 或简历中整理以下结果：

- QPS
- 平均响应时间
- P95 / P99
- 错误率
- Redis CPU / 内存变化
- MySQL QPS / 慢查询 / 行锁等待
- Stream 是否积压

## 结果解读建议

如果你要写进简历，建议按“改造前 / 改造后”对比：

- 同步下单 vs Redis+Lua+Stream 异步下单
- 无唯一索引幂等 vs 唯一索引+幂等落库
- 单消费者 vs 多消费者并发消费

这样更容易讲清楚每一项优化到底带来了什么收益。
