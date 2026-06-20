package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.Department;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import com.example.enterprisedocumentstorageandsharingplatform.repository.DepartmentRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FolderRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final FolderRepository folderRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<Department> findAll() {
        return departmentRepository.findAllOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public Department findById(Integer id) {
        return departmentRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("部门不存在"));
    }

    @Transactional(readOnly = true)
    public Optional<Department> findByName(String name) {
        return departmentRepository.findByName(name);
    }

    @Transactional
    public Department create(String name, Integer adminUserId, String description) {
        if (departmentRepository.findByName(name).isPresent()) {
            throw new IllegalArgumentException("部门名称已存在");
        }

        Folder rootFolder = new Folder();
        rootFolder.setName(name);
        rootFolder.setParentFolderId(null);
        rootFolder.setDepartmentId(null);
        rootFolder.setOwnerUserId(null);
        rootFolder.setIsPersonal(false);
        rootFolder.setRequiresUploadApproval(true);
        Folder savedRoot = folderRepository.save(rootFolder);

        Department dept = new Department();
        dept.setName(name);
        dept.setAdminUserId(adminUserId);
        dept.setDescription(description);
        dept.setRootFolderId(savedRoot.getId());
        Department savedDept = departmentRepository.save(dept);

        savedRoot.setDepartmentId(savedDept.getId());
        folderRepository.save(savedRoot);

        return savedDept;
    }

    @Transactional
    public Department update(Integer id, String name, Integer adminUserId, String description) {
        Department dept = findById(id);

        if (name != null && !name.equals(dept.getName())) {
            if (departmentRepository.findByName(name).isPresent()) {
                throw new IllegalArgumentException("部门名称已存在");
            }
            dept.setName(name);
            if (dept.getRootFolderId() != null) {
                Folder rootFolder = folderRepository.findById(dept.getRootFolderId()).orElse(null);
                if (rootFolder != null) {
                    rootFolder.setName(name);
                    folderRepository.save(rootFolder);
                }
            }
        }

        if (adminUserId != null) {
            dept.setAdminUserId(adminUserId);
        }
        if (description != null) {
            dept.setDescription(description);
        }

        return departmentRepository.save(dept);
    }

    @Transactional
    public void delete(Integer id) {
        Department dept = findById(id);
        long userCount = departmentRepository.countUsersByDepartmentId(id);
        if (userCount > 0) {
            throw new IllegalStateException("该部门下还有 " + userCount + " 个用户，无法删除");
        }
        if (dept.getRootFolderId() != null) {
            folderRepository.deleteByIdDirect(dept.getRootFolderId());
        }
        departmentRepository.delete(dept);
    }

    @Transactional(readOnly = true)
    public long countUsers(Integer departmentId) {
        return departmentRepository.countUsersByDepartmentId(departmentId);
    }
}
