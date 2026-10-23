package com.stackora.admin.contract;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Machine-readable description of the host <-> sub-app message contract (see docs in the UI repo). */
@RestController
@RequestMapping("/api/contract")
public class ContractController {

    static final Map<String, Object> CONTRACT = Map.of(
            "protocol", "stackora",
            "version", 1,
            "envelope", Map.of(
                    "protocol", "always \"stackora\"",
                    "version", "contract version, currently 1",
                    "type", "message type",
                    "appId", "id of the sub-app sending or receiving the message",
                    "appName", "display name of that sub-app",
                    "correlationId", "optional; echoed back in replies",
                    "payload", "type-specific body"),
            "subAppToHost", List.of(
                    Map.of("type", "APP_READY", "payload", "{ appVersion? }",
                            "description", "Sent once the sub-app can receive messages. Host answers with USER_CONTEXT."),
                    Map.of("type", "CONTEXT_REQUEST", "payload", "{}",
                            "description", "Ask the host to re-send USER_CONTEXT, e.g. after a token expired."),
                    Map.of("type", "APP_ERROR", "payload", "{ message }",
                            "description", "Sub-app reports a fatal error; host shows it to the user."),
                    Map.of("type", "NAVIGATE", "payload", "{ path }",
                            "description", "Optional: ask the host to navigate (e.g. /dashboard).")),
            "hostToSubApp", List.of(
                    Map.of("type", "USER_CONTEXT",
                            "payload", "{ userToken, userId, userName, primaryRole, roles[], accessFlags[] }",
                            "description", "Reply to APP_READY / CONTEXT_REQUEST. accessFlags are this app's flags only."),
                    Map.of("type", "CONTEXT_UPDATED", "payload", "same as USER_CONTEXT",
                            "description", "Pushed when the signed-in user or their token changes."),
                    Map.of("type", "ERROR", "payload", "{ code: UNKNOWN_APP | INACTIVE | NO_ACCESS, message }",
                            "description", "The host refuses to hand out context.")),
            "transports", Map.of(
                    "IFRAME", "window.postMessage; host checks event.source and event.origin against the app URL "
                            + "and replies with targetOrigin set to the app origin",
                    "NATIVE_FEDERATION", "host renders the exposed component and sets inputs hostContext "
                            + "(USER_CONTEXT payload) and hostBridge ({ send(msg), onMessage(cb) })"));

    @GetMapping
    public Map<String, Object> contract() {
        return CONTRACT;
    }
}
