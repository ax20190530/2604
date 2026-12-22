# SBS 基站系统后台接口说明

- 默认地址：`http://127.0.0.1:3031`
- 在线文档：`/doc.html`（springdoc 1.8.0，会 302 到 `/swagger-ui/index.html`） · 在线调试页：`/debug.html`
- OpenAPI JSON：`/v3/api-docs`（当前 33 个接口路径，15 个中文分组）
- 数据库：MySQL `jtrs_base_station`（默认 `root/123456`，可用 `DB_HOST/DB_PORT/DB_NAME/DB_USER/DB_PASSWORD` 覆盖）

## 一、鉴权规则

| 路径 | 鉴权方式 |
| --- | --- |
| `/api/health`、`/api/auth/login` | 公开 |
| `/api/station/**`（终端接入接口） | 请求头 `X-Terminal-Account: <终端登录账号>`，缺失返回 401 `{"message":"缺少终端标识（X-Terminal-Account）"}` |
| 其余 `/api/**`（操作台接口） | 请求头 `Authorization: Bearer <操作台登录 token>`，无效返回 401 `{"message":"未登录或登录已过期"}` |
| `/ws/terminal-events?account=<账号>` | WebSocket 终端事件通道（终端后端连接） |

> 操作台登录为演示模式：任意非空账号密码均可登录（惯用 `base01 / demo1234`），token 存内存，重启后失效。

## 二、终端接入接口（`/api/station/**`，供终端后端调用）

| 方法 | 路径 | 请求体 | 说明与响应 |
| --- | --- | --- | --- |
| POST | `/api/station/registration` | `{"failNext": false}`（可选） | 默认进入操作台待审批队列，返回 `RegistrationRecord`（`status=PENDING`）；审批通过后分配卫星/波束/信道并推送 `registration.result`；`failNext=true` 模拟鉴权失败；若审批模式为自动通过则直接受理 |
| POST | `/api/station/registration/release` | — | 终端退出登录时释放占用的波束/信道并取消该终端待审批申请；返回 `BaseTerminal` |
| POST | `/api/station/location` | `{"longitude":85.464899,"latitude":38.227229,"satelliteId":5}` | 终端上报地图位置（写入 `bs_terminal.longitude/latitude/map_satellite_id`，不要求已注册）；经纬度缺失或越界返回 400；返回 `BaseTerminal` |
| POST | `/api/station/calls/dial` | `{"number":"9002"}` | 终端呼出，支持虚拟对端 `9002/9003` 与已注册在线终端账号（终端互拨，如 `admin`）；先校验额度，默认创建 `PENDING_APPROVAL` 待审批通话（审批通过后虚拟对端自动 `ACTIVE`，终端互拨 `RINGING` 并下发 `call.incoming`）；自动通过时直接接通；额度不足返回 402 |
| POST | `/api/station/calls/answer` | `{"callId": 1}`（可选） | 接听来电（操作台呼入或终端互拨，`RINGING → ACTIVE`），返回 `CallSession` |
| POST | `/api/station/calls/reject` | `{"callId": 1}`（可选） | 拒接来电（`RINGING → REJECTED`），并通知主叫终端 `call.ended` |
| POST | `/api/station/calls/hangup` | `{"callId": 1}`（可选） | 挂断/取消通话（`PENDING_APPROVAL → REJECTED`、`RINGING → REJECTED`、`ACTIVE → ENDED` 并计算时长） |
| POST | `/api/station/sms/send` | `{"peer":"9002","body":"..."}` | 终端上行短信（MO）；先校验额度（1.00/条），默认进入待审批（返回 `SmsRecord` `status=PENDING`，不落库不扣费）；审批通过后落库扣费，虚拟对端自动生成 MT 回复；额度不足返回 402 |
| POST | `/api/station/data/{rate}/connect` | — | 按速率（16/32/64/128/256 kbps）申请数据会话；先校验首秒费用，默认返回 `status=PENDING_APPROVAL`（不落库不扣费），审批通过后建立 `ACTIVE` 会话并推送 `data.approved`；额度不足返回 402 |
| POST | `/api/station/data/{rate}/disconnect` | — | 关闭数据会话并结算时长与估算流量，返回 `DataSession` |
| POST | `/api/station/simulation/trigger` | `{"type":"call"\|"sms"}` | 生成一条测试来电（`call.incoming`）或测试短信（`sms.incoming`，来源 `SIMULATION`） |

业务前置条件：除注册/释放/位置上报外，终端必须已注册（`registered=true`），否则返回 409 `终端 <account> 未完成网络注册，无法使用基站业务`。虚拟对端固定为 `9002`、`9003`。`POST /api/station/location` 可在未注册时调用（终端登录即上报位置）。

## 三、操作台接口（需 Bearer Token）

