package com.rms.common;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public ResponseEntity<R<?>> handleBiz(BizException ex) {
        log.warn("biz error: {}", ex.getMessage());
        return ResponseEntity.ok(R.fail(ex.getCode(), ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<R<?>> handleValidation(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity.ok(R.fail(400, msg));
    }

    /** 路径变量/查询参数类型转换失败（比如 "undefined" 传给 Long）—— 不记整个栈，4xx 回去。 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<R<?>> handleArgType(MethodArgumentTypeMismatchException ex, HttpServletRequest req) {
        log.warn("bad path/query arg: {} {} — param '{}' got \"{}\"",
                req.getMethod(), req.getRequestURI(), ex.getName(), ex.getValue());
        return ResponseEntity.ok(R.fail(400, "参数 " + ex.getName() + " 非法：" + ex.getValue()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<R<?>> handleAny(Exception ex, HttpServletRequest req) {
        log.error("unhandled exception at {} {}", req.getMethod(), req.getRequestURI(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(R.fail(500, ex.getMessage()));
    }
}
