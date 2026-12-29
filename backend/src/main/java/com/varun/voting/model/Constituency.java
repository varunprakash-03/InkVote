package com.varun.voting.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** The place a voter votes in and a candidate stands in. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Constituency {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String state;

    @Column(nullable = false)
    private String name;

    public Constituency(String state, String name) {
        this.state = state;
        this.name = name;
    }
}
