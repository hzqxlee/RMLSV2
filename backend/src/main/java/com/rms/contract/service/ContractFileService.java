package com.rms.contract.service;

import com.rms.common.BizException;
import com.rms.contract.entity.Contract;
import com.rms.contract.mapper.ContractMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;

/** 已签合同 PDF 上传/下载。本地文件系统存储，生产可切 MinIO。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContractFileService {

    private final ContractMapper contractMapper;

    @Value("${upload.base-dir:./uploads}")
    private String baseDir;

    public String upload(Long contractId, MultipartFile file) {
        Contract c = contractMapper.selectById(contractId);
        if (c == null) throw BizException.of(404, "合同不存在");
        if (file == null || file.isEmpty()) throw BizException.of(400, "文件为空");

        String original = file.getOriginalFilename() == null ? "file.bin" : file.getOriginalFilename();
        String ext = original.contains(".") ? original.substring(original.lastIndexOf('.')) : "";
        if (!ext.equalsIgnoreCase(".pdf")) throw BizException.of(400, "仅支持 PDF");

        String filename = UUID.randomUUID().toString().replace("-", "") + ext;
        Path dir = Paths.get(baseDir, "contracts", String.valueOf(contractId)).toAbsolutePath().normalize();
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(filename);
            file.transferTo(target.toFile());
            String relUrl = "/files/contracts/" + contractId + "/" + filename;
            c.setSignedFileUrl(relUrl);
            contractMapper.updateById(c);
            return relUrl;
        } catch (IOException e) {
            log.error("save contract file failed", e);
            throw BizException.of(500, "文件保存失败: " + e.getMessage());
        }
    }

    public Path resolve(Long contractId, String filename) {
        if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            throw BizException.of(400, "非法文件名");
        }
        Path p = Paths.get(baseDir, "contracts", String.valueOf(contractId), filename).toAbsolutePath().normalize();
        if (!Files.exists(p)) throw BizException.of(404, "文件不存在");
        return p;
    }
}
