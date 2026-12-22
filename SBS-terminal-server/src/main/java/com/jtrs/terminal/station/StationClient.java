package com.jtrs.terminal.station;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtrs.terminal.support.ApiException;

/** 基站 HTTP 客户端：终端业务请求统一发往基站，请求头 X-Terminal-Account 标识当前终端账号。 */
@Component
public class StationClient {

    private static final String ACCOUNT_HEADER = "X-Terminal-Account";

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String baseUrl;

    public StationClient(ObjectMapper objectMapper,
            @Value("${base-station.url:http://127.0.0.1:3031}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(4000);
        this.restTemplate = new RestTemplate(factory);
        this.objectMapper = objectMapper;
        String trimmed = baseUrl == null ? "http://127.0.0.1:3031" : baseUrl.trim();
        this.baseUrl = trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    /** 提交网络注册，返回基站受理结果（SUCCESS / FAILED）。 */
    public RegistrationResult register(String account, boolean failNext) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("failNext", failNext);
        return post("/api/station/registration", account, body, RegistrationResult.class);
    }

    /** 终端上报地图位置（经纬度与所在卫星 id），供操作台地图标注终端位置。 */
    public void updateLocation(String account, Double longitude, Double latitude, Long mapSatelliteId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("longitude", longitude);
        body.put("latitude", latitude);
        body.put("satelliteId", mapSatelliteId);
        post("/api/station/location", account, body, Map.class);
    }

    /** 终端退出登录时释放基站占用的波束与信道资源。 */
    public void releaseRegistration(String account) {
        post("/api/station/registration/release", account, null, Map.class);
    }

    /** 终端主动呼出。 */
    public CallResult dial(String account, String number) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("number", number);
        return post("/api/station/calls/dial", account, body, CallResult.class);
    }

    /** 终端接听基站呼入的来电。 */
    public CallResult answer(String account, Long callId) {
        return post("/api/station/calls/answer", account, callBody(callId), CallResult.class);
    }

    /** 终端拒接基站呼入的来电。 */
    public CallResult reject(String account, Long callId) {
        return post("/api/station/calls/reject", account, callBody(callId), CallResult.class);
    }

    /** 终端挂断当前通话。 */
    public CallResult hangup(String account, Long callId) {
        return post("/api/station/calls/hangup", account, callBody(callId), CallResult.class);
    }

