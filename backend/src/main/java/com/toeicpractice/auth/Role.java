package com.toeicpractice.auth;

/** Who is logged in. The admin can do everything the learner can. */
public enum Role {
    /** The shared practice account: practise exams, read explanations, report problems. */
    LEARNER,
    /** The owner: also imports, reviews, edits and publishes tests. */
    ADMIN;

    public boolean allows(Role required) {
        return this == ADMIN || this == required;
    }
}
