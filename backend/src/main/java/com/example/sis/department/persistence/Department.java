package com.example.sis.department.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** AD-COURSE-01 minimum entity; name column locally accepted by Mert, Arda acknowledgment pending. */
@Entity
@Table(name = "department", schema = "public")
public class Department {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false, updatable = false)
    private Long id;

    @Column(nullable = false, columnDefinition = "text")
    private String name;

    protected Department() {
    }

    public static Department create(String name) {
        var department = new Department();
        department.name = name;
        department.validate();
        return department;
    }

    @PrePersist
    @PreUpdate
    private void validate() {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Department name is required");
        }
    }

    public Long getId() { return id; }
    public String getName() { return name; }
}