    /** 终端发送上行短信，基站负责存储与自动回复。 */
    public SmsResult sendSms(String account, String peer, String content) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("peer", peer);
        body.put("body", content);
        return post("/api/station/sms/send", account, body, SmsResult.class);
    }

    /** 终端申请建立数据连接。 */
    public DataResult connectData(String account, int rate) {
        return post("/api/station/data/" + rate + "/connect", account, null, DataResult.class);
    }

    /** 终端申请断开数据连接。 */
    public DataResult disconnectData(String account, int rate) {
        return post("/api/station/data/" + rate + "/disconnect", account, null, DataResult.class);
    }

    /** 请求基站触发一次测试事件（call / sms）。 */
    public TriggerResult triggerSimulation(String account, String type) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", type);
        return post("/api/station/simulation/trigger", account, body, TriggerResult.class);
    }

    private Map<String, Object> callBody(Long callId) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (callId != null) {
            body.put("callId", callId);
        }
        return body;
    }

    private <T> T post(String path, String account, Object body, Class<T> type) {
        if (account == null || account.trim().isEmpty()) {
            throw ApiException.unauthorized("终端账号未登录，无法访问基站");
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set(ACCOUNT_HEADER, account.trim());
        HttpEntity<Object> entity = new HttpEntity<>(body, headers);
        try {
            ResponseEntity<T> response = restTemplate.exchange(baseUrl + path, HttpMethod.POST, entity, type);
            return response.getBody();
        } catch (HttpStatusCodeException ex) {
            throw mapError(ex);
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "无法连接基站服务（" + baseUrl + "），请确认基站后端已启动：" + ex.getMessage());
        }
    }

    private ApiException mapError(HttpStatusCodeException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getRawStatusCode());
        if (status == null) {
            status = HttpStatus.BAD_GATEWAY;
        }
        String message = "基站返回错误（HTTP " + ex.getRawStatusCode() + "）";
        String responseBody = ex.getResponseBodyAsString();
        if (responseBody != null && !responseBody.trim().isEmpty()) {
            try {
                Map<?, ?> parsed = objectMapper.readValue(responseBody, Map.class);
                Object msg = parsed.get("message");
                if (msg != null) {
                    message = String.valueOf(msg);
                }
            } catch (Exception ignored) {
                // 非标准 JSON 错误体时沿用默认提示
            }
        }
        return new ApiException(status, message);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RegistrationResult {
        private Long id;
        private String account;
        private String status;
        private String satelliteId;
        private String spotBeamId;
        private Integer channelNo;
        private String reason;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getAccount() {
            return account;
        }

        public void setAccount(String account) {
            this.account = account;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public String getSatelliteId() {
            return satelliteId;
        }

        public void setSatelliteId(String satelliteId) {
            this.satelliteId = satelliteId;
        }

        public String getSpotBeamId() {
            return spotBeamId;
        }

        public void setSpotBeamId(String spotBeamId) {
            this.spotBeamId = spotBeamId;
        }

        public Integer getChannelNo() {
            return channelNo;
        }

        public void setChannelNo(Integer channelNo) {
            this.channelNo = channelNo;
        }

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CallResult {
        private Long id;
        private String account;
        private String direction;
        private String peer;
        private String status;
        private Integer durationSeconds;
        private String endReason;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getAccount() {
            return account;
        }

        public void setAccount(String account) {
            this.account = account;
        }

        public String getDirection() {
            return direction;
        }

        public void setDirection(String direction) {
            this.direction = direction;
        }

        public String getPeer() {
            return peer;
        }

        public void setPeer(String peer) {
            this.peer = peer;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public Integer getDurationSeconds() {
            return durationSeconds;
        }

        public void setDurationSeconds(Integer durationSeconds) {
            this.durationSeconds = durationSeconds;
        }

        public String getEndReason() {
            return endReason;
        }

        public void setEndReason(String endReason) {
            this.endReason = endReason;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SmsResult {
        private Long id;
        private String account;
        private String direction;
        private String peer;
        private String body;
        private String source;
        private String status;

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getAccount() {
            return account;
        }

        public void setAccount(String account) {
            this.account = account;
        }

        public String getDirection() {
            return direction;
        }

        public void setDirection(String direction) {
            this.direction = direction;
        }

        public String getPeer() {
            return peer;
        }

        public void setPeer(String peer) {
            this.peer = peer;
        }

        public String getBody() {
            return body;
        }

        public void setBody(String body) {
            this.body = body;
        }

        public String getSource() {
            return source;
        }

        public void setSource(String source) {
            this.source = source;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DataResult {
        private Long id;
        private String account;
        private Integer rateKbps;
        private String status;
        private Integer durationSeconds;
        private Long estimatedBytes;

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getAccount() {
            return account;
        }

        public void setAccount(String account) {
            this.account = account;
        }

        public Integer getRateKbps() {
            return rateKbps;
        }

        public void setRateKbps(Integer rateKbps) {
            this.rateKbps = rateKbps;
        }

        public Integer getDurationSeconds() {
            return durationSeconds;
        }

        public void setDurationSeconds(Integer durationSeconds) {
            this.durationSeconds = durationSeconds;
        }

        public Long getEstimatedBytes() {
            return estimatedBytes;
        }

        public void setEstimatedBytes(Long estimatedBytes) {
            this.estimatedBytes = estimatedBytes;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TriggerResult {
        private String type;
        private String account;
        private Long callId;
        private Long smsId;
        private String peer;
        private String body;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getAccount() {
            return account;
        }

        public void setAccount(String account) {
            this.account = account;
        }

        public Long getCallId() {
            return callId;
        }

        public void setCallId(Long callId) {
            this.callId = callId;
        }

        public Long getSmsId() {
            return smsId;
        }

        public void setSmsId(Long smsId) {
            this.smsId = smsId;
        }

        public String getPeer() {
            return peer;
        }

        public void setPeer(String peer) {
            this.peer = peer;
        }

        public String getBody() {
            return body;
        }

        public void setBody(String body) {
            this.body = body;
        }
    }
}
