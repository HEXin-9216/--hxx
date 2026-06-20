package com.example.enterprisedocumentstorageandsharingplatform.repository;

import com.example.enterprisedocumentstorageandsharingplatform.entity.UploadApproval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface UploadApprovalRepository extends JpaRepository<UploadApproval, Integer> {

    List<UploadApproval> findByStatusOrderByAppliedAtDesc(UploadApproval.Status status);

    List<UploadApproval> findByApproverIdAndStatusOrderByAppliedAtDesc(Integer approverId, UploadApproval.Status status);

    List<UploadApproval> findByApplicantIdOrderByAppliedAtDesc(Integer applicantId);

    List<UploadApproval> findByStatusAndFolderIdInOrderByAppliedAtDesc(UploadApproval.Status status, List<Integer> folderIds);

    @Query("SELECT ua FROM UploadApproval ua WHERE ua.status != com.example.enterprisedocumentstorageandsharingplatform.entity.UploadApproval.Status.pending AND ua.folderId IN :folderIds ORDER BY ua.approvedAt DESC")
    List<UploadApproval> findProcessedByFolderIds(List<Integer> folderIds);
}
