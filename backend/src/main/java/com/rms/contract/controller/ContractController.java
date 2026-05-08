package com.rms.contract.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.common.R;
import com.rms.contract.entity.Contract;
import com.rms.contract.entity.ContractInstrument;
import com.rms.contract.mapper.ContractInstrumentMapper;
import com.rms.contract.service.ContractDocService;
import com.rms.contract.service.ContractFileService;
import com.rms.contract.service.ContractInstrumentExcelService;
import com.rms.contract.service.ContractService;
import com.rms.cost.service.ContractLedgerService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/contracts")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class ContractController {

    private final ContractService service;
    private final ContractFileService fileService;
    private final ContractDocService docService;
    private final ContractInstrumentMapper contractInstrumentMapper;
    private final ContractInstrumentExcelService instrumentExcelService;
    private final ContractLedgerService ledgerService;

    @GetMapping
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<PageResult<Contract>> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return R.ok(service.page(type, status, customerId, keyword, page, size));
    }

    @GetMapping("/{id}/ledger")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<ContractLedgerService.ContractLedgerVO> ledger(@PathVariable Long id) {
        return R.ok(ledgerService.getLedger(id));
    }

    @GetMapping("/{id}")
    public R<Contract> detail(@PathVariable Long id) {
        Contract c = service.getById(id);
        // 工程师看不到金额/付款条款/签字件路径
        if (com.rms.auth.AuthContext.isEngineerOnly()) {
            c.setAmount(null);
            c.setPaymentTerms(null);
            c.setSignedFileUrl(null);
        }
        return R.ok(c);
    }

    /** 合同覆盖的仪器清单（含检查/PM 频率、配件政策等合同条款）。 */
    @GetMapping("/{id}/instruments")
    public R<List<Map<String, Object>>> instruments(@PathVariable Long id) {
        return R.ok(com.rms.common.MapUtils.toCamelKeys(contractInstrumentMapper.listWithInstrument(id)));
    }

    @PostMapping
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> create(@RequestBody Contract contract) {
        return R.ok(service.create(contract));
    }

    @PutMapping("/{id}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> update(@PathVariable Long id, @RequestBody Contract patch) {
        service.update(id, patch);
        return R.ok();
    }

    /** 为合同添加覆盖仪器 + 服务条款。 */
    @PostMapping("/{id}/instruments")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> addInstrument(@PathVariable Long id, @RequestBody ContractInstrument body) {
        if (body.getInstrumentId() == null) throw BizException.of(400, "请选择仪器");
        // 保护：路径参数优先，请求体里的 contractId 忽略
        body.setId(null);
        body.setContractId(id);
        // 同合同内同仪器不得重复绑定
        Long existing = contractInstrumentMapper.selectCount(
                new LambdaQueryWrapper<ContractInstrument>()
                        .eq(ContractInstrument::getContractId, id)
                        .eq(ContractInstrument::getInstrumentId, body.getInstrumentId()));
        if (existing != null && existing > 0) throw BizException.of(400, "该仪器已在本合同中");
        contractInstrumentMapper.insert(body);
        return R.ok(body.getId());
    }

    /** 批量添加覆盖仪器（默认条款：巡检2次/年，PM1次/年，全包）。 */
    @PostMapping("/{id}/instruments/batch")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Map<String, Object>> batchAddInstruments(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<Number> ids = (List<Number>) body.get("instrumentIds");
        if (ids == null || ids.isEmpty()) throw BizException.of(400, "请选择仪器");

        int added = 0;
        int skipped = 0;
        for (Number n : ids) {
            Long instrumentId = n.longValue();
            // 检查是否已绑定
            Long existing = contractInstrumentMapper.selectCount(
                    new LambdaQueryWrapper<ContractInstrument>()
                            .eq(ContractInstrument::getContractId, id)
                            .eq(ContractInstrument::getInstrumentId, instrumentId));
            if (existing != null && existing > 0) { skipped++; continue; }

            ContractInstrument ci = new ContractInstrument();
            ci.setContractId(id);
            ci.setInstrumentId(instrumentId);
            ci.setInspectionFreq(2);
            ci.setInspectionReq("Quarterly inspection");
            ci.setPmFreq(1);
            ci.setPmReq("Annual preventive maintenance");
            ci.setPartsPolicy("FULL");
            contractInstrumentMapper.insert(ci);
            added++;
        }
        return R.ok(Map.of("added", added, "skipped", skipped));
    }

    /** 更新合同-仪器关系的服务条款（不允许换仪器）。 */
    @PutMapping("/{id}/instruments/{ciId}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> updateInstrument(@PathVariable Long id, @PathVariable Long ciId, @RequestBody ContractInstrument patch) {
        ContractInstrument old = contractInstrumentMapper.selectById(ciId);
        if (old == null || !id.equals(old.getContractId())) throw BizException.of(404, "关系不存在");
        if (patch.getInspectionFreq() != null) old.setInspectionFreq(patch.getInspectionFreq());
        if (patch.getInspectionReq() != null) old.setInspectionReq(patch.getInspectionReq());
        if (patch.getInspection2Freq() != null) old.setInspection2Freq(patch.getInspection2Freq());
        if (patch.getInspection2Req() != null) old.setInspection2Req(patch.getInspection2Req());
        if (patch.getPmFreq() != null) old.setPmFreq(patch.getPmFreq());
        if (patch.getPmReq() != null) old.setPmReq(patch.getPmReq());
        if (patch.getPartsPolicy() != null) old.setPartsPolicy(patch.getPartsPolicy());
        if (patch.getPartsLimitAmount() != null) old.setPartsLimitAmount(patch.getPartsLimitAmount());
        if (patch.getRemark() != null) old.setRemark(patch.getRemark());
        contractInstrumentMapper.updateById(old);
        return R.ok();
    }

    /** 从合同中移除仪器。 */
    @DeleteMapping("/{id}/instruments/{ciId}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> removeInstrument(@PathVariable Long id, @PathVariable Long ciId) {
        ContractInstrument old = contractInstrumentMapper.selectById(ciId);
        if (old == null || !id.equals(old.getContractId())) throw BizException.of(404, "关系不存在");
        contractInstrumentMapper.deleteById(ciId);
        return R.ok();
    }

    /** 导出合同覆盖仪器为 Excel。 */
    @GetMapping("/{id}/instruments/export")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public ResponseEntity<byte[]> exportInstruments(@PathVariable Long id) {
        byte[] bytes = instrumentExcelService.exportInstruments(id);
        String filename = "合同覆盖仪器-" + id + ".xlsx";
        return excelResponse(bytes, filename);
    }

    /** 下载覆盖仪器导入模板。 */
    @GetMapping("/{id}/instruments/import-template")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public ResponseEntity<byte[]> importTemplate() {
        byte[] bytes = instrumentExcelService.generateImportTemplate();
        return excelResponse(bytes, "覆盖仪器导入模板.xlsx");
    }

    /** 从 Excel 批量导入覆盖仪器。 */
    @PostMapping("/{id}/instruments/import")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Map<String, Object>> importInstruments(@PathVariable Long id,
                                                     @RequestPart("file") MultipartFile file) {
        Contract c = service.getById(id);
        if (c == null) throw BizException.of(404, "合同不存在");
        try {
            return R.ok(instrumentExcelService.importInstruments(id, file.getBytes(), c.getCustomerId()));
        } catch (IOException e) {
            throw BizException.of(400, "文件读取失败");
        }
    }

    @PostMapping("/{id}/approve")
    @RequireRole({Roles.BOSS})
    public R<Void> approve(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        var me = com.rms.auth.AuthContext.current();
        Long approverId = me != null ? me.id() : 1L;
        service.approve(id, approverId);
        return R.ok();
    }

    @PostMapping("/{id}/terminate")
    @RequireRole({Roles.BOSS})
    public R<Void> terminate(@PathVariable Long id, @RequestBody Map<String, String> body) {
        service.terminate(id, body.getOrDefault("reason", ""));
        return R.ok();
    }

    /** 老板驳回待审批合同:状态回退到 DRAFT,驳回原因追加到 remark。后勤改完再提审。 */
    @PostMapping("/{id}/reject")
    @RequireRole({Roles.BOSS})
    public R<Void> reject(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String reason = body == null ? "" : body.getOrDefault("reason", "");
        service.reject(id, reason);
        return R.ok();
    }

    /** 重新生成维保计划（删除未执行计划后重新铺排）。 */
    @PostMapping("/{id}/regenerate-plans")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> regeneratePlans(@PathVariable Long id) {
        service.regeneratePlans(id);
        return R.ok();
    }

    /** 上传已签合同 PDF 扫描件。 */
    @PostMapping("/{id}/upload-signed")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<String> uploadSigned(@PathVariable Long id, @RequestPart("file") MultipartFile file) {
        return R.ok(fileService.upload(id, file));
    }

    /** 下载已签合同附件。仅 STAFF/BOSS 可下，工程师不涉及合同附件。 */
    @GetMapping("/{id}/signed-file/{filename}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public ResponseEntity<FileSystemResource> downloadSigned(@PathVariable Long id, @PathVariable String filename) {
        Path p = fileService.resolve(id, filename);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(org.springframework.http.ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8).build());
        headers.setContentType(MediaType.APPLICATION_PDF);
        return ResponseEntity.ok().headers(headers).body(new FileSystemResource(p.toFile()));
    }

    /** 生成合同初稿 Word。body 是未落库的表单数据（新建弹窗用）或已有合同实体。 */
    @PostMapping("/draft-docx")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public ResponseEntity<byte[]> draftDocx(@RequestBody Contract contract) {
        byte[] bytes = docService.generateDraftDocx(contract);
        return docResponse(bytes, "contract-draft-" + System.currentTimeMillis() + ".docx");
    }

    /** 按已有合同 id 生成初稿 Word（从 DB 拉数据）。 */
    @GetMapping("/{id}/draft-docx")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public ResponseEntity<byte[]> draftDocxById(@PathVariable Long id) {
        Contract c = service.getById(id);
        byte[] bytes = docService.generateDraftDocx(c);
        String name = (c.getContractNo() != null ? c.getContractNo() : "contract-" + id) + "-draft.docx";
        return docResponse(bytes, name);
    }

    private ResponseEntity<byte[]> docResponse(byte[] bytes, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(org.springframework.http.ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8).build());
        headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
        headers.setContentLength(bytes.length);
        return ResponseEntity.ok().headers(headers).body(bytes);
    }

    private ResponseEntity<byte[]> excelResponse(byte[] bytes, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(org.springframework.http.ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8).build());
        headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        headers.setContentLength(bytes.length);
        return ResponseEntity.ok().headers(headers).body(bytes);
    }
}
