package com.stackora.admin.app;

import java.time.Duration;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.stackora.admin.common.NotFoundException;

@RestController
@RequestMapping("/api/apps")
public class AppController {

    private final AppService appService;

    public AppController(AppService appService) {
        this.appService = appService;
    }

    @GetMapping
    public List<AppResponse> list() {
        return appService.findAll().stream().map(AppResponse::from).toList();
    }

    @GetMapping("/{appId}")
    public AppResponse get(@PathVariable String appId) {
        return AppResponse.from(appService.get(appId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AppResponse create(@Valid @RequestBody AppRequest request) {
        return AppResponse.from(appService.create(request));
    }

    @PutMapping("/{appId}")
    public AppResponse update(@PathVariable String appId, @Valid @RequestBody AppRequest request) {
        return AppResponse.from(appService.update(appId, request));
    }

    @PatchMapping("/{appId}/status")
    public AppResponse setStatus(@PathVariable String appId, @Valid @RequestBody AppStatusRequest request) {
        return AppResponse.from(appService.setActive(appId, request.active()));
    }

    @DeleteMapping("/{appId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String appId) {
        appService.delete(appId);
    }

    @PutMapping(path = "/{appId}/icon", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AppResponse uploadIcon(@PathVariable String appId, @RequestParam("file") MultipartFile file) {
        return AppResponse.from(appService.setIcon(appId, file));
    }

    @DeleteMapping("/{appId}/icon")
    public AppResponse deleteIcon(@PathVariable String appId) {
        return AppResponse.from(appService.removeIcon(appId));
    }

    @GetMapping("/{appId}/icon")
    public ResponseEntity<byte[]> icon(@PathVariable String appId) {
        AppIcon icon = appService.get(appId).getIcon();
        if (icon == null) {
            throw new NotFoundException("Icon for app", appId);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(icon.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)))
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox")
                .body(icon.data());
    }
}
