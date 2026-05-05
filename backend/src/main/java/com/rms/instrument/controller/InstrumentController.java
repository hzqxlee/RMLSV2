package com.rms.instrument.controller;

import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.PageResult;
import com.rms.common.R;
import com.rms.instrument.dto.ImportResult;
import com.rms.instrument.dto.InstrumentListVO;
import com.rms.instrument.entity.Instrument;
import com.rms.instrument.service.InstrumentExcelService;
import com.rms.instrument.service.InstrumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@RestController
@RequestMapping("/instruments")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class InstrumentController {

    private final InstrumentService service;
    private final InstrumentExcelService excelService;

    @GetMapping
    public R<PageResult<InstrumentListVO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long siteId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return R.ok(service.page(keyword, brand, category, customerId, siteId, page, size));
    }

    @GetMapping("/{id}")
    public R<Instrument> detail(@PathVariable Long id) {
        return R.ok(service.getById(id));
    }

    @GetMapping("/by-qr/{qrCode}")
    public R<Instrument> byQrCode(@PathVariable String qrCode) {
        return R.ok(service.getByQrCode(qrCode));
    }

    @PostMapping
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Long> create(@RequestBody Instrument instrument) {
        return R.ok(service.create(instrument));
    }

    @PutMapping("/{id}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> update(@PathVariable Long id, @RequestBody Instrument instrument) {
        service.update(id, instrument);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.ok();
    }

    @PostMapping("/{id}/mark-qr-printed")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Void> markQrPrinted(@PathVariable Long id) {
        service.markQrPrinted(id);
        return R.ok();
    }

    @PostMapping("/batch-mark-qr-printed")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<Integer> markQrPrintedBatch(@RequestBody java.util.Map<String, java.util.List<Long>> body) {
        return R.ok(service.markQrPrintedBatch(body.get("ids")));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long siteId) {
        byte[] bytes = excelService.exportExcel(keyword, brand, category, customerId, siteId);
        String filename = "仪器列表-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".xlsx";
        return excelResponse(bytes, filename);
    }

    @GetMapping("/import-template")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public ResponseEntity<byte[]> importTemplate() {
        byte[] bytes = excelService.generateImportTemplate();
        return excelResponse(bytes, "仪器导入模板.xlsx");
    }

    @PostMapping("/import")
    @RequireRole({Roles.BOSS, Roles.STAFF})
    public R<ImportResult> importExcel(@RequestPart("file") MultipartFile file,
                                       @RequestParam(required = false) Long customerId) {
        return R.ok(excelService.importFromExcel(file, customerId));
    }

    private ResponseEntity<byte[]> excelResponse(byte[] bytes, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8).build());
        headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        headers.setContentLength(bytes.length);
        return ResponseEntity.ok().headers(headers).body(bytes);
    }
}
