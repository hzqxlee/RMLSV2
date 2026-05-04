package com.rms.task.service;

import com.rms.common.BizException;
import com.rms.task.entity.ServiceTask;
import com.rms.task.mapper.ServiceTaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.UUID;

/**
 * 服务任务附件(照片 / 签字 / 其它)。文件存 {upload.base-dir}/tasks/{taskId}/,
 * 返回相对 URL /files/tasks/{taskId}/{filename},由 /api/files/** 下载端点提供。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TaskAttachmentService {

    private static final Set<String> ALLOWED_EXT = Set.of(".jpg", ".jpeg", ".png", ".webp");
    private static final long MAX_SIZE = 20L * 1024 * 1024; // 20MB

    private final ServiceTaskMapper taskMapper;

    @Value("${upload.base-dir:./uploads}")
    private String baseDir;

    public String upload(Long taskId, String category, MultipartFile file) {
        ServiceTask t = taskMapper.selectById(taskId);
        if (t == null) throw BizException.of(404, "任务不存在");
        if (file == null || file.isEmpty()) throw BizException.of(400, "文件为空");
        if (file.getSize() > MAX_SIZE) throw BizException.of(400, "单文件不得超过 20MB");

        String original = file.getOriginalFilename() == null ? "img.jpg" : file.getOriginalFilename();
        String ext = original.contains(".") ? original.substring(original.lastIndexOf('.')).toLowerCase() : ".jpg";
        if (!ALLOWED_EXT.contains(ext)) throw BizException.of(400, "仅支持 jpg/png/webp");

        String safeCategory = category == null ? "other" : category.toLowerCase().replaceAll("[^a-z0-9_-]", "");
        if (safeCategory.isEmpty()) safeCategory = "other";

        String filename = safeCategory + "-" + UUID.randomUUID().toString().replace("-", "") + ext;
        Path dir = Paths.get(baseDir, "tasks", String.valueOf(taskId)).toAbsolutePath().normalize();
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(filename);
            file.transferTo(target.toFile());
            String relUrl = "/files/tasks/" + taskId + "/" + filename;
            log.info("task attachment saved: taskId={}, category={}, url={}", taskId, safeCategory, relUrl);
            return relUrl;
        } catch (IOException e) {
            log.error("save task file failed", e);
            throw BizException.of(500, "文件保存失败: " + e.getMessage());
        }
    }

    public Path resolve(Long taskId, String filename) {
        if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            throw BizException.of(400, "非法文件名");
        }
        Path p = Paths.get(baseDir, "tasks", String.valueOf(taskId), filename).toAbsolutePath().normalize();
        if (!Files.exists(p)) throw BizException.of(404, "文件不存在");
        return p;
    }
}
