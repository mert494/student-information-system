package com.example.sis.enrollment.persistence;

import jakarta.persistence.*;

/** #52 AD-AUTH-05 Account reference; catalog attributes remain out of scope. */
@Entity
@Table(name = "instructor", schema = "public")
public class Instructor {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false, updatable = false)
    private Long id;
    @Column(name = "account_id", unique = true)
    private Long accountId;
    public Long getAccountId() { return accountId; }
    protected Instructor() { }
    public Long getId() { return id; }
}
