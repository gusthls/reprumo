package com.reprumo.backend.api;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.reprumo.backend.user.EmailAlreadyRegisteredException;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler(DomainException.class)
	ResponseEntity<Object> handleDomain(DomainException exception, HttpServletRequest request) {
		return response(request, new HttpHeaders(), exception.status(), "workout-request",
				exception.getMessage(), List.of());
	}

	@ExceptionHandler(EmailAlreadyRegisteredException.class)
	ResponseEntity<Object> handleDuplicateEmail(EmailAlreadyRegisteredException exception, HttpServletRequest request) {
		return response(request, new HttpHeaders(), HttpStatus.CONFLICT, "email-already-registered",
				exception.getMessage(), List.of());
	}

	@ExceptionHandler(ConstraintViolationException.class)
	ResponseEntity<Object> handleConstraintViolation(ConstraintViolationException exception, HttpServletRequest request) {
		List<ApiProblem.FieldViolation> errors = exception.getConstraintViolations().stream()
				.limit(20)
				.map(violation -> new ApiProblem.FieldViolation(
						violation.getPropertyPath().toString(), violation.getMessage()))
				.toList();
		return response(request, new HttpHeaders(), HttpStatus.BAD_REQUEST, "invalid-request",
				"One or more request fields are invalid.", errors);
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<ApiProblem.FieldViolation> errors = exception.getBindingResult().getFieldErrors().stream()
				.limit(20)
				.map(error -> new ApiProblem.FieldViolation(error.getField(), error.getDefaultMessage()))
				.toList();
		return response(((ServletWebRequest) request).getRequest(), headers, HttpStatus.BAD_REQUEST,
				"invalid-request", "One or more request fields are invalid.", errors);
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		HttpStatus httpStatus = HttpStatus.valueOf(status.value());
		return response(((ServletWebRequest) request).getRequest(), headers, httpStatus, "invalid-request",
				httpStatus.getReasonPhrase() + ". Check the request method, headers and body.", List.of());
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<Object> handleUnexpected(Exception exception, HttpServletRequest request) {
		log.error("Unhandled API exception for {} {}", request.getMethod(), request.getRequestURI(), exception);
		return response(request, new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, "internal-error",
				"An unexpected error occurred. Please try again later.", List.of());
	}

	private ResponseEntity<Object> response(HttpServletRequest request, HttpHeaders originalHeaders,
			HttpStatus status, String code, String detail, List<ApiProblem.FieldViolation> errors) {
		String path = request.getRequestURI();
		ApiProblem problem = new ApiProblem("urn:reprumo:problem:" + code, status.getReasonPhrase(), status.value(),
				detail, path.substring(0, Math.min(path.length(), 2048)), errors);
		HttpHeaders headers = new HttpHeaders();
		headers.putAll(originalHeaders);
		headers.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
		headers.setCacheControl("no-store");
		return new ResponseEntity<>(problem, headers, status);
	}
}
