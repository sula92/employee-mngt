package com.idet.department.service;

import com.idet.department.dto.DepartmentDTO;
import com.idet.department.dto.EmployeeDTO;
import com.idet.department.entity.Department;
import com.idet.department.exception.DepartmentAlreadyExistsException;
import com.idet.department.exception.DepartmentNotFoundException;
import com.idet.department.repository.DepartmentRepository;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final RestClient employeeClient;

    public DepartmentService(DepartmentRepository departmentRepository, RestClient.Builder restClientBuilder) {
        this.departmentRepository = departmentRepository;
        this.employeeClient = restClientBuilder.baseUrl("http://employee-service").build();
    }

    public DepartmentDTO saveDepartment(DepartmentDTO departmentDTO) {
        String name = normalizeName(departmentDTO.getDepartmentName());
        if (departmentRepository.existsByDepartmentName(name)) {
            throw new DepartmentAlreadyExistsException(name);
        }

        Department department = Department.builder()
                .id(departmentDTO.getId() == null || departmentDTO.getId().isBlank()
                        ? UUID.randomUUID().toString()
                        : departmentDTO.getId().trim())
                .departmentName(name)
                .build();
        return toDTO(departmentRepository.save(department));
    }

    public DepartmentDTO createDepartment(DepartmentDTO departmentDTO) {
        return saveDepartment(departmentDTO);
    }

    public DepartmentDTO getDepartmentById(String departmentId) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new DepartmentNotFoundException(departmentId));
        return toDTO(department);
    }

    public DepartmentDTO getDepartment(String departmentId) {
        return getDepartmentById(departmentId);
    }

    public List<EmployeeDTO> getEmployeesByDepartment(String departmentId) {
        getDepartmentById(departmentId);
        return Objects.requireNonNull(
                employeeClient.get()
                .uri("/employees/department/{departmentId}", departmentId)
                .retrieve()
                .body(new ParameterizedTypeReference<List<EmployeeDTO>>() {}), "Employee service returned an empty response"
        );
    }

    public List<DepartmentDTO> getAllDepartments() {
        return departmentRepository.findAll().stream()
                .map(this::toDTO)
                .toList();
    }

    public List<DepartmentDTO> getDepartments() {
        return getAllDepartments();
    }

    public DepartmentDTO updateDepartment(String departmentId, DepartmentDTO departmentDTO) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new DepartmentNotFoundException(departmentId));

        String name = normalizeName(departmentDTO.getDepartmentName());
        departmentRepository.findByDepartmentName(name).ifPresent(existing -> {
            if (!existing.getId().equals(departmentId)) {
                throw new DepartmentAlreadyExistsException(name);
            }
        });

        department.setDepartmentName(name);
        return toDTO(departmentRepository.save(department));
    }

    public DepartmentDTO updateDepartment(DepartmentDTO departmentDTO) {
        if (departmentDTO.getId() == null || departmentDTO.getId().isBlank()) {
            throw new DepartmentNotFoundException("null");
        }
        return updateDepartment(departmentDTO.getId(), departmentDTO);
    }

    public void deleteDepartment(String departmentId) {
        if (!departmentRepository.existsById(departmentId)) {
            throw new DepartmentNotFoundException(departmentId);
        }
        departmentRepository.deleteById(departmentId);
    }

    public void deleteDepartmentById(String departmentId) {
        deleteDepartment(departmentId);
    }

    private String normalizeName(String departmentName) {
        if (departmentName == null || departmentName.trim().isEmpty()) {
            throw new IllegalArgumentException("Department name is required");
        }
        return departmentName.trim();
    }

    private DepartmentDTO toDTO(Department department) {
        return DepartmentDTO.builder()
                .id(department.getId())
                .departmentName(department.getDepartmentName())
                .build();
    }
}
