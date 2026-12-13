package com.idet.department.exception;

public class DepartmentAlreadyExistsException extends RuntimeException {

    public DepartmentAlreadyExistsException(String departmentName) {
        super("Department already exists with name: " + departmentName);
    }
}
