package com.idet.employee.service;

import com.idet.employee.client.DepartmentDetailsClient;
import com.idet.employee.client.DepartmentValidator;
import com.idet.employee.dto.DepartmentDTO;
import com.idet.employee.dto.EmployeeDTO;
import com.idet.employee.dto.EmployeeDetailsDTO;
import com.idet.employee.entity.Employee;
import com.idet.employee.exception.EmployeeAlreadyExistsException;
import com.idet.employee.exception.EmployeeNotFoundException;
import com.idet.employee.repository.EmployeeRepository;
import feign.FeignException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletionException;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final DepartmentValidator departmentValidator;
    private final DepartmentDetailsClient departmentDetailsClient;

    public EmployeeService(EmployeeRepository employeeRepository, DepartmentValidator departmentValidator,
                           DepartmentDetailsClient departmentDetailsClient) {
        this.employeeRepository = employeeRepository;
        this.departmentValidator = departmentValidator;
        this.departmentDetailsClient = departmentDetailsClient;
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
        validateDepartment(employee.getDepartmentId());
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

    public EmployeeDetailsDTO getEmployeeDetails(String employeeId) {
        EmployeeDTO employee = getEmployeeById(employeeId);
        DepartmentDTO department =         Objects.requireNonNull(
                        departmentDetailsClient.getDepartment(employee.getDepartmentId()).block(),
                        "Department service returned an empty response");
        return new EmployeeDetailsDTO(employee, department);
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

        String departmentId = normalizeRequired(dto.getDepartmentId(), "Department id");
        validateDepartment(departmentId);

        employee.setFirstName(normalizeRequired(dto.getFirstName(), "First name"));
        employee.setLastName(normalizeRequired(dto.getLastName(), "Last name"));
        employee.setEmail(email);
        employee.setDepartmentId(departmentId);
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

    private void validateDepartment(String departmentId) {
        try {
            departmentValidator.validate(departmentId).join();
        } catch (CompletionException exception) {
            if (exception.getCause() instanceof FeignException.NotFound notFound) {
                throw new IllegalArgumentException("Department not found: " + departmentId, notFound);
            }
            if (exception.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw exception;
        }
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
