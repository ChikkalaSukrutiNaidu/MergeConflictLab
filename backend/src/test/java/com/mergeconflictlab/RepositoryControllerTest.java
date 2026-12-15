package com.mergeconflictlab;

import com.mergeconflictlab.controller.RepositoryController;
import com.mergeconflictlab.dto.ApiMessageResponse;
import com.mergeconflictlab.dto.RepositoryResponse;
import com.mergeconflictlab.exception.DuplicateRepositoryException;
import com.mergeconflictlab.exception.GitCommandException;
import com.mergeconflictlab.exception.InvalidRepositoryException;
import com.mergeconflictlab.exception.ResourceNotFoundException;
import com.mergeconflictlab.service.RepositoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RepositoryController.class)
class RepositoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RepositoryService repositoryService;

    @Test
    void shouldRegisterRepository() throws Exception {
        RepositoryResponse created = sampleResponse(1L, "My Java Project", "main", "CLEAN");
        given(repositoryService.registerRepository(any())).willReturn(created);

        mockMvc.perform(post("/api/repositories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"My Java Project\",\"localPath\":\"C:\\\\Repos\\\\MyJavaProject\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("My Java Project"))
                .andExpect(jsonPath("$.currentBranch").value("main"));
    }

    @Test
    void shouldReturnBadRequestOnInvalidRepository() throws Exception {
        given(repositoryService.registerRepository(any()))
                .willThrow(new InvalidRepositoryException("The selected directory is not a Git repository."));

        mockMvc.perform(post("/api/repositories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bad\",\"localPath\":\"C:\\\\Temp\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Invalid Repository"));
    }

    @Test
    void shouldReturnConflictOnDuplicateRepository() throws Exception {
        given(repositoryService.registerRepository(any()))
                .willThrow(new DuplicateRepositoryException("Repository is already registered."));

        mockMvc.perform(post("/api/repositories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Dup\",\"localPath\":\"C:\\\\Repos\\\\Dup\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void shouldListRepositories() throws Exception {
        given(repositoryService.listRepositories()).willReturn(List.of(
                sampleResponse(1L, "Repo One", "main", "CLEAN"),
                sampleResponse(2L, "Repo Two", "develop", "MODIFIED")
        ));

        mockMvc.perform(get("/api/repositories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Repo One"))
                .andExpect(jsonPath("$[1].status").value("MODIFIED"));
    }

    @Test
    void shouldReturnRepositoryDetailsAndNotFound() throws Exception {
        given(repositoryService.getRepository(1L))
                .willReturn(sampleResponse(1L, "Repo One", "main", "CLEAN"));
        given(repositoryService.getRepository(99L))
                .willThrow(new ResourceNotFoundException("Repository not found with id: 99"));

        mockMvc.perform(get("/api/repositories/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.localBranches[0]").value("main"));

        mockMvc.perform(get("/api/repositories/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldRefreshAndDeleteRepository() throws Exception {
        given(repositoryService.refreshRepository(1L))
                .willReturn(sampleResponse(1L, "Repo One", "feature/api", "MODIFIED"));
        given(repositoryService.deleteRepository(1L))
                .willReturn(new ApiMessageResponse("Repository registration removed.", 1L));

        mockMvc.perform(post("/api/repositories/1/refresh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentBranch").value("feature/api"))
                .andExpect(jsonPath("$.status").value("MODIFIED"));

        mockMvc.perform(delete("/api/repositories/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void shouldReturnServiceUnavailableOnGitFailure() throws Exception {
        given(repositoryService.refreshRepository(1L))
                .willThrow(new GitCommandException("Git CLI is not installed.", HttpStatus.SERVICE_UNAVAILABLE));

        mockMvc.perform(post("/api/repositories/1/refresh"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("Git Command Error"));
    }

    private RepositoryResponse sampleResponse(Long id, String name, String branch, String status) {
        LocalDateTime now = LocalDateTime.now();
        return new RepositoryResponse(
                id,
                name,
                "C:\\Repos\\" + name.replace(" ", ""),
                branch,
                status,
                List.of("main", branch),
                "MODIFIED".equals(status) ? List.of(" M App.java") : List.of(),
                now,
                now
        );
    }
}
