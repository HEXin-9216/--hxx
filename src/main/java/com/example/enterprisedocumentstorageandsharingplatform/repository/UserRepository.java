package com.example.enterprisedocumentstorageandsharingplatform.repository;

import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Integer> {
    Optional<User> findByUsername(String username);

    List<User> findByDepartmentId(Integer departmentId);

    List<User> findByRole(User.Role role);

    @Query("SELECT u FROM User u WHERE u.role != 'super_admin' ORDER BY u.createdAt DESC")
    List<User> findAllNonSuperAdmin();

    @Query("SELECT u FROM User u WHERE u.role = :role ORDER BY u.createdAt DESC")
    List<User> findByRoleName(@Param("role") String role);

    @Query("SELECT u FROM User u WHERE u.departmentId = :deptId AND u.role != 'super_admin' ORDER BY u.createdAt DESC")
    List<User> findByDepartmentIdAndNotSuperAdmin(@Param("deptId") Integer departmentId);

    @Modifying
    @Query("UPDATE User u SET u.departmentId = :deptId WHERE u.id = :userId")
    int updateDepartmentId(@Param("userId") Integer userId, @Param("deptId") Integer deptId);

    @Modifying
    @Query("UPDATE User u SET u.isLocked = false, u.loginFailCount = 0 WHERE u.id = :userId")
    int unlockUser(@Param("userId") Integer userId);

    @Query("SELECT COUNT(u) FROM User u WHERE u.departmentId = :deptId")
    long countByDepartmentId(@Param("deptId") Integer departmentId);
}