| 方法 | 路径 | 请求体 | 说明 |
| --- | --- | --- | --- |
| POST | `/api/auth/login` | `{"account":"base01","password":"demo1234"}` | 返回 `{"token":"...","account":"base01"}` |
| POST | `/api/auth/logout` | — | 注销当前 token，返回 204 |
| GET | `/api/overview` | — | 总览：在线/注册终端数、注册成功/失败、通话/振铃数、短信 MO/MT、数据会话统计 + 最近 5 条记录 |
| GET | `/api/terminals` | — | 终端档案列表（含 `online` 计算字段：WebSocket 是否在线；`balance` 为额度余额，初始 100.00） |
| GET | `/api/terminals/{account}/balance-logs` | — | 终端额度流水（按时间倒序：`INIT / RECHARGE / DEDUCT_CALL / DEDUCT_SMS / DEDUCT_DATA`，含变动金额与余额） |
| POST | `/api/terminals/{account}/recharge` | `{"amount":50}` | 操作台为终端充值额度（金额须大于 0，最多两位小数），写入流水与操作审计 `RECHARGE`，推送 `balance.updated` |
| GET | `/api/approvals` | — | 审批申请列表（可选 `?status=PENDING/APPROVED/REJECTED/CANCELLED`），按时间倒序 |
| POST | `/api/approvals/{id}/approve` | `{"remark":"..."}`（可选） | 审批通过：执行对应授权（注册分配/呼叫接续/短信发送/数据连接）；申请已处理返回 409；额度不足返回 402 且保持待审批 |
| POST | `/api/approvals/{id}/reject` | `{"reason":"..."}`（可选） | 审批拒绝：回写业务记录并向终端推送拒绝结果（`registration.result` / `call.rejected` / `sms.rejected` / `data.rejected`） |
| GET | `/api/approval-settings` | — | 4 类业务审批模式：`REGISTRATION / CALL / SMS / DATA`，`autoApprove=true` 自动通过、`false` 人工审批（默认） |
| PUT | `/api/approval-settings/{bizType}` | `{"autoApprove":true}` | 切换某类业务为自动通过/人工审批，写入操作审计 `APPROVAL_SETTING` |
| GET | `/api/map/overview` | — | 基站地图总览：`{serverTime, satellites, spotBeamsB, spotBeamsG, terminals}`（卫星/波束来自种子，`terminals` 为已上报位置的终端及其在线/注册/资源状态） |
| GET | `/api/situation` | — | 运行态势快照：`summary`（在线/注册/信道占用/通话/数据/未确认告警）、`channels`（16 信道）、`activeCalls`、`activeData`、`alarms`（活跃告警）、`recentEvents`（最近 30 条实时事件） |
| GET | `/api/resources` | — | 信道资源池：`channelCapacity=16, occupiedChannels, channels[16]`；每条含 `channelNo, satelliteId, spotBeamId, status(FREE/OCCUPIED), account, online, activity(IDLE/VOICE/DATA), callId, callStatus, callPeer, dataSessionId, dataRateKbps, lastSeen` |
| GET | `/api/terminals/{account}/timeline` | — | 终端详情时间线：返回 `terminal`、`activeCall`、`activeData` 与聚合 `timeline`（REGISTRATION/CALL/SMS/DATA/ALARM/OPERATION，最多 200 条，时间倒序） |
| POST | `/api/terminals/{account}/release` | — | 操作台强制释放终端注册资源（记录审计、推送终端 `registration.released` 并让终端复位）；存在进行中通话或活跃数据连接时返回 409 |
| GET | `/api/alarms` | — | 告警列表（按时间倒序），可选 `?status=OPEN/ACKED/CLEARED` |
| POST | `/api/alarms/{id}/ack` | — | 确认单条未确认告警，返回 ACKED 告警并记录操作审计；已确认/已恢复返回 409 |
| POST | `/api/alarms/ack-all` | — | 批量确认全部 OPEN 告警，返回本次确认列表 |
| GET | `/api/operation-logs` | — | 操作审计日志（操作员、动作、目标、说明、时间；动作：CONSOLE_DIAL / CONSOLE_HANGUP / CONSOLE_SMS / FORCE_RELEASE / ALARM_ACK / RECHARGE / APPROVAL_APPROVE / APPROVAL_REJECT / APPROVAL_SETTING） |
| GET | `/api/events/recent` | — | 最近实时事件（内存缓冲最多 60 条，新的在前，可选 `?limit=30`；服务重启后清空） |
| GET | `/api/registrations` | — | 注册受理记录（含资源分配与失败原因） |
| GET | `/api/calls` | — | 通话会话列表 |
| POST | `/api/calls/dial` | `{"account":"operator01","number":"9002"}` | 操作台以虚拟对端身份呼叫终端（终端须在线、已注册且空闲）；推送 `call.incoming` |
| POST | `/api/calls/{id}/hangup` | — | 基站侧挂断会话并推送 `call.ended` |
| GET | `/api/sms` | — | 短信中心记录（`MO` 终端上行 / `MT` 基站下行；`source`: `TERMINAL`/`AUTO_REPLY`/`CONSOLE`/`SIMULATION`） |
| POST | `/api/sms/send` | `{"account":"operator01","peer":"9002","body":"..."}` | 操作台下发短信（MT），推送 `sms.incoming` |
| GET | `/api/data-sessions` | — | 数据连接会话台账（速率、状态、时长、估算流量） |
| GET | `/api/health` | — | `{"status":"ok","service":"base-station"}` |

