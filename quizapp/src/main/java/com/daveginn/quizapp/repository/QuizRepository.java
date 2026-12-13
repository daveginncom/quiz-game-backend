package com.daveginn.quizapp.repository;

import com.daveginn.quizapp.model.Quiz;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface QuizRepository extends JpaRepository<Quiz, Long> {

    List<Quiz> findAllByDeletedAtIsNull();

    Optional<Quiz> findByIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT q FROM Quiz q WHERE q.id = :id AND q.deletedAt IS NULL")
    Optional<Quiz> findActiveQuizForUpdate(@Param("id") Long id);

    /**
     * Get quiz summaries with question counts, optionally including soft-deleted quizzes.
     * Returns Object[] with: [Quiz ID, Title, Question Count, Deletion Timestamp]
     */
    @Query("SELECT q.id, q.title, COUNT(qu), q.deletedAt " +
            "FROM Quiz q LEFT JOIN q.questions qu " +
            "WHERE q.deletedAt IS NULL OR :includeDeleted = TRUE " +
            "GROUP BY q.id, q.title, q.deletedAt " +
            "ORDER BY q.id")
    List<Object[]> findAllWithQuestionCount(@Param("includeDeleted") boolean includeDeleted);
}
