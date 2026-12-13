package com.idet.employee.exception;

public class EmployeeAlreadyExistsException extends RuntimeException {
    public EmployeeAlreadyExistsException(String email) {
        super("Employee already exists with email: " + email);
    }
}
