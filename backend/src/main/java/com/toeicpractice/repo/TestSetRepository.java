package com.toeicpractice.repo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.toeicpractice.domain.TestSet;

public interface TestSetRepository extends JpaRepository<TestSet, Long> {
    List<TestSet> findByBookIdOrderByNumber(Long bookId);

    Optional<TestSet> findByBookIdAndNumber(Long bookId, int number);

    List<TestSet> findByStatus(TestSet.Status status);

    List<TestSet> findByStatusAndBookIdIn(TestSet.Status status, Collection<Long> bookIds);
}
