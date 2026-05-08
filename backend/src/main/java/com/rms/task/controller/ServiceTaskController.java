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

import com.rms.cost.entity.TaskTimesheet;
import com.rms.cost.mapper.TimesheetMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/tasks")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class ServiceTaskController {

    private final ServiceTaskService service;
    private final TaskAttachmentService attachmentService;
    private final TimesheetMapper timesheetMapper;

    @GetMapping
    public R<PageResult<TaskListVO>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long engineerId,
            @RequestParam(required = false) Long instrumentId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return R.ok(service.page(status, type, keyword, customerId, engineerId, instrumentId, from, to, page, size));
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

    @PostMapping("/{id}/cancel")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> cancel(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String reason = body == null ? "" : body.getOrDefault("reason", "");
        service.cancel(id, reason);
        return R.ok();
    }

    @PostMapping("/{id}/checkin")
    public R<Void> checkin(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String eventType = (String) body.get("eventType");
        if (eventType == null || eventType.isBlank()) throw com.rms.common.BizException.of(400, "eventType 不能为空");
        BigDecimal lng = body.get("lng") != null ? new BigDecimal(body.get("lng").toString()) : null;
        BigDecimal lat = body.get("lat") != null ? new BigDecimal(body.get("lat").toString()) : null;
        BigDecimal accuracy = body.get("accuracyMeters") != null ? new BigDecimal(body.get("accuracyMeters").toString()) : null;
        String photoUrl = (String) body.get("photoUrl");
        String note = (String) body.get("note");
        service.checkin(id, eventType, lng, lat, accuracy, photoUrl, note);
        return R.ok();
    }

    @GetMapping("/{id}/checkins")
    public R<List<TaskTimesheet>> checkins(@PathVariable Long id) {
        service.assertCanAccessTask(id);
        return R.ok(timesheetMapper.selectList(
                new LambdaQueryWrapper<TaskTimesheet>()
                        .eq(TaskTimesheet::getTaskId, id)
                        .orderByAsc(TaskTimesheet::getEventTime)));
    }

    /** 上传任务附件(现场照片 / 客户签字 PNG 等)。返回相对 URL 如 /files/tasks/{id}/xxx.png。 */
    @PostMapping("/{id}/attachments")
    public R<String> uploadAttachment(
            @PathVariable Long id,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false, defaultValue = "photo") String category) {
        service.assertCanAccessTask(id);
        return R.ok(attachmentService.upload(id, category, file));
    }

    /** 下载任务附件。URL 形如 /tasks/{id}/files/{filename}。 */
    @GetMapping("/{id}/files/{filename}")
    public ResponseEntity<FileSystemResource> downloadAttachment(
            @PathVariable Long id, @PathVariable String filename) {
        service.assertCanAccessTask(id);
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