> **地图数据说明**：`GET /api/map/overview` 的 `satellites / spotBeamsB / spotBeamsG` 读取自 `src/main/resources/seed/map-overview.json`，与终端后端同名种子是同一套 BGAN 星座与波束（4 卫星、63 个 B 波束、G 波束为空），调整种子时两侧需同步；`terminals` 仅返回经纬度非空的终端档案，条目字段含 `account, longitude, latitude, mapSatelliteId, online, registered, satelliteId, spotBeamId, channelNo, lastSeen`，其中 `online` 由 WebSocket 连接实时判定。终端后端在登录、启动恢复、发起注册前自动调用 `POST /api/station/location` 上报本机 `map_device` 坐标，操作台「卫星与终端地图」每 3 秒刷新该接口。

### 统一授权审批与额度计费规则

> **当前阶段说明（2026-12-22 调整）**：信道资源池调整为「接收通道 6 路（RX01-RX06）+ 发射通道 6 路（TX01-TX06）」共 12 路，`channels` 新增 `linkType/linkNo/linkLabel` 与遥测展示字段（接收：`frameCount/bitErrorRate/signalAmplitude`；发射：`frameCount/channelType/globalFrequency`）。计费功能暂时停用并在操作台隐藏（`Defaults.BILLING_ENABLED=false`：不扣费、不因额度拦截或中断，余额充值/流水界面隐藏）；审批授权与终端互拨逻辑继续生效。

- **统一审批**：注册、语音、短信、数据 4 类业务默认全部进入操作台「审批中心」待审批队列（`bs_approval`，状态 `PENDING → APPROVED / REJECTED / CANCELLED`）；操作员点击通过/拒绝后生效并实时推送终端。可在审批中心按业务类型切换「自动通过」。终端释放注册/登出/被强制释放时，该终端待审批申请自动取消。
- **通话对象**：支持终端互拨（拨号填对方终端账号，如 `operator01` 呼叫 `admin`）、虚拟对端 `9002/9003`、操作台呼入终端；全部经基站授权。终端互拨审批通过后被叫终端振铃，接听后进入 `ACTIVE`；振铃超过 60 秒自动结束。
- **额度套餐（每终端初始 100.00）**：注册免费；语音 0.50 额度/秒（终端呼出，接通起算；呼入/操作台呼入免费）；短信 1.00 额度/条（终端上行 MO；下行/自动回复/操作台下发免费）；数据 0.01 额度/(kbps·秒)（如 64 kbps 约 0.64/秒）。操作台可在终端列表/详情中充值。
- **无额度规则**：余额不足时拒绝终端呼出、上行短信、建立数据连接（HTTP 402 并给出所需额度）；仍允许接听来电、接收下行短信。按秒计费调度（`BillingService`，1 秒 tick）在通话/数据余额耗尽时自动中断业务并推送 `call.ended` / `data.closed` 与终端告警；每次扣费写入 `bs_balance_log`。

## 四、WebSocket 事件通道

- 地址：`ws://127.0.0.1:3031/ws/terminal-events?account=<终端账号>`
- 终端后端登录后建立，每秒自动重连，退出登录断开；基站收有哪些账号连接即视为哪些终端在线。
- 推送格式为 JSON 文本，字段如下：

| `type` | 触发时机 | 负载字段 |
| --- | --- | --- |
| `registration.result` | 终端注册审批/受理完成（含人工审批通过或拒绝） | `recordId, account, status(SUCCESS/FAILED), satelliteId, spotBeamId, channelNo, reason` |
| `call.incoming` | 操作台/测试事件呼入终端，或终端互拨被叫振铃 | `callId, account, peer, number, time` |
| `call.approved` | 终端呼出申请审批通过（自动通过时不推送） | `callId, account, peer, status(ACTIVE/RINGING), time` |
| `call.answered` | 终端互拨被叫接听 | `callId, peer, status(ACTIVE), time` |
| `call.rejected` | 终端呼出申请被基站拒绝/取消 | `callId, peer, reason, time` |
| `call.ended` | 挂断/拒接/取消/余额不足中断/振铃超时 | `callId, reason, endReason, time`（余额不足时 `endReason=余额不足，基站中断通话`） |
| `sms.incoming` | 自动回复 / 操作台下发 / 测试短信 | `smsId, account, peer, body, time` |
| `sms.sent` | 终端上行短信审批通过并已发送 | `smsId, account, peer, body, time` |
| `sms.rejected` | 终端上行短信申请被基站拒绝 | `peer, reason, time` |
| `data.approved` | 数据连接申请审批通过并建立会话 | `sessionId, account, rateKbps, status(ACTIVE), time` |
| `data.rejected` | 数据连接申请被基站拒绝 | `rateKbps, reason, time` |
| `data.closed` | 数据会话被基站断开（余额耗尽等） | `sessionId, rateKbps, status(CLOSED), reason, time` |
| `registration.released` | 操作台强制释放该终端注册资源 | `account, reason, time`（终端收到后把本地注册状态复位 `idle` 并提示重新注册） |

