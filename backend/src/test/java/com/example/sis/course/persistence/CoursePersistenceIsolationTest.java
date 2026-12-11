package com.example.sis.course.persistence;

import static org.junit.jupiter.api.Assertions.assertTrue;
import com.example.sis.SisFoundationApplication;
import com.example.sis.department.persistence.DepartmentPersistenceService;
import com.example.sis.department.persistence.DepartmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

class CoursePersistenceIsolationTest {
    @Test
    void defaultProfileDoesNotRequireDatabaseRepositoriesOrPersistenceServices() {
        try (var context = new SpringApplicationBuilder(SisFoundationApplication.class)
                .web(WebApplicationType.NONE).profiles("default").run()) {
            assertTrue(context.getBeansOfType(CourseRepository.class).isEmpty());
            assertTrue(context.getBeansOfType(CoursePersistenceService.class).isEmpty());
            assertTrue(context.getBeansOfType(DepartmentRepository.class).isEmpty());
            assertTrue(context.getBeansOfType(DepartmentPersistenceService.class).isEmpty());
        }
    }
}
