package com.rms.coverage;

import com.rms.auth.RequireRole;
import com.rms.auth.Roles;
import com.rms.common.R;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/coverage")
@RequiredArgsConstructor
@RequireRole({Roles.BOSS, Roles.STAFF, Roles.ENGINEER})
public class CoverageController {

    private final CoverageService coverageService;

    /** 查仪器当前是否处于 AMC 保内 / 质保期内，用于建单前显示免费/自费提示。 */
    @GetMapping("/check")
    public R<CoverageService.CoverageResult> check(@RequestParam Long instrumentId) {
        return R.ok(coverageService.check(instrumentId));
    }
}
