package com.daveginn.quizapp.controller;

import com.daveginn.quizapp.model.Choice;
import com.daveginn.quizapp.model.Question;
import com.daveginn.quizapp.model.Quiz;
import com.daveginn.quizapp.repository.QuizRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class QuizControllerIntegrationTest {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    private ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private QuizRepository quizRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Quiz testQuiz;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();

        quizRepository.deleteAll();

        testQuiz = new Quiz();
        testQuiz.setTitle("Integration Test Quiz");

        Question question = new Question();
        question.setQuestion("What is 2+2?");
        question.setQuiz(testQuiz);

        Choice choice1 = new Choice();
        choice1.setText("3");
        choice1.setCorrect(false);
        choice1.setQuestion(question);

        Choice choice2 = new Choice();
        choice2.setText("4");
        choice2.setCorrect(true);
        choice2.setQuestion(question);

        question.setChoices(List.of(choice1, choice2));
        testQuiz.setQuestions(List.of(question));

        testQuiz = quizRepository.save(testQuiz);
    }

    @Test
    void getAllQuizzes_ShouldReturnListOfQuizzes() throws Exception {
        mockMvc.perform(get("/api/quizzes"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Integration Test Quiz"))
                .andExpect(jsonPath("$[0].questionCount").value(1))
                .andExpect(jsonPath("$[0].questions").doesNotExist()); // Summary DTO doesn't include questions
    }

    @Test
    void getQuizById_WhenQuizExists_ShouldReturnQuiz() throws Exception {
        mockMvc.perform(get("/api/quizzes/{id}", testQuiz.getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(testQuiz.getId()))
                .andExpect(jsonPath("$.title").value("Integration Test Quiz"))
                .andExpect(jsonPath("$.questions[0].choices[1].correct").value(true));
    }

    @Test
    void getQuizById_WhenQuizDoesNotExist_ShouldReturn404() throws Exception {
        mockMvc.perform(get("/api/quizzes/99999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void createQuiz_ShouldReturnCreatedQuiz() throws Exception {
        Quiz newQuiz = new Quiz();
        newQuiz.setTitle("New Quiz");
        newQuiz.setQuestions(new ArrayList<>());

        mockMvc.perform(post("/api/quizzes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(newQuiz)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.title").value("New Quiz"));
    }

    @Test
    void updateQuiz_WhenQuizExists_ShouldReturnUpdatedQuiz() throws Exception {
        Quiz updatedQuiz = new Quiz();
        updatedQuiz.setTitle("Updated Quiz Title");
        updatedQuiz.setQuestions(new ArrayList<>());

        mockMvc.perform(put("/api/quizzes/{id}", testQuiz.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updatedQuiz)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(testQuiz.getId()))
                .andExpect(jsonPath("$.title").value("Updated Quiz Title"));
    }

    @Test
    void updateQuiz_WhenQuizDoesNotExist_ShouldReturn404() throws Exception {
        Quiz updatedQuiz = new Quiz();
        updatedQuiz.setTitle("Updated Quiz");

        mockMvc.perform(put("/api/quizzes/99999")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updatedQuiz)))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteQuiz_ShouldRetainQuizDataAndListItOnlyWhenRequested() throws Exception {
        Long quizId = testQuiz.getId();
        Question question = testQuiz.getQuestions().getFirst();
        Long questionId = question.getId();
        Long choiceId = question.getChoices().getFirst().getId();
        Quiz activeQuiz = new Quiz();
        activeQuiz.setTitle("Active Quiz");
        quizRepository.save(activeQuiz);

        mockMvc.perform(delete("/api/quizzes/{id}", quizId))
                .andExpect(status().isNoContent());
        quizRepository.flush();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM quizzes WHERE id = ? AND deleted_at IS NOT NULL", Integer.class, quizId))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM questions WHERE id = ? AND quiz_id = ?", Integer.class, questionId, quizId))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM choices WHERE question_id = ?", Integer.class, questionId))
                .isEqualTo(2);

        mockMvc.perform(get("/api/quizzes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Active Quiz"));
        mockMvc.perform(get("/api/quizzes").queryParam("includeDeleted", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Active Quiz"));
        mockMvc.perform(get("/api/quizzes").queryParam("includeDeleted", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(quizId))
                .andExpect(jsonPath("$[0].questionCount").value(1))
                .andExpect(jsonPath("$[0].deletedAt").isString())
                .andExpect(jsonPath("$[1].title").value("Active Quiz"))
                .andExpect(jsonPath("$[1].deletedAt").doesNotExist());
        mockMvc.perform(get("/api/quizzes/{id}", quizId))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/quizzes/{id}/play", quizId))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/quizzes/{quizId}/questions/{questionId}/submit", quizId, questionId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"choiceId\": " + choiceId + "}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/quizzes/{id}", quizId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\": \"Updated quiz\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/quizzes/{id}", quizId))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/quizzes")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\": " + quizId + ", \"title\": \"New quiz\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(not(quizId.intValue())));
        mockMvc.perform(get("/api/quizzes/{id}", quizId))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteQuiz_WhenQuizDoesNotExist_ShouldReturn404() throws Exception {
        mockMvc.perform(delete("/api/quizzes/99999"))
                .andExpect(status().isNotFound());
    }
}
