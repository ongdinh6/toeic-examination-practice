package com.toeicpractice.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "question")
public class Question {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "group_id")
    public Long groupId;
    public int number;
    public String prompt = "";
    @Column(name = "option_a")
    public String optionA;
    @Column(name = "option_b")
    public String optionB;
    @Column(name = "option_c")
    public String optionC;
    @Column(name = "option_d")
    public String optionD;
    public String answer;
    public String explanation;
}
