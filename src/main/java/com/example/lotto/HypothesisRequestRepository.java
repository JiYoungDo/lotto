package com.example.lotto;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HypothesisRequestRepository extends JpaRepository<HypothesisRequest, Long> {
    List<HypothesisRequest> findTop200ByOrderByIdDesc();

    List<HypothesisRequest> findByAuthor(String author);

    long countByAuthorAndDoneAtIsNull(String author);
}
