package com.idet.department.exception;

public class DepartmentNotFoundException extends RuntimeException {

    public DepartmentNotFoundException(String departmentId) {
        super("Department not found with id: " + departmentId);
    }
}
