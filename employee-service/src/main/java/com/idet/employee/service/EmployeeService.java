package com.idet.employee.service;

import com.idet.employee.dto.EmployeeDTO;
import com.idet.employee.entity.Employee;
import com.idet.employee.exception.EmployeeAlreadyExistsException;
import com.idet.employee.exception.EmployeeNotFoundException;
import com.idet.employee.repository.EmployeeRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;

    public EmployeeService(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    public EmployeeDTO createEmployee(EmployeeDTO dto) {
        String email = normalizeEmail(dto.getEmail());
        if (employeeRepository.existsByEmail(email)) {
            throw new EmployeeAlreadyExistsException(email);
        }

        Employee employee = Employee.builder()
                .id(blank(dto.getId()) ? UUID.randomUUID().toString() : dto.getId().trim())
                .firstName(normalizeRequired(dto.getFirstName(), "First name"))
                .lastName(normalizeRequired(dto.getLastName(), "Last name"))
                .email(email)
                .departmentId(normalizeRequired(dto.getDepartmentId(), "Department id"))
                .build();
        return toDTO(employeeRepository.save(employee));
    }

    public EmployeeDTO saveEmployee(EmployeeDTO dto) {
        return createEmployee(dto);
    }

    public EmployeeDTO getEmployeeById(String employeeId) {
        return toDTO(employeeRepository.findById(employeeId)
                .orElseThrow(() -> new EmployeeNotFoundException(employeeId)));
    }

    public EmployeeDTO getEmployee(String employeeId) {
        return getEmployeeById(employeeId);
    }

    public List<EmployeeDTO> getAllEmployees() {
        return employeeRepository.findAll().stream().map(this::toDTO).toList();
    }

    public List<EmployeeDTO> getEmployees() {
        return getAllEmployees();
    }

    public List<EmployeeDTO> getEmployeesByDepartment(String departmentId) {
        return employeeRepository.findByDepartmentId(departmentId).stream()
                .map(this::toDTO)
                .toList();
    }

    public EmployeeDTO updateEmployee(String employeeId, EmployeeDTO dto) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new EmployeeNotFoundException(employeeId));
        String email = normalizeEmail(dto.getEmail());

        employeeRepository.findByEmail(email).ifPresent(existing -> {
            if (!existing.getId().equals(employeeId)) {
                throw new EmployeeAlreadyExistsException(email);
            }
        });

        employee.setFirstName(normalizeRequired(dto.getFirstName(), "First name"));
        employee.setLastName(normalizeRequired(dto.getLastName(), "Last name"));
        employee.setEmail(email);
        employee.setDepartmentId(normalizeRequired(dto.getDepartmentId(), "Department id"));
        return toDTO(employeeRepository.save(employee));
    }

    public void deleteEmployee(String employeeId) {
        if (!employeeRepository.existsById(employeeId)) {
            throw new EmployeeNotFoundException(employeeId);
        }
        employeeRepository.deleteById(employeeId);
    }

    public void deleteEmployeeById(String employeeId) {
        deleteEmployee(employeeId);
    }

    private String normalizeEmail(String email) {
        return normalizeRequired(email, "Email").toLowerCase();
    }

    private String normalizeRequired(String value, String fieldName) {
        if (blank(value)) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        return value.trim();
    }

    private boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private EmployeeDTO toDTO(Employee employee) {
        return EmployeeDTO.builder()
                .id(employee.getId())
                .firstName(employee.getFirstName())
                .lastName(employee.getLastName())
                .email(employee.getEmail())
                .departmentId(employee.getDepartmentId())
                .build();
    }
}