### 操作台实时通道

- 地址：`ws://127.0.0.1:3031/ws/console-events?token=<操作台登录 token>`（开发代理：`ws://127.0.0.1:5174/ws/console-events?...`）。
- token 无效时服务端以 `1008` 关闭；连接成功先发送 `{"type":"console.ready"}`。
- 推送事件格式：`{id, type, account, title, detail, time, at, data?}`；事件类型：`terminal.online / terminal.offline / registration.result / registration.released / location.updated / call.updated / sms.created / data.updated / alarm.created / alarm.updated / approval.created / approval.decided / approval.setting / balance.updated`。操作台收到事件后刷新对应页面，并以 30 秒低频对账轮询兜底。

### 告警规则与审计

- 告警类型：`REG_FAILED`（注册失败，warning，立即产生）、`TERMINAL_OFFLINE`（已注册终端事件通道断开超过 15 秒，critical，重连自动恢复）、`CHANNEL_FULL`（16/16 信道占满，warning，释放后自动恢复）；状态 `OPEN → ACKED → CLEARED`。
- 操作审计自动记录：操作台呼叫、挂断、下发短信、强制释放、确认告警（操作员取自登录 token 对应的 `consoleAccount`）。

## 五、数据库表（`jtrs_base_station`）

| 表 | 说明 | 关键字段 |
| --- | --- | --- |
| `bs_terminal` | 终端档案（账号唯一） | `account, satellite_id, spot_beam_id, channel_no, registered, longitude, latitude, map_satellite_id, last_seen, balance(初始100.00)` |
| `bs_registration` | 注册受理记录 | `account, status(PENDING/SUCCESS/FAILED), satellite_id, spot_beam_id, channel_no, reason, fail_next, request_time, finish_time, duration_ms` |
| `bs_call_session` | 通话会话 | `account, direction(OUTBOUND/INBOUND), peer（虚拟号码或终端账号）, status(PENDING_APPROVAL/RINGING/ACTIVE/ENDED/REJECTED/FAILED), started_at, answered_at, ended_at, duration_seconds, end_reason` |
| `bs_sms_record` | 短信中心 | `account, direction(MO/MT), peer, body, source, created_at` |
| `bs_data_session` | 数据连接台账 | `account, rate_kbps, status(ACTIVE/CLOSED), started_at, ended_at, duration_seconds, estimated_bytes` |
| `bs_alarm` | 告警中心 | `type(REG_FAILED/TERMINAL_OFFLINE/CHANNEL_FULL), severity(warning/critical), account, title, detail, status(OPEN/ACKED/CLEARED), created_at, acked_at, acked_by, cleared_at` |
| `bs_operation_log` | 操作审计日志 | `operator, action, target, detail, created_at` |
| `bs_approval` | 业务审批申请 | `biz_type(REGISTRATION/CALL/SMS/DATA), account, target, title, detail, payload, status(PENDING/APPROVED/REJECTED/CANCELLED), result_id, remark, decided_by, created_at, decided_at` |
| `bs_approval_setting` | 业务审批模式 | `biz_type(PK), auto_approve(默认false人工审批)` |
| `bs_balance_log` | 终端额度流水 | `account, type(INIT/RECHARGE/DEDUCT_CALL/DEDUCT_SMS/DEDUCT_DATA), amount, balance_after, detail, created_at` |

## 六、启动与配置

```bash
# 开发运行（JDK 8/17）
mvn spring-boot:run
# 或运行打包产物
java -jar target/jtrs-base-station-server-1.0.0.jar

# 可选环境变量
SERVER_PORT=3031
DB_HOST=127.0.0.1 DB_PORT=3306 DB_NAME=jtrs_base_station DB_USER=root DB_PASSWORD=123456
```

终端后端相关配置：`BASE_STATION_URL=http://127.0.0.1:3031`、`BASE_STATION_WS_URL=ws://127.0.0.1:3031/ws/terminal-events`。
