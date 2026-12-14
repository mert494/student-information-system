package com.example.sisdrift;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Deliberately wrong test-only mapping proves Hibernate validation rejects drift. */
@Entity
@Table(name = "schema_info", schema = "sis_technical")
public class InvalidSchemaInfo {
    @Id
    private Long id;
    private String missingColumn;
}
