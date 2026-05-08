package com.rms.finance.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.BizException;
import com.rms.common.PageResult;
import com.rms.common.R;
import com.rms.customer.entity.Customer;
import com.rms.customer.mapper.CustomerMapper;
import com.rms.finance.entity.Invoice;
import com.rms.finance.entity.Payment;
import com.rms.finance.mapper.InvoiceMapper;
import com.rms.finance.mapper.PaymentMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

@RestController
@RequestMapping("/finance")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF})
public class FinanceController {

    private final InvoiceMapper invoiceMapper;
    private final PaymentMapper paymentMapper;
    private final CustomerMapper customerMapper;
    private final JdbcTemplate jdbc;
    private static final AtomicInteger INV_SEQ = new AtomicInteger(1);

    @Data public static class ReceivableRow {
        private Long customerId;
        private String customerName;
        private BigDecimal totalInvoiced;
        private BigDecimal totalPaid;
        private BigDecimal outstanding;
    }

    @GetMapping("/invoices")
    public R<PageResult<Invoice>> listInvoices(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long customerId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        LambdaQueryWrapper<Invoice> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) qw.eq(Invoice::getStatus, status);
        if (customerId != null) qw.eq(Invoice::getCustomerId, customerId);
        qw.orderByDesc(Invoice::getId);
        Page<Invoice> p = invoiceMapper.selectPage(new Page<>(page, size), qw);
        return R.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    @Transactional
    @PostMapping("/invoices")
    public R<Long> createInvoice(@RequestBody Invoice inv) {
        if (inv.getCustomerId() == null || inv.getAmount() == null) throw BizException.of(400, "客户和金额必填");
        Customer c = customerMapper.selectById(inv.getCustomerId());
        if (c != null) inv.setCustomerName(c.getName());
        if (inv.getTaxRate() == null) inv.setTaxRate(new BigDecimal("6.00"));
        inv.setTaxAmount(inv.getAmount().multiply(inv.getTaxRate()).divide(new BigDecimal(100)).setScale(2, java.math.RoundingMode.HALF_UP));
        inv.setTotalAmount(inv.getAmount().add(inv.getTaxAmount()));
        if (!StringUtils.hasText(inv.getStatus())) inv.setStatus("DRAFT");
        invoiceMapper.insert(inv);
        return R.ok(inv.getId());
    }

    @Transactional
    @PostMapping("/invoices/{id}/issue")
    public R<Void> issueInvoice(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        Invoice inv = invoiceMapper.selectById(id);
        if (inv == null) throw BizException.of(404, "发票不存在");
        if (!"DRAFT".equals(inv.getStatus())) throw BizException.of(400, "Only DRAFT invoices can be issued");
        inv.setStatus("ISSUED");
        inv.setIssuedDate(LocalDate.now());
        // 后端自动生成发票编号: FPyyMM-NNNN
        if (!StringUtils.hasText(inv.getInvoiceNo())) {
            String autoNo = "FP" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyMM"))
                    + "-" + String.format("%04d", INV_SEQ.getAndIncrement());
            inv.setInvoiceNo(autoNo);
        }
        invoiceMapper.updateById(inv);
        return R.ok();
    }

    @GetMapping("/payments")
    public R<PageResult<Payment>> listPayments(
            @RequestParam(required = false) Long customerId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        LambdaQueryWrapper<Payment> qw = new LambdaQueryWrapper<>();
        if (customerId != null) qw.eq(Payment::getCustomerId, customerId);
        qw.orderByDesc(Payment::getId);
        Page<Payment> p = paymentMapper.selectPage(new Page<>(page, size), qw);
        return R.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    @Transactional
    @PostMapping("/payments")
    public R<Long> createPayment(@RequestBody Payment p) {
        if (p.getCustomerId() == null || p.getAmount() == null) throw BizException.of(400, "客户和金额必填");
        Customer c = customerMapper.selectById(p.getCustomerId());
        if (c != null) p.setCustomerName(c.getName());
        if (p.getPaidDate() == null) p.setPaidDate(LocalDate.now());
        paymentMapper.insert(p);
        return R.ok(p.getId());
    }

    @GetMapping("/receivables")
    public R<List<ReceivableRow>> receivables() {
        // 一条 SQL 聚合所有客户的发票开票合计 + 回款合计,避免 N+1(原实现每个客户 2 查)。
        // 用 LEFT JOIN + SUM,保留有开票或有回款的客户;两边都为 0 的客户过滤掉。
        String sql =
                "SELECT c.id AS customer_id, c.name AS customer_name, " +
                        "COALESCE(inv.invoiced, 0) AS invoiced, " +
                        "COALESCE(pay.paid, 0) AS paid " +
                        "FROM customer c " +
                        "LEFT JOIN (SELECT customer_id, SUM(total_amount) AS invoiced " +
                        "           FROM invoice WHERE status = 'ISSUED' GROUP BY customer_id) inv " +
                        "  ON inv.customer_id = c.id " +
                        "LEFT JOIN (SELECT customer_id, SUM(amount) AS paid " +
                        "           FROM payment GROUP BY customer_id) pay " +
                        "  ON pay.customer_id = c.id " +
                        "WHERE COALESCE(inv.invoiced, 0) > 0 OR COALESCE(pay.paid, 0) > 0";
        List<Map<String, Object>> out = jdbc.queryForList(sql);
        List<ReceivableRow> rows = new ArrayList<>(out.size());
        for (Map<String, Object> m : out) {
            BigDecimal invoiced = asBigDecimal(m.get("invoiced"));
            BigDecimal paid = asBigDecimal(m.get("paid"));
            ReceivableRow r = new ReceivableRow();
            r.setCustomerId(((Number) m.get("customer_id")).longValue());
            r.setCustomerName((String) m.get("customer_name"));
            r.setTotalInvoiced(invoiced);
            r.setTotalPaid(paid);
            r.setOutstanding(invoiced.subtract(paid));
            rows.add(r);
        }
        rows.sort(Comparator.comparing(ReceivableRow::getOutstanding).reversed());
        return R.ok(rows);
    }

    private static BigDecimal asBigDecimal(Object o) {
        if (o == null) return BigDecimal.ZERO;
        if (o instanceof BigDecimal bd) return bd;
        if (o instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        return new BigDecimal(o.toString());
    }
}
