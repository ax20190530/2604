# JTRS 值守工作台 · 后台接口文档

> **在线文档（推荐）**：启动后台后浏览器直接打开 <http://127.0.0.1:3030/doc.html>
> 接口按业务分组，全部为中文名称，支持在线调试（Try it out）。
> OpenAPI 原始数据：<http://127.0.0.1:3030/v3/api-docs>
>
> **接口调试台**：<http://127.0.0.1:3030/debug.html>
> 左侧按分组列出全部接口，右侧填参数/请求体即可发送；顶部「一键登录」自动获取 token，无需 Postman。

- 服务地址：`http://127.0.0.1:3030`
- 统一前缀：`/api`
- 数据格式：`application/json; charset=UTF-8`
- 鉴权：除 `GET /api/health`、`POST /api/auth/login` 外，所有接口都要带请求头
  `Authorization: Bearer <token>`（token 由登录接口返回，前端存 `localStorage.jtrs-token`）
- 错误响应：`{ "message": "错误说明" }`，状态码含义
  - `400` 参数不合法
  - `401` 未登录 / token 失效
  - `404` 资源不存在
  - `409` 当前状态不允许该操作（如重复注册、重复建立数据连接）

---

## 1. 健康检查与认证

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/health` | 健康检查，无需 token |
| POST | `/api/auth/login` | 登录，返回 token + 完整状态 |
| POST | `/api/auth/logout` | 登出，重置终端状态并作废 token |

**登录**

```http
POST /api/auth/login
Content-Type: application/json

{ "account": "operator01", "password": "demo1234" }
```

```json
{
  "token": "51f897bb-37e5-4b6c-9a54-0d0a0e9c5f11",
  "state": { "serverTime": 1796811730000, "operator": "operator01", "registration": { "...": "" } }
}
```

> 演示环境密码不校验，只要求账号、密码非空。

---

## 2. 终端状态

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/state` | 拉取完整前端状态（AppState），前端每秒轮询 |

`AppState` 结构：

```json
{
  "serverTime": 1796811730000,
  "operator": "operator01",
  "registration": { "status": "idle|pending|ready|failed", "syncTime": "2026-12-09 18:25:46", "terminalState": "待注册" },
  "report": { "network": "BGAN", "ip": "192.168.0.1", "position": "N31°21′ E121°35′", "strengthPercent": 57.1 },
  "voice": { "state": "idle|dialing|incoming|active", "peer": "9002", "direction": "呼出", "startedAt": 1797920380853, "durationSeconds": null, "sessionRecordId": 61, "rejectReason": null, "dialTimeoutSeconds": 30 },
  "connectedRates": [64],
  "settings": { "sim": "..." },
  "sms": [],
  "records": [],
  "unreadCount": 0
}
```

---

## 3. 网络注册（含"重新注册"）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/registration` | 发起注册，仅 `idle` / `failed` 状态可用 |
| POST | `/api/registration/reset` | **重置注册状态**（`ready` / `failed` → `idle`），用于重新注册 |

**发起注册**

```http
POST /api/registration
Content-Type: application/json

{ "failNext": false }
```

- `failNext: true` 表示模拟本次注册失败，便于演示"注册失败 → 重试"。

**重置注册（后台控制重新注册）**

```http
POST /api/registration/reset
Authorization: Bearer <token>
```

响应为最新 `AppState`：

```json
{
  "registration": { "status": "idle", "syncTime": "2026-12-09 18:25:46", "terminalState": "待注册" }
}
```

规则：

- 注册中（`pending`）不允许重置，返回 `409 注册进行中，无法重置`；
- 重置后前端地图自动解除"卫星 / 波束锁定"，可重新选星、选波束；
- 前端不提供重新注册入口：注册成功后按钮置灰为"已注册"，仅注册失败时按钮可用（显示"重新注册"，走 `POST /api/registration`）；
  需要重新注册时由后台调用本接口重置为 `idle`，或直接在 `doc.html` 里调用 `POST /api/registration/reset`。

**注册状态机**

```
IDLE ──POST /registration──▶ PENDING ──(约 850ms 后台扫描)──▶ READY
  ▲                                └──(failNext=true)──────▶ FAILED ──重试──▶ PENDING
  └──────────── POST /registration/reset ───────────────────────┘
```

---

