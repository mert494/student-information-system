package com.example.sis.student.persistence;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.sis.SisFoundationApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

class StudentPersistenceIsolationTest {
    @Test
    void defaultProfileRemainsUsableWithoutDatabaseServices() {
        try (var context = new SpringApplicationBuilder(SisFoundationApplication.class)
                .web(WebApplicationType.NONE).profiles("default").run()) {
            assertTrue(context.getBeansOfType(StudentRepository.class).isEmpty());
            assertTrue(context.getBeansOfType(StudentPersistenceService.class).isEmpty());
        }
    }
}
