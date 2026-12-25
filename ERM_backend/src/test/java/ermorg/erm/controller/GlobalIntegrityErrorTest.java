package ermorg.erm.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import ermorg.erm.controller.exceptionHandler.GlobalExceptionHandler;

class GlobalIntegrityErrorTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test void truncationIsNotReportedAsDuplicate() {
        var response = handler.handleUserNotFound(new DataIntegrityViolationException(
                "write failed", new SQLException("data too long", "22001", 1406)));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getMessage()).contains("length");
    }

    @Test void actualDuplicateRetainsExistingMessage() {
        var response = handler.handleUserNotFound(new DataIntegrityViolationException(
                "write failed", new SQLException("duplicate", "23000", 1062)));
        assertThat(response.getBody().getMessage()).isEqualTo("Duplicate entry is not allowed.");
    }

    @Test void otherConstraintsAreNotReportedAsDuplicate() {
        var response = handler.handleUserNotFound(new DataIntegrityViolationException(
                "write failed", new SQLException("foreign key", "23000", 1452)));
        assertThat(response.getBody().getMessage()).contains("data constraint");
    }
}
