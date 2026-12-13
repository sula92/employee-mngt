package com.idet.department.service;

import com.idet.department.dto.DepartmentDTO;
import com.idet.department.entity.Department;
import com.idet.department.exception.DepartmentAlreadyExistsException;
import com.idet.department.exception.DepartmentNotFoundException;
import com.idet.department.repository.DepartmentRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class DepartmentService {

    private final DepartmentRepository departmentRepository;

    public DepartmentService(DepartmentRepository departmentRepository) {
        this.departmentRepository = departmentRepository;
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
