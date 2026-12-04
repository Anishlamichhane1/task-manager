package com.anish.taskmanager;

import com.anish.taskmanager.repository.TaskRepository;
import com.anish.taskmanager.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests through the real HTTP layer, security filter and database (H2).
 * The clock is pinned to 2027-01-10 so "overdue" and "this week" are predictable.
 */
@SpringBootTest(properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureMockMvc
class TaskControllerTest {

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock clock() {
            return Clock.fixed(Instant.parse("2027-01-10T12:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository userRepository;
    @Autowired TaskRepository taskRepository;

    String token;

    @BeforeEach
    void setUp() throws Exception {
        taskRepository.deleteAll();
        userRepository.deleteAll();
        token = register("anish@example.com");
    }

    private String register(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Test\",\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }

    private long createTask(String tok, String jsonBody) throws Exception {
        String body = mvc.perform(post("/api/tasks").header("Authorization", "Bearer " + tok)
                        .contentType(MediaType.APPLICATION_JSON).content(jsonBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    @Test
    void createReadUpdateDelete() throws Exception {
        long id = createTask(token, """
                {"title":"Write README","dueDate":"2027-01-12","priority":"HIGH"}
                """);

        mvc.perform(get("/api/tasks/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Write README"))
                .andExpect(jsonPath("$.status").value("TODO"))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.overdue").value(false));

        mvc.perform(put("/api/tasks/" + id).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Write README","dueDate":"2027-01-12","priority":"HIGH","status":"DONE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"));

        mvc.perform(delete("/api/tasks/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/tasks/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void blankTitleIsRejected() throws Exception {
        mvc.perform(post("/api/tasks").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void usersCannotSeeEachOthersTasks() throws Exception {
        long mine = createTask(token, "{\"title\":\"Mine\"}");
        String otherToken = register("other@example.com");

        mvc.perform(get("/api/tasks").header("Authorization", "Bearer " + otherToken))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/tasks/" + mine).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/tasks/" + mine).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void overdueAndDueThisWeekFilters() throws Exception {
        createTask(token, "{\"title\":\"Late\",\"dueDate\":\"2027-01-05\"}");
        createTask(token, "{\"title\":\"Late but done\",\"dueDate\":\"2027-01-05\",\"status\":\"DONE\"}");
        createTask(token, "{\"title\":\"Soon\",\"dueDate\":\"2027-01-14\"}");
        createTask(token, "{\"title\":\"Later\",\"dueDate\":\"2027-02-01\"}");
        createTask(token, "{\"title\":\"No deadline\"}");

        mvc.perform(get("/api/tasks?filter=OVERDUE").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Late"))
                .andExpect(jsonPath("$[0].overdue").value(true));

        mvc.perform(get("/api/tasks?filter=DUE_THIS_WEEK").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Soon"));

        mvc.perform(get("/api/tasks/summary").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.todo").value(4))
                .andExpect(jsonPath("$.done").value(1))
                .andExpect(jsonPath("$.overdue").value(1));
    }

    @Test
    void defaultSortIsByDeadlineWithNoDeadlineLast() throws Exception {
        createTask(token, "{\"title\":\"No deadline\"}");
        createTask(token, "{\"title\":\"Feb\",\"dueDate\":\"2027-02-01\"}");
        createTask(token, "{\"title\":\"Jan\",\"dueDate\":\"2027-01-15\"}");

        mvc.perform(get("/api/tasks").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[0].title").value("Jan"))
                .andExpect(jsonPath("$[1].title").value("Feb"))
                .andExpect(jsonPath("$[2].title").value("No deadline"));
    }

    @Test
    void prioritySortPutsHighFirst() throws Exception {
        createTask(token, "{\"title\":\"Low\",\"priority\":\"LOW\"}");
        createTask(token, "{\"title\":\"High\",\"priority\":\"HIGH\"}");
        createTask(token, "{\"title\":\"Medium\",\"priority\":\"MEDIUM\"}");

        mvc.perform(get("/api/tasks?sort=priority").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[0].title").value("High"))
                .andExpect(jsonPath("$[1].title").value("Medium"))
                .andExpect(jsonPath("$[2].title").value("Low"));
    }

    @Test
    void badFilterValueIs400() throws Exception {
        mvc.perform(get("/api/tasks?filter=NOPE").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }
}
