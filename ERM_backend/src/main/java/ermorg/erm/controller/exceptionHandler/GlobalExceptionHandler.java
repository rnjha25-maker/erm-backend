package ermorg.erm.controller.exceptionHandler;

import java.util.HashMap;
import java.util.Map;
import java.sql.SQLException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import ermorg.erm.dto.ResponseStatus;
import ermorg.erm.exception.LimitExceedException;
import ermorg.erm.exception.ResourceNotFoundException;
import ermorg.erm.response.GeneralResponse;

import lombok.extern.slf4j.Slf4j;
import io.swagger.v3.oas.annotations.Hidden;

@Hidden
@Slf4j
@ControllerAdvice(name = "ermGlobalExceptionHandler")
public class GlobalExceptionHandler {
    @ExceptionHandler({org.springframework.web.servlet.resource.NoResourceFoundException.class,
            org.springframework.web.servlet.NoHandlerFoundException.class})
    public ResponseEntity<GeneralResponse<Object>> handleMissingEndpoint(Exception ex) {
        GeneralResponse<Object> response = new GeneralResponse<>();
        response.setStatus(ResponseStatus.FAILED);
        response.setMessage("Requested endpoint not found.");
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

	@ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
	public ResponseEntity<GeneralResponse<Object>> handleUploadTooLarge(
			org.springframework.web.multipart.MaxUploadSizeExceededException ex) {
		GeneralResponse<Object> response = new GeneralResponse<>();
		response.setStatus(ResponseStatus.FAILED);
		response.setMessage("File size exceeds the allowed limit of 10MB.");
		return new ResponseEntity<>(response, HttpStatus.PAYLOAD_TOO_LARGE);
	}
	
	@ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
	public ResponseEntity<GeneralResponse<Map<String, String>>> handleValidationExceptions(
			org.springframework.web.bind.MethodArgumentNotValidException ex) {
	
		GeneralResponse<Map<String, String>> response = new GeneralResponse<>();
		Map<String, String> errors = new HashMap<>();
		ex.getBindingResult().getFieldErrors().forEach(error -> {

			errors.put(error.getField(), error.getDefaultMessage());
			response.setMessage(error.getDefaultMessage());
		});
		
		response.setData(errors); 
		response.setStatus(ResponseStatus.FAILED);
		
		log.error(ex.getMessage());
		return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
	}
	
	@ExceptionHandler(ResourceNotFoundException.class)
	public ResponseEntity<GeneralResponse<Object>> handleResourceNotFound(
			ResourceNotFoundException ex) {
	
		GeneralResponse<Object> response = new GeneralResponse<>();

		response.setMessage(ex.getMessage());
		response.setStatus(ResponseStatus.FAILED);
		
		log.error(ex.getMessage());
		return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
	}

	@ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
	public ResponseEntity<GeneralResponse<Object>> handleResponseStatusException(
			org.springframework.web.server.ResponseStatusException ex) {
		GeneralResponse<Object> response = new GeneralResponse<>();
		response.setMessage(ex.getReason());
		response.setStatus(ResponseStatus.FAILED);
		return ResponseEntity.status(ex.getStatusCode()).body(response);
	}
	
	@ExceptionHandler(IllegalArgumentException.class)
	public ResponseEntity<GeneralResponse<Object>> handleIllegalArgument(IllegalArgumentException ex) {

		GeneralResponse<Object> response = new GeneralResponse<>();

		response.setMessage(ex.getMessage());
		response.setStatus(ResponseStatus.FAILED);

		log.warn(ex.getMessage());
		return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
	}

	@ExceptionHandler(LimitExceedException.class)
	public ResponseEntity<GeneralResponse<Object>> handleLimitExceed(LimitExceedException ex) {

		GeneralResponse<Object> response = new GeneralResponse<>();

		response.setMessage(ex.getMessage());
		response.setStatus(ResponseStatus.FAILED);

		log.warn(ex.getMessage());
		return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<GeneralResponse<Object>> handleUserNotFound(DataIntegrityViolationException ex) {

		GeneralResponse<Object> response = new GeneralResponse<>();
		response.setStatus(ResponseStatus.FAILED);
		log.error(ex.getMessage());
		if (hasSqlError(ex, 1406, "22001")) {
			response.setMessage("One or more values exceed the allowed length.");
			return ResponseEntity.badRequest().body(response);
		}
		if (hasSqlError(ex, 1062, "23505")) {
			response.setMessage("Duplicate entry is not allowed.");
		} else {
			response.setMessage("The record violates a data constraint. Please check the submitted values.");
		}
		return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
	}

	private static boolean hasSqlError(Throwable error, int code, String state) {
		for (Throwable cause = error; cause != null; cause = cause.getCause()) {
			if (cause instanceof SQLException sql) {
				for (SQLException current = sql; current != null; current = current.getNextException()) {
					if (current.getErrorCode() == code || state.equals(current.getSQLState())) return true;
				}
			}
			if (cause.getCause() == cause) break;
		}
		return false;
	}
	
	@ExceptionHandler(Exception.class)
	public ResponseEntity<GeneralResponse<Object>> handleUserNotFound(Exception ex) {

		GeneralResponse<Object> response = new GeneralResponse<>();

		response.setMessage(ex.getMessage());
		response.setStatus(ResponseStatus.FAILED);

		ex.printStackTrace();
		log.error("Exception while performing operation",ex);
//		ex.printStackTrace();
		return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
	}



}
