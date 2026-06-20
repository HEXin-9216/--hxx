package com.example.enterprisedocumentstorageandsharingplatform.repository;

import com.example.enterprisedocumentstorageandsharingplatform.entity.ShareApproval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ShareApprovalRepository extends JpaRepository<ShareApproval, Integer> {

    List<ShareApproval> findByStatusOrderByAppliedAtDesc(ShareApproval.Status status);

    List<ShareApproval> findByApproverIdAndStatusOrderByAppliedAtDesc(Integer approverId, ShareApproval.Status status);

    List<ShareApproval> findByRequesterIdOrderByAppliedAtDesc(Integer requesterId);

    List<ShareApproval> findByStatusAndTargetTypeAndTargetIdOrderByAppliedAtDesc(
            ShareApproval.Status status, ShareApproval.TargetType targetType, Integer targetId);

    @Query("SELECT sa FROM ShareApproval sa WHERE sa.status != com.example.enterprisedocumentstorageandsharingplatform.entity.ShareApproval.Status.pending AND sa.targetType = com.example.enterprisedocumentstorageandsharingplatform.entity.ShareApproval.TargetType.department AND sa.targetId = :deptId ORDER BY sa.approvedAt DESC")
    List<ShareApproval> findProcessedByDepartment(Integer deptId);
}
