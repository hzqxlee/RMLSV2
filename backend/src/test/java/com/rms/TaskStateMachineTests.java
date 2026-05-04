package com.rms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Task state machine 集成测试。
 *
 * <p>用 V3 seed 的任务做 fixture:
 *   <ul>
 *     <li>id=1,2 → NEW(等派工)</li>
 *     <li>id=3,4 → DISPATCHED(等到场)</li>
 *     <li>id=5   → ONSITE</li>
 *     <li>id=6   → DIAGNOSED</li>
 *     <li>id=7   → DONE</li>
 *     <li>id=8   → VERIFIED</li>
 *     <li>id=9   → CLOSED(终态)</li>
 *   </ul>
 *
 * <p>白名单:dispatch 只接受 NEW,transition 是单向森林:
 * DISPATCHED → ONSITE → DIAGNOSED → REPAIRING → DONE → VERIFIED → CLOSED。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=false")
@Transactional
class TaskStateMachineTests {

    @Autowired MockMvc mvc;

    private String body(String json) { return json; }

    // ============ DISPATCH ============

    @Test
    void dispatch_newTask_movesToDispatched() throws Exception {
        mvc.perform(post("/tasks/1/dispatch").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"engineerId\":1}")))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/tasks/1"))
                .andExpect(jsonPath("$.data.status").value("DISPATCHED"))
                .andExpect(jsonPath("$.data.primaryEngineerId").value(1));
    }

    @Test
    void dispatch_alreadyDispatched_rejected() throws Exception {
        // task 3 已经是 DISPATCHED,不能再派一次
        mvc.perform(post("/tasks/3/dispatch").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"engineerId\":2}")))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void dispatch_terminalTask_rejected() throws Exception {
        // task 9 已经 CLOSED,不能派工
        mvc.perform(post("/tasks/9/dispatch").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"engineerId\":1}")))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void dispatch_missingEngineerId_rejected() throws Exception {
        mvc.perform(post("/tasks/1/dispatch").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{}")))
                .andExpect(jsonPath("$.code").value(400));
    }

    // ============ TRANSITION ============

    @Test
    void transition_dispatchedToOnsite_legal() throws Exception {
        mvc.perform(post("/tasks/3/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"ONSITE\"}")))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/tasks/3"))
                .andExpect(jsonPath("$.data.status").value("ONSITE"));
    }

    @Test
    void transition_onsiteToDiagnosed_legal() throws Exception {
        mvc.perform(post("/tasks/5/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"DIAGNOSED\"}")))
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void transition_diagnosedToRepairing_legal() throws Exception {
        mvc.perform(post("/tasks/6/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"REPAIRING\"}")))
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void transition_doneToVerified_legal() throws Exception {
        mvc.perform(post("/tasks/7/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"VERIFIED\"}")))
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void transition_verifiedToClosed_legal() throws Exception {
        mvc.perform(post("/tasks/8/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"CLOSED\"}")))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/tasks/8"))
                .andExpect(jsonPath("$.data.status").value("CLOSED"));
    }

    // ============ ILLEGAL TRANSITIONS ============

    @Test
    void transition_skipState_rejected() throws Exception {
        // DISPATCHED 不能直接跳到 DIAGNOSED(应先 ONSITE)
        mvc.perform(post("/tasks/3/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"DIAGNOSED\"}")))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void transition_backwards_rejected() throws Exception {
        // CLOSED 是终态,不能回到 VERIFIED
        mvc.perform(post("/tasks/9/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"VERIFIED\"}")))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void transition_newCannotTransitionDirectly_mustDispatchFirst() throws Exception {
        // NEW → DISPATCHED 是 dispatch 接口的事,不走 transition
        mvc.perform(post("/tasks/1/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"DISPATCHED\"}")))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void transition_invalidStatusName_rejected() throws Exception {
        mvc.perform(post("/tasks/3/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"FOO\"}")))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void transition_nonexistentTask_404() throws Exception {
        mvc.perform(post("/tasks/99999/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"ONSITE\"}")))
                .andExpect(jsonPath("$.code").value(404));
    }

    // ============ FULL HAPPY PATH ============

    @Test
    void fullHappyPath_NEW_to_CLOSED() throws Exception {
        // 1: NEW → DISPATCHED
        mvc.perform(post("/tasks/2/dispatch").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"engineerId\":1}")))
                .andExpect(jsonPath("$.code").value(0));
        // 2: DISPATCHED → ONSITE
        mvc.perform(post("/tasks/2/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"ONSITE\"}")))
                .andExpect(jsonPath("$.code").value(0));
        // 3: ONSITE → DIAGNOSED
        mvc.perform(post("/tasks/2/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"DIAGNOSED\"}")))
                .andExpect(jsonPath("$.code").value(0));
        // 4: DIAGNOSED → REPAIRING
        mvc.perform(post("/tasks/2/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"REPAIRING\"}")))
                .andExpect(jsonPath("$.code").value(0));
        // 5: REPAIRING → DONE
        mvc.perform(post("/tasks/2/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"DONE\"}")))
                .andExpect(jsonPath("$.code").value(0));
        // 6: DONE → VERIFIED
        mvc.perform(post("/tasks/2/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"VERIFIED\"}")))
                .andExpect(jsonPath("$.code").value(0));
        // 7: VERIFIED → CLOSED
        mvc.perform(post("/tasks/2/transition").contentType(MediaType.APPLICATION_JSON)
                        .content(body("{\"toStatus\":\"CLOSED\"}")))
                .andExpect(jsonPath("$.code").value(0));

        mvc.perform(get("/tasks/2"))
                .andExpect(jsonPath("$.data.status").value("CLOSED"));
    }
}
