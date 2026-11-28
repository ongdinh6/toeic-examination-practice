package com.toeicpractice.repo;

import org.springframework.data.jpa.repository.JpaRepository;

import com.toeicpractice.domain.Book;

public interface BookRepository extends JpaRepository<Book, Long> {
}
