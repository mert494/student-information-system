package com.example.sis.enrollment.persistence;

import jakarta.persistence.*;

/** #52 provisional identity-only reference target; no catalog/account assumptions. */
@Entity
@Table(name = "academic_term", schema = "public")
public class AcademicTerm {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false, updatable = false)
    private Long id;
    protected AcademicTerm() { }
    public Long getId() { return id; }
}
