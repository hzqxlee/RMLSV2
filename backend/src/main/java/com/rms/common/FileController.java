package com.rms.common;

import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.contract.service.ContractFileService;
import com.rms.task.service.TaskAccessService;
import com.rms.task.service.TaskAttachmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

@RestController
@RequestMapping("/files")
@RequiredArgsConstructor
public class FileController {

    private final ContractFileService contractFileService;
    private final TaskAttachmentService taskAttachmentService;
    private final TaskAccessService taskAccessService;

    @GetMapping("/contracts/{contractId}/{filename:.+}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public ResponseEntity<FileSystemResource> contractFile(
            @PathVariable Long contractId,
            @PathVariable String filename) {
        Path path = contractFileService.resolve(contractId, filename);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build());
        headers.setContentType(MediaType.APPLICATION_PDF);
        return ResponseEntity.ok().headers(headers).body(new FileSystemResource(path.toFile()));
    }

    @GetMapping("/tasks/{taskId}/{filename:.+}")
    @RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
    public ResponseEntity<FileSystemResource> taskFile(
            @PathVariable Long taskId,
            @PathVariable String filename) {
        taskAccessService.requireCanAccess(taskId);
        Path path = taskAttachmentService.resolve(taskId, filename);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(imageType(filename));
        headers.setContentDisposition(ContentDisposition.inline()
                .filename(filename, StandardCharsets.UTF_8)
                .build());
        headers.setCacheControl("public, max-age=86400");
        return ResponseEntity.ok().headers(headers).body(new FileSystemResource(path.toFile()));
    }

    private MediaType imageType(String filename) {
        String lower = filename == null ? "" : filename.toLowerCase();
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (lower.endsWith(".webp")) return MediaType.parseMediaType("image/webp");
        return MediaType.IMAGE_JPEG;
    }
}
