package com.example.sisfixture;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Test-only mapping of V1's isolated technical fixture; never packaged in the app. */
@Entity
@Table(name = "schema_info", schema = "sis_technical")
public class SchemaInfo {
    @Id
    private Long id;

    @Column(nullable = false, length = 64)
    private String marker;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SchemaInfo() { }

    public String marker() { return marker; }
    public Instant createdAt() { return createdAt; }
    public void marker(String marker) { this.marker = marker; }
}
