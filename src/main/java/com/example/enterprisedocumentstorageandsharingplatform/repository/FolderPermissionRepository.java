package com.example.enterprisedocumentstorageandsharingplatform.repository;

import com.example.enterprisedocumentstorageandsharingplatform.entity.FolderPermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface FolderPermissionRepository extends JpaRepository<FolderPermission, Integer> {

    Optional<FolderPermission> findByFolderId(Integer folderId);
}