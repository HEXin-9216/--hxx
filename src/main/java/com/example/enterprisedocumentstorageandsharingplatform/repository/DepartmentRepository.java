package com.example.enterprisedocumentstorageandsharingplatform.repository;

import com.example.enterprisedocumentstorageandsharingplatform.entity.Department;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DepartmentRepository extends JpaRepository<Department, Integer> {

    Optional<Department> findByName(String name);

    @Query("SELECT d FROM Department d ORDER BY d.createdAt DESC")
    List<Department> findAllOrderByCreatedAtDesc();

    @Query("SELECT COUNT(u) FROM User u WHERE u.departmentId = :deptId")
    long countUsersByDepartmentId(@Param("deptId") Integer departmentId);
}
