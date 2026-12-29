package com.reprumo.backend.api;

import org.springframework.http.HttpStatus;

public class DomainException extends RuntimeException {

	private final HttpStatus status;

	private DomainException(HttpStatus status, String message) {
		super(message);
		this.status = status;
	}

	public HttpStatus status() {
		return status;
	}

	public static DomainException notFound() {
		return new DomainException(HttpStatus.NOT_FOUND, "Resource not found.");
	}

	public static DomainException invalid(String message) {
		return new DomainException(HttpStatus.BAD_REQUEST, message);
	}

	public static DomainException conflict(String message) {
		return new DomainException(HttpStatus.CONFLICT, message);
	}
}
