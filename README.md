# 优品汇生活服务平台

优品汇生活服务平台聚焦本地生活场景，提供附近商家检索、优惠券领取、限时秒杀、探店笔记、关注推送等能力。项目重点展示了高并发秒杀、Redis 多级缓存、Feed 流、Geo 检索等典型后端场景，适合作为 Java 后端面试项目进行展示。

## 技术栈

- Spring Boot 2.3
- MyBatis-Plus
- MySQL 5.7
- Redis
- Redisson
- Caffeine
- Lua
- Redis Stream
- Nginx

## 核心亮点

- 秒杀入口基于 Lua 原子完成库存校验、一人一单校验与消息投递，避免超卖
- 订单创建改为 Redis Stream 异步化处理，消费端支持多消费者并发与 pending-list 恢复
- 订单表增加 `(user_id, voucher_id)` 唯一索引，消费侧通过幂等处理减少重复落库
- 商铺查询、博客查询引入 Redis + Caffeine 多级缓存，降低热点请求对 DB 的压力
- 支持商铺 Geo 检索、博客点赞排行榜、关注推送 Feed 流

## 项目结构

- `src/main/java`：后端核心代码
- `src/main/resources/db/hmdp.sql`：简化版初始化 SQL
- `hmdp.sql`：完整业务数据 SQL，Docker 默认使用该文件初始化
- `nginx-1.18.0/html/hmdp`：前端静态资源
- `nginx-1.18.0/conf/nginx.conf`：前端代理配置，`/api` 代理到后端 `8081`
- `秒杀抢购.jmx`：JMeter 压测脚本
- `素材/`：项目截图素材

## 快速启动

### 1. 启动依赖环境

推荐直接使用 Docker：

```bash
docker compose up -d
```

如果你使用的是 Apple Silicon Mac，当前 Compose 会让 MySQL 5.7 以 `linux/amd64` 模式运行，这是为了兼容该版本镜像不提供 arm64 清单的问题。

会默认启动：

- MySQL：`127.0.0.1:13306`
- Redis：`127.0.0.1:6379`

这里把 MySQL 映射到 `13306`，是为了避免本机已经有其他 MySQL 占用 `3306` 导致容器无法启动。

MySQL 会自动导入根目录下的 `hmdp.sql`。

### 2. 配置环境变量

可直接使用默认配置，也可以参考 `.env.example` 覆盖：

```bash
export HMDP_DB_URL='jdbc:mysql://127.0.0.1:13306/hmdp?useSSL=false&serverTimezone=UTC&characterEncoding=UTF-8'
export HMDP_DB_USERNAME='root'
export HMDP_DB_PASSWORD='123'
export HMDP_REDIS_HOST='127.0.0.1'
export HMDP_REDIS_PORT='6379'
export HMDP_REDIS_PASSWORD='123321'
export HMDP_UPLOAD_DIR='./nginx-1.18.0/html/hmdp/imgs'
```

### 3. 启动后端

```bash
mvn spring-boot:run
```

默认端口：

- 后端：`http://127.0.0.1:8081`

### 4. 启动前端

项目内已提供 Nginx 配置与静态资源：

- 静态页目录：`nginx-1.18.0/html/hmdp`
- Nginx 配置：`nginx-1.18.0/conf/nginx.conf`

如果你使用仓库中的 Nginx 配置，访问地址为：

- 前端首页：`http://127.0.0.1:8080/index.html`
- 登录页：`http://127.0.0.1:8080/login.html`

其中 `/api` 会被代理到后端 `8081`。

## 测试与验证

### 单元/默认测试

```bash
mvn test
```

当前默认会跳过依赖真实 MySQL / Redis 的集成测试，保证仓库 clone 后可直接通过基础测试。

### 编译打包

```bash
mvn -DskipTests package
```

## 压测资源

项目已包含 JMeter 脚本：

- `秒杀抢购.jmx`
- `benchmark/LOAD_TEST.md`
- `benchmark/generate_tokens.py`
- `benchmark/tokens.csv.example`
- `benchmark/seed_seckill_vouchers.sql`

当前脚本中包含以下压测目标：

- `GET /shop/1`
- `POST /voucher-order/seckill/7`
- `POST /voucher-order/seckill/9`

脚本已经做了参数化，默认压测地址是：

- Host：`127.0.0.1`
- Port：`8081`

如需执行秒杀压测：

- 单用户压测可通过 `-JsingleToken=你的token` 传入 token
- 多用户压测可通过 `benchmark/tokens.csv` 提供 token 列表
- 可通过 `python3 benchmark/generate_tokens.py --count 500 --start-phone 13900000000` 批量生成 token
- `7` 和 `9` 为仓库约定的压测秒杀券 ID，可通过 `benchmark/seed_seckill_vouchers.sql` 初始化
- 详细步骤见 `benchmark/LOAD_TEST.md`

## 展示截图

### 首页

![首页](素材/blog-sc1.jpg)

### 博客/探店

![博客](素材/blog-sc2.jpg)

### 商铺详情

![商铺详情](素材/blog-sc3.jpg)

### 个人页

![个人页](素材/blog-sc4.jpg)

## 秒杀链路说明

1. 用户请求秒杀接口
2. Lua 脚本在 Redis 中原子校验库存和一人一单
3. 校验通过后将订单写入 `stream.orders`
4. 后端消费线程组异步读取 Stream 并落库
5. 数据库通过唯一索引保证最终幂等
