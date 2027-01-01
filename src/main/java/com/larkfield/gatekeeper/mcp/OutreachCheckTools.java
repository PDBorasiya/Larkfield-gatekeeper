package com.larkfield.gatekeeper.mcp;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

// MCP adapter: forwards the two read-only tools to the HTTP check endpoints.
@Component
public class OutreachCheckTools {

    private final RestClient restClient;
    private final Environment environment;

    public OutreachCheckTools(RestClient.Builder restClientBuilder, Environment environment) {
        this.restClient = restClientBuilder.build();
        this.environment = environment;
    }

    @McpTool(
            name = "check_outreach",
            description = "Preview the contact-policy decision without recording it.",
            annotations = @McpTool.McpAnnotations(
                    title = "check_outreach",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false))
    public String checkOutreach(
            @McpToolParam(description = "Request id", required = true) String request_id,
            @McpToolParam(description = "Member id", required = true) String member_id,
            @McpToolParam(description = "Source system", required = true) String source_system,
            @McpToolParam(description = "Channel", required = true) String channel,
            @McpToolParam(description = "Category", required = true) String category,
            @McpToolParam(description = "Requested at", required = true) String requested_at,
            @McpToolParam(description = "Send at", required = true) String send_at,
            @McpToolParam(description = "Template id", required = true) String template_id,
            @McpToolParam(description = "Override requested by", required = false) String override_requested_by) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("request_id", request_id);
        body.put("member_id", member_id);
        body.put("source_system", source_system);
        body.put("channel", channel);
        body.put("category", category);
        body.put("requested_at", requested_at);
        body.put("send_at", send_at);
        body.put("template_id", template_id);
        body.put("override_requested_by", override_requested_by);
        return restClient.post()
                .uri(baseUrl() + "/v1/checks")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
    }

    @McpTool(
            name = "get_decision",
            description = "Return a recorded decision outcome and reason.",
            annotations = @McpTool.McpAnnotations(
                    title = "get_decision",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false))
    public String getDecision(
            @McpToolParam(description = "Request id", required = true) String request_id) {
        return restClient.get()
                .uri(baseUrl() + "/v1/decisions/{requestId}", request_id)
                .exchange((httpRequest, response) ->
                        new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8));
    }

    private String baseUrl() {
        String port = environment.getProperty(
                "local.server.port", environment.getProperty("server.port", "8080"));
        return "http://127.0.0.1:" + port;
    }
}
