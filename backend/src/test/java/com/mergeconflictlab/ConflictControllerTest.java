package com.mergeconflictlab;

import com.mergeconflictlab.controller.ConflictController;
import com.mergeconflictlab.dto.ApiMessageResponse;
import com.mergeconflictlab.dto.ConflictFileResponse;
import com.mergeconflictlab.dto.ConflictSessionResponse;
import com.mergeconflictlab.exception.ConflictDetectionException;
import com.mergeconflictlab.exception.ResourceNotFoundException;
import com.mergeconflictlab.service.ConflictDetectionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ConflictController.class)
class ConflictControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ConflictDetectionService conflictDetectionService;

    @Test
    void shouldDetectConflictsAndNeverExposeInternalWorkspacePath() throws Exception {
        ConflictSessionResponse session = sampleSession(10L, "CONFLICTS_DETECTED");
        given(conflictDetectionService.detectConflicts(any())).willReturn(session);

        mockMvc.perform(post("/api/conflicts/detect")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"repositoryId\":1,\"targetBranch\":\"main\",\"sourceBranch\":\"feature/auth\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.sessionStatus").value("CONFLICTS_DETECTED"))
                .andExpect(jsonPath("$.conflictCount").value(1))
                .andExpect(jsonPath("$.workspaceActive").value(true))
                .andExpect(jsonPath("$.files[0].relativePath").value("src/Auth.java"))
                .andExpect(jsonPath("$.files[0].conflictType").value("CONTENT"))
                .andExpect(jsonPath("$.files[0].resolutionStatus").value("UNRESOLVED"))
                .andExpect(content().string(not(containsString("workspaceLocation"))));
    }

    @Test
    void shouldReturnBadRequestWhenBranchesInvalidOrSame() throws Exception {
        given(conflictDetectionService.detectConflicts(any()))
                .willThrow(new ConflictDetectionException("Target branch and source branch must be different."));

        mockMvc.perform(post("/api/conflicts/detect")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"repositoryId\":1,\"targetBranch\":\"main\",\"sourceBranch\":\"main\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Conflict Detection Error"));
    }

    @Test
    void shouldListGetFilesAndDeleteSession() throws Exception {
        ConflictSessionResponse session = sampleSession(10L, "CONFLICTS_DETECTED");
        ConflictFileResponse file = session.files().get(0);

        given(conflictDetectionService.listSessions(null)).willReturn(List.of(session));
        given(conflictDetectionService.getSession(10L)).willReturn(session);
        given(conflictDetectionService.getSessionFiles(10L)).willReturn(List.of(file));
        given(conflictDetectionService.getSessionFile(10L, 50L)).willReturn(file);
        given(conflictDetectionService.getSession(999L))
                .willThrow(new ResourceNotFoundException("Conflict session not found with id: 999"));
        given(conflictDetectionService.deleteSession(10L))
                .willReturn(new ApiMessageResponse("Conflict session deleted.", 10L));

        mockMvc.perform(get("/api/conflicts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/conflicts/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repositoryName").value("Demo Repo"));

        mockMvc.perform(get("/api/conflicts/10/files"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].relativePath").value("src/Auth.java"));

        mockMvc.perform(get("/api/conflicts/10/files/50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(50));

        mockMvc.perform(get("/api/conflicts/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(delete("/api/conflicts/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10));
    }

    private ConflictSessionResponse sampleSession(Long sessionId, String status) {
        ConflictFileResponse file = new ConflictFileResponse(
                50L,
                sessionId,
                "src/Auth.java",
                "CONTENT",
                "UNRESOLVED"
        );
        return new ConflictSessionResponse(
                sessionId,
                1L,
                "Demo Repo",
                "main",
                "feature/auth",
                status,
                "Detected 1 conflicted file(s).",
                1,
                true,
                LocalDateTime.now(),
                List.of(file)
        );
    }
}
