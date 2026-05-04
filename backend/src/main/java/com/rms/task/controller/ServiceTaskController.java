package com.rms.task.controller;

import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.PageResult;
import com.rms.common.R;
import com.rms.task.dto.TaskListVO;
import com.rms.task.entity.ServiceTask;
import com.rms.task.service.ServiceTaskService;
import com.rms.task.service.TaskAttachmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/tasks")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class ServiceTaskController {

    private final ServiceTaskService service;
    private final TaskAttachmentService attachmentService;

    @GetMapping
    public R<PageResult<TaskListVO>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long engineerId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return R.ok(service.page(status, type, keyword, customerId, engineerId, page, size));
    }

    @GetMapping("/kanban")
    public R<Map<String, List<TaskListVO>>> kanban() {
        return R.ok(service.kanban());
    }

    @GetMapping("/{id}")
    public R<TaskListVO> detail(@PathVariable Long id) {
        return R.ok(service.getDetail(id));
    }

    @PostMapping
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> create(@RequestBody ServiceTask task) {
        return R.ok(service.create(task));
    }

    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @RequestBody ServiceTask patch) {
        service.update(id, patch);
        return R.ok();
    }

    @PostMapping("/{id}/dispatch")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> dispatch(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Object raw = body == null ? null : body.get("engineerId");
        if (raw == null) throw com.rms.common.BizException.of(400, "engineerId 不能为空");
        Long engineerId;
        try {
            engineerId = Long.valueOf(raw.toString());
        } catch (NumberFormatException e) {
            throw com.rms.common.BizException.of(400, "engineerId 必须是数字");
        }
        service.dispatch(id, engineerId);
        return R.ok();
    }

    @PostMapping("/{id}/transition")
    public R<Void> transition(@PathVariable Long id, @RequestBody Map<String, String> body) {
        service.transition(id, body.get("toStatus"));
        return R.ok();
    }

    /** 上传任务附件(现场照片 / 客户签字 PNG 等)。返回相对 URL 如 /files/tasks/{id}/xxx.png。 */
    @PostMapping("/{id}/attachments")
    public R<String> uploadAttachment(
            @PathVariable Long id,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false, defaultValue = "photo") String category) {
        return R.ok(attachmentService.upload(id, category, file));
    }

    /** 下载任务附件。URL 形如 /tasks/{id}/files/{filename}。 */
    @GetMapping("/{id}/files/{filename}")
    public ResponseEntity<FileSystemResource> downloadAttachment(
            @PathVariable Long id, @PathVariable String filename) {
        Path p = attachmentService.resolve(id, filename);
        HttpHeaders h = new HttpHeaders();
        String lower = filename.toLowerCase();
        if (lower.endsWith(".png")) h.setContentType(MediaType.IMAGE_PNG);
        else if (lower.endsWith(".webp")) h.setContentType(MediaType.parseMediaType("image/webp"));
        else h.setContentType(MediaType.IMAGE_JPEG);
        h.setCacheControl("public, max-age=86400");
        return ResponseEntity.ok().headers(h).body(new FileSystemResource(p.toFile()));
    }
}
