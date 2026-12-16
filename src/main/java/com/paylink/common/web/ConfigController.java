package com.paylink.common.web;

import com.paylink.common.config.ConfigAdminService;
import com.paylink.common.config.ConfigEntry;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The admin side of the business rules: limits, fees, timeouts (FR-24). A new value is used by the
 * modules on their next call, with no redeploy. The header X-Actor names the admin for the audit log.
 */
@RestController
@RequestMapping("/api/config")
public class ConfigController {

    /** Body of the change call. The reason is required and goes to the audit log. */
    public record UpdateRequest(String value, String reason) {
    }

    private final ConfigAdminService service;

    public ConfigController(ConfigAdminService service) {
        this.service = service;
    }

    @GetMapping
    public List<ConfigEntry> list() {
        return service.list();
    }

    @GetMapping("/{key:.+}")
    public ConfigEntry get(@PathVariable("key") String key) {
        return service.get(key);
    }

    @PutMapping("/{key:.+}")
    public ConfigEntry update(@PathVariable("key") String key, @RequestBody UpdateRequest request,
                              @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        return service.update(key, request.value(), request.reason(), actor);
    }
}