## 4. 地图数据

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/map/overview` | 卫星列表 + B/G 体制点波束 + 终端位置（前端地图唯一数据源） |

```json
{
  "device": {
    "id": 1,
    "longitude": 85.464899,
    "latitude": 38.227229,
    "altitude": 0.6,
    "satelliteId": 5,
    "createTime": "2026-11-20 16:03:42"
  },
  "satellites": [
    {
      "id": 5,
      "name": "Asia-Pacific (4-F2)",
      "track": "111",
      "isUse": 1,
      "frequency": 1537485000,
      "location": "143.5E",
      "bearing": 111.084,
      "elevation": 16.237
    }
  ],
  "spotBeamsB": [
    {
      "id": 1282,
      "spotBeamId": 1,
      "satelliteId": 5,
      "systemType": "B",
      "beamType": 1,
      "position": "[[12, -140], [24, -141], [35, -143]]",
      "fwdFreq": "[1532275000]",
      "retFreq": null,
      "updateTime": "2026-0"
    }
  ],
  "spotBeamsG": []
}
```

字段约定：

- `spotBeamsB` = BGAN 体制点波束，`spotBeamsG` = GSPS 体制点波束，按 `systemType` 拆分；
- `beamType`：`1` = 区域（宽点）波束，`2` = 窄点波束；
- `position`：覆盖区经纬度串，格式 `[[lat, lon], ...]`，前端解析为多边形；
- `satelliteId`：波束归属卫星，前端只渲染当前选中卫星的波束；
- `device.satelliteId`：终端当前接入的卫星（默认选中该卫星）。

数据来源（MySQL，Hibernate 自动建表）：

| 表 | 说明 |
| --- | --- |
| `map_satellite` | 卫星（id/name/track/is_use/frequency/location/bearing/elevation） |
| `map_spot_beam` | 点波束（spot_beam_id/satellite_id/system_type/beam_type/position/fwd_freq/ret_freq） |
| `map_device` | 终端位置（单行 id=1：longitude/latitude/altitude/satellite_id） |

首次启动由 `DataSeeder` 从 `src/main/resources/seed/map-overview.json` 导入；表非空时跳过。
后续要改卫星/波束数据，直接改数据库表，或清空这三张表后改种子文件重启。

---

## 5. 通话

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/calls/dial` | 呼出，body `{ "number": "9002" }` |
| POST | `/api/calls/incoming` | 模拟来电 |
| POST | `/api/calls/answer` | 接听 |
| POST | `/api/calls/reject` | 拒接 |
| POST | `/api/calls/hangup` | 挂断通话；`dialing` 状态下用于取消拨号等待 |

以上均返回最新 `AppState`。

**拨号状态约定**

- 呼出提交基站审批后进入 `dialing`（拨号等待）：`startedAt` 为本次拨号开始时间，`dialTimeoutSeconds` 默认 30 秒，期间不计通话时长。
- 基站审批通过：进入 `active`，`startedAt` 重置为接通时间，`durationSeconds` 从 0 开始递增，前端据此通话读秒。
- 基站拒绝：回到 `idle`，`rejectReason` 保存拒绝理由（前端直接展示）；再次拨号时清空。
- 基站超过 `dialTimeoutSeconds` 未处理：终端自动向基站取消申请并按无人接听处理，`rejectReason = "无人接听：基站未在 30 秒内处理呼叫申请"`，记录状态「无人接听」。

---

## 6. 短信

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/sms?box=in\|out\|star` | 短信列表（`box` 可省略表示全部） |
| POST | `/api/sms/send` | 发送，body `{ "peer": "9002", "body": "1-70 字" }` |
| POST | `/api/sms/receive` | 手动触发一次模拟收信（后台在注册完成后也会每 45 秒自动模拟一条） |
| POST | `/api/sms/read-all` | 收件箱全部标记已读 |
| POST | `/api/sms/{id}/read` | 标记已读 |
| POST | `/api/sms/{id}/unread` | 标记未读 |
| POST | `/api/sms/{id}/star` | 切换收藏 |
| DELETE | `/api/sms/{id}` | 删除 |

除列表接口返回 `SmsView[]`，其余返回最新 `AppState`。

---

## 6.1 模拟控制（统一入口）

模拟来电与模拟收信都在后台执行，前端不提供按钮。后台注册完成后会定时自动触发：

| 事件 | 触发时机 | 默认间隔 | 可配置项 |
| --- | --- | --- | --- |
| 模拟收信 | 注册状态为 `ready` | 45 秒 | `jtrs.sms.simulate-interval-ms` |
| 模拟来电 | 注册状态为 `ready` 且当前无通话 | 90 秒 | `jtrs.simulation.call-interval-ms` |

手动触发（一个接口控制两类事件）：

```http
POST /api/simulation/trigger
Content-Type: application/json

{ "type": "call" }     // 模拟一通来电；当前存在通话时返回 409
{ "type": "sms" }      // 模拟一条上行短信
```

返回最新 `AppState`；`type` 非 `call`/`sms` 时返回 400。前端「语音演示」中的"选取音频"用于本地试听通话话音，与模拟事件无关。

---

## 7. 数据连接

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/data/{rate}/connect` | 建立数据连接，`rate` ∈ 16/32/64/128/256 |
| POST | `/api/data/{rate}/disconnect` | 断开数据连接 |

---

## 8. 台账与设置

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/records?type=&direction=&query=` | 台账查询，支持类型、方向、关键字过滤 |
| GET | `/api/records/{id}` | 单条台账详情 |
| GET | `/api/settings` | 读取演示配置 |
| PUT | `/api/settings` | 保存演示配置（body 为键值对象） |
| GET | `/api/gps` | GPS / 卫星链路读数（`ReportView`） |

---

## 9. 本地联调

```bash
# 1. 启动后台（端口 3030，需本机 MySQL）
mvn spring-boot:run

# 2. 登录取 token
TOKEN=$(curl -s -X POST http://127.0.0.1:3030/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"account":"operator01","password":"demo1234"}' | jq -r .token)

# 3. 拉取地图数据
curl -s http://127.0.0.1:3030/api/map/overview -H "Authorization: Bearer $TOKEN"

# 4. 重置注册（允许重新注册）
curl -s -X POST http://127.0.0.1:3030/api/registration/reset -H "Authorization: Bearer $TOKEN"
```

前端开发服务器 `npm run dev`（5173），`/api` 由 Vite 代理到 `127.0.0.1:3030`。
