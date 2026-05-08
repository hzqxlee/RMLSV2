package com.rms;

import com.rms.ai.AiGatewayClient;
import com.rms.report.entity.TaskReport;
import com.rms.report.mapper.TaskReportMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=false")
class ReportDocApiTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    TaskReportMapper reportMapper;

    @MockBean
    AiGatewayClient ai;

    @Test
    void reportCanBeDownloadedAsDocx() throws Exception {
        TaskReport report = new TaskReport();
        report.setTaskId(1L);
        report.setReportType("REPAIR");
        report.setTitle("维修服务报告测试");
        report.setContentMd("""
                # 维修服务报告测试

                ## 一、服务概况
                - 到场检查
                - 更换配件

                ## 二、结果
                设备恢复正常。
                """);
        report.setVersion(1);
        report.setGeneratedAt(LocalDateTime.now());
        reportMapper.insert(report);

        mvc.perform(get("/reports/" + report.getId() + "/docx"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(".docx")))
                .andExpect(result -> {
                    byte[] body = result.getResponse().getContentAsByteArray();
                    assertTrue(body.length > 1000);
                    assertEquals('P', body[0]);
                    assertEquals('K', body[1]);
                });
    }

    @Test
    void reportCanBeEditedAndMarkedSent() throws Exception {
        TaskReport report = newReport();
        reportMapper.insert(report);

        String updateBody = """
                {
                  "title": "人工修订后的服务报告",
                  "contentMd": "# 人工修订后的服务报告\\n\\n设备已完成校验。"
                }
                """;
        mvc.perform(put("/reports/" + report.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.title").value("人工修订后的服务报告"));

        TaskReport edited = reportMapper.selectById(report.getId());
        assertEquals("人工修订后的服务报告", edited.getTitle());
        assertNotNull(edited.getEditedAt());

        mvc.perform(post("/reports/" + report.getId() + "/mark-sent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        TaskReport sent = reportMapper.selectById(report.getId());
        assertNotNull(sent.getSentAt());
    }

    @Test
    void knowledgeSearchAndReportGenerationUseRagContext() throws Exception {
        mvc.perform(get("/knowledge/search")
                        .param("taskId", "1")
                        .param("limit", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].title", containsString("HP6890")));

        when(ai.reportTask(anyString())).thenAnswer(invocation -> {
            String prompt = invocation.getArgument(0);
            assertTrue(prompt.contains("相关知识库"));
            assertTrue(prompt.contains("HP6890"));
            return Map.of("data", Map.of(
                    "title", "RAG 服务报告",
                    "sections", List.of(Map.of("heading", "一、服务概况", "content", "结合知识库完成分析。")),
                    "tokens", 42,
                    "latencyMs", 7));
        });

        mvc.perform(post("/reports/task/1/generate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.title").value("RAG 服务报告"))
                .andExpect(jsonPath("$.data.contentMd", containsString("参考知识库")));
    }

    private TaskReport newReport() {
        TaskReport report = new TaskReport();
        report.setTaskId(1L);
        report.setReportType("REPAIR");
        report.setTitle("维修服务报告测试");
        report.setContentMd("""
                # 维修服务报告测试

                ## 一、服务概况
                - 到场检查
                - 更换配件

                ## 二、结果
                设备恢复正常。
                """);
        report.setVersion(1);
        report.setGeneratedAt(LocalDateTime.now());
        return report;
    }
}
